package core

import (
	"bytes"
	"crypto/aes"
	"crypto/cipher"
	"crypto/rand"
	"encoding/binary"
	"sync"
	"testing"
	"time"
)

// tgClient builds a tgnet-style obfuscated2 abridged stream (no secret).
type tgClient struct {
	enc cipher.Stream
	key []byte
	iv  []byte
	hdr []byte
	tag byte
}

func newTgClient(t *testing.T, tag byte) *tgClient {
	h := make([]byte, 64)
	for {
		rand.Read(h)
		if h[0] != 0xef && binary.LittleEndian.Uint32(h[4:]) != 0 {
			break
		}
	}
	h[56], h[57], h[58], h[59] = tag, tag, tag, tag
	block, _ := aes.NewCipher(h[8:40])
	c := &tgClient{enc: cipher.NewCTR(block, h[40:56]), key: append([]byte(nil), h[8:40]...), iv: append([]byte(nil), h[40:56]...), tag: tag}
	tmp := make([]byte, 64)
	c.enc.XORKeyStream(tmp, h)
	copy(h[56:], tmp[56:])
	c.hdr = h
	return c
}

// frame returns one encrypted transport packet carrying payload.
func (c *tgClient) frame(payload []byte) []byte {
	var pre []byte
	if c.tag == 0xef {
		l := len(payload) / 4
		if l < 0x7f {
			pre = []byte{byte(l)}
		} else {
			pre = []byte{0x7f, byte(l), byte(l >> 8), byte(l >> 16)}
		}
	} else {
		pre = make([]byte, 4)
		binary.LittleEndian.PutUint32(pre, uint32(len(payload)))
	}
	b := append(pre, payload...)
	out := make([]byte, len(b))
	c.enc.XORKeyStream(out, b)
	return out
}

// tgServer decrypts what reached the DC and splits it into payloads.
func tgServerPayloads(t *testing.T, c *tgClient, wire []byte) [][]byte {
	t.Helper()
	if !bytes.Equal(wire[:64], c.hdr) {
		t.Fatalf("header changed")
	}
	block, _ := aes.NewCipher(c.key)
	d := cipher.NewCTR(block, c.iv)
	plain := make([]byte, len(wire))
	d.XORKeyStream(plain, wire)
	if plain[56] != c.tag {
		t.Fatalf("tag %x", plain[56])
	}
	p := plain[64:]
	var out [][]byte
	for len(p) > 0 {
		var n, hl int
		if c.tag == 0xef {
			if p[0]&0x7f == 0x7f {
				n = int(uint32(p[1])|uint32(p[2])<<8|uint32(p[3])<<16) * 4
				hl = 4
			} else {
				n = int(p[0]&0x7f) * 4
				hl = 1
			}
		} else {
			n = int(binary.LittleEndian.Uint32(p) & 0x7fffffff)
			hl = 4
		}
		if hl+n > len(p) {
			t.Fatalf("truncated packet: want %d have %d", hl+n, len(p))
		}
		out = append(out, p[hl:hl+n])
		p = p[hl+n:]
	}
	return out
}

type syncBuf struct {
	mu sync.Mutex
	b  bytes.Buffer
}

func (s *syncBuf) Write(p []byte) (int, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.b.Write(p)
}
func (s *syncBuf) Bytes() []byte {
	s.mu.Lock()
	defer s.mu.Unlock()
	return append([]byte(nil), s.b.Bytes()...)
}

func part(id byte, n int) []byte {
	b := bytes.Repeat([]byte{id}, n)
	return b
}

// writeChunks feeds data in odd-sized pieces, like io.Copy over a socket.
func writeChunks(t *testing.T, f *tgUpFilter, data []byte) {
	t.Helper()
	for len(data) > 0 {
		k := 7001
		if k > len(data) {
			k = len(data)
		}
		if _, err := f.Write(data[:k]); err != nil {
			t.Fatal(err)
		}
		data = data[k:]
	}
}

func TestTgDedupeDropsSiblingReplay(t *testing.T) {
	for _, tag := range []byte{0xef, 0xee} {
		oldHold := tgHold
		tgHold = 200 * time.Millisecond
		const dc = "149.154.167.92:443"
		// Stream A: two parts sent, no answer.
		ca := newTgClient(t, tag)
		wa := &syncBuf{}
		fa := newTgUpFilter(dc, time.Now())
		fa.wrap(wa)
		writeChunks(t, fa, append(append(append([]byte(nil), ca.hdr...), ca.frame(part(1, 131072))...), ca.frame(part(2, 131072))...))
		time.Sleep(5 * time.Millisecond)
		// Stream B connects (upload: first packet is a part).
		cb := newTgClient(t, tag)
		wb := &syncBuf{}
		fb := newTgUpFilter(dc, time.Now())
		fb.wrap(wb)
		// A's replay of parts 1 and 2 arrives BEFORE B's first packet,
		// then a genuinely new part 3.
		done := make(chan struct{})
		go func() {
			writeChunks(t, fa, append(append(append(ca.frame(part(1, 131072)), ca.frame(part(2, 131072))...), ca.frame(part(9, 40))...), ca.frame(part(3, 131072))...))
			close(done)
		}()
		time.Sleep(20 * time.Millisecond)
		writeChunks(t, fb, append(append([]byte(nil), cb.hdr...), cb.frame(part(5, 131072))...))
		<-done
		got := tgServerPayloads(t, ca, wa.Bytes())
		var ids []byte
		for _, g := range got {
			ids = append(ids, g[0])
		}
		if !bytes.Equal(ids, []byte{1, 2, 9, 3}) {
			t.Fatalf("tag %x: server got packets %v, want [1 2 9 3]", tag, ids)
		}
		if gb := tgServerPayloads(t, cb, wb.Bytes()); len(gb) != 1 || gb[0][0] != 5 {
			t.Fatalf("stream B changed")
		}
		fa.close()
		fb.close()
		tgHold = oldHold
	}
}

func TestTgDedupeDownlinkKeepsReplay(t *testing.T) {
	const dc = "149.154.167.91:443"
	oldHold := tgHold
	tgHold = 100 * time.Millisecond
	defer func() { tgHold = oldHold }()
	ca := newTgClient(t, 0xef)
	wa := &syncBuf{}
	fa := newTgUpFilter(dc, time.Now())
	fa.wrap(wa)
	writeChunks(t, fa, append(append([]byte(nil), ca.hdr...), ca.frame(part(1, 131072))...))
	fa.onDown() // the DC answered: part 1 is no repeat candidate any more
	cb := newTgClient(t, 0xef)
	fb := newTgUpFilter(dc, time.Now())
	fb.wrap(&syncBuf{})
	writeChunks(t, fb, append(append([]byte(nil), cb.hdr...), cb.frame(part(5, 131072))...))
	writeChunks(t, fa, ca.frame(part(2, 131072)))
	got := tgServerPayloads(t, ca, wa.Bytes())
	if len(got) != 2 {
		t.Fatalf("got %d packets, want 2 (nothing dropped)", len(got))
	}
	fa.close()
	fb.close()
}

func TestTgDedupePassesOtherProtocols(t *testing.T) {
	w := &syncBuf{}
	f := newTgUpFilter("149.154.167.99:443", time.Now())
	f.wrap(w)
	hello := append([]byte{0x16, 0x03, 0x01, 0x02, 0x00}, bytes.Repeat([]byte{0xab}, 300)...)
	writeChunks(t, f, hello)
	small := []byte("GET / HTTP/1.1\r\n\r\n")
	f2 := newTgUpFilter("149.154.167.99:80", time.Now())
	w2 := &syncBuf{}
	f2.wrap(w2)
	f2.Write(small)
	if !bytes.Equal(w.Bytes(), hello) || !bytes.Equal(w2.Bytes(), small) {
		t.Fatalf("non-Telegram bytes changed")
	}
	f.close()
	f2.close()
}

// (beta34) tgnet opens all upload sockets at once: every CONNECT request
// lands before any part is sent. The reply (setOpened) is what counts.
func TestTgDedupeParallelConnects(t *testing.T) {
	const dc = "149.154.167.93:443"
	oldHold := tgHold
	tgHold = 200 * time.Millisecond
	defer func() { tgHold = oldHold }()
	req := time.Now()
	ca, cb := newTgClient(t, 0xef), newTgClient(t, 0xef)
	fa, fb := newTgUpFilter(dc, req), newTgUpFilter(dc, req)
	wa, wb := &syncBuf{}, &syncBuf{}
	fa.wrap(wa)
	fb.wrap(wb)
	time.Sleep(5 * time.Millisecond)
	fa.setOpened(time.Now())
	writeChunks(t, fa, append(append([]byte(nil), ca.hdr...), ca.frame(part(1, 131072))...))
	time.Sleep(5 * time.Millisecond)
	fb.setOpened(time.Now())
	done := make(chan struct{})
	go func() { writeChunks(t, fa, ca.frame(part(1, 131072))); close(done) }()
	time.Sleep(10 * time.Millisecond)
	writeChunks(t, fb, append(append([]byte(nil), cb.hdr...), cb.frame(part(2, 131072))...))
	<-done
	if got := tgServerPayloads(t, ca, wa.Bytes()); len(got) != 1 {
		t.Fatalf("server got %d packets on A, want 1 (replay dropped)", len(got))
	}
	fa.close()
	fb.close()
}
