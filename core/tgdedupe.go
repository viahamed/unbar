package core

// (1.0.7-beta33) Telegram upload replay filter.
//
// tgnet (Telegram's network library) re-sends every upload part still in
// flight, on the same socket, each time ANOTHER upload connection to the
// same data centre connects: ConnectionsManager::onConnectionConnected ->
// processRequestQueue(forceThisRequest). Its "must not resend on siblings"
// guard covers download connections only. With 8 upload connections that
// open together, every in-flight 128 KB part crossed the tunnel up to 8
// times: the beta32 field test moved 26 MB for a 6 MB file (2026-12-21 net
// log: 228 part sends for 48 parts, 138 of them same-socket repeats). The
// server already holds the first copy (same TCP stream, same msg_id), so a
// repeat is pure waste and the DC ignores it.
//
// The filter sees the plaintext transport framing: a direct DC connection
// uses obfuscated2 with no secret, so its AES-256-CTR key and IV are in the
// 64-byte header itself. It decrypts the client's stream, counts transport
// packets, and drops a repeat burst: after an upload sibling to the same DC
// connects (confirmed by its own first packet being a big one), each other
// stream may drop as many big packets as it had sent before that connect
// and not had any downlink for since, less any it already forwarded after
// the connect. What is forwarded is encrypted again with the server-side
// counter, so the server decrypts the shortened stream unchanged. Anything
// it cannot parse (MTProxy secrets, fake-TLS, unknown tag) passes untouched.

import (
	"crypto/aes"
	"crypto/cipher"
	"encoding/binary"
	"io"
	"net"
	"sync"
	"sync/atomic"
	"time"
)

var (
	// tgDedupeOn is the kill switch (a var so tests can compare).
	tgDedupeOn = true
	// tgBigFrame: a transport packet at least this large is an upload part
	// (saveBigFilePart is 128 KiB plus headers; small file parts 32 KiB+).
	tgBigFrame = 24 << 10
	// tgHold: how long a possible repeat waits for its sibling's
	// confirmation (the replay can reach us a little before the sibling's
	// own first packet does).
	tgHold = 300 * time.Millisecond
	// tgBudgetLife: a confirmed connect allows drops for this long after it.
	tgBudgetLife = 1500 * time.Millisecond
	// tgMaxFrame: a length beyond this means the parse is off.
	tgMaxFrame = 4 << 20
)

// tgDupFrames / tgDupBytes count dropped repeat packets (Stats).
var tgDupFrames, tgDupBytes atomic.Int64

type tgGroup struct {
	streams map[*tgUpFilter]struct{}
}

var (
	tgMu     sync.Mutex
	tgGroups = map[string]*tgGroup{}
)

func tgGroupKey(hostport string) string {
	host, _, err := net.SplitHostPort(hostport)
	if err != nil {
		return hostport
	}
	return host
}

type tgUpFilter struct {
	key      string
	openedAt time.Time
	w        io.Writer

	// Parse state (writer goroutine only).
	mode    int // 0 header, 1 frames, 2 passthrough, 3 re-encrypt only
	hdr     []byte
	dec     cipher.Stream
	enc     cipher.Stream
	tag     byte
	lenBuf  []byte
	remain  int
	drop    bool
	dropped bool // any packet dropped: offsets differ from here on
	out     []byte

	// Dedupe state, under tgMu.
	registered bool
	firstSeen  bool
	unans      []time.Time // big packets forwarded since the last downlink
	budget     int
	budgetAt   time.Time
}

func newTgUpFilter(hostport string, openedAt time.Time) *tgUpFilter {
	return &tgUpFilter{key: tgGroupKey(hostport), openedAt: openedAt}
}

// setOpened marks when the app saw this socket connect (the SOCKS reply).
func (f *tgUpFilter) setOpened(t time.Time) {
	tgMu.Lock()
	f.openedAt = t
	tgMu.Unlock()
}

// wrap returns the writer the upstream copy writes into.
func (f *tgUpFilter) wrap(w io.Writer) io.Writer {
	f.w = w
	return f
}

// onDown: any byte from the DC answers (or at least acks) what was sent,
// so nothing earlier is a candidate any more.
func (f *tgUpFilter) onDown() {
	tgMu.Lock()
	f.unans = f.unans[:0]
	f.budget = 0
	tgMu.Unlock()
}

func (f *tgUpFilter) close() {
	tgMu.Lock()
	if g := tgGroups[f.key]; g != nil {
		delete(g.streams, f)
		if len(g.streams) == 0 {
			delete(tgGroups, f.key)
		}
	}
	tgMu.Unlock()
}

func (f *tgUpFilter) flush() error {
	if len(f.out) == 0 {
		return nil
	}
	_, err := f.w.Write(f.out)
	f.out = f.out[:0]
	return err
}

func (f *tgUpFilter) Write(p []byte) (int, error) {
	n := len(p)
	switch f.mode {
	case 2:
		_, err := f.w.Write(p)
		if err != nil {
			return 0, err
		}
		return n, nil
	case 3:
		buf := make([]byte, len(p))
		f.dec.XORKeyStream(buf, p)
		f.enc.XORKeyStream(buf, buf)
		_, err := f.w.Write(buf)
		if err != nil {
			return 0, err
		}
		return n, nil
	}
	if f.mode == 0 {
		if len(f.hdr) == 0 && len(p) < 64 {
			// tgnet's first write is the 64-byte header plus a length
			// prefix. Anything shorter is another protocol (a small
			// request that waits for its answer): never hold it.
			f.mode = 2
			_, err := f.w.Write(p)
			if err != nil {
				return 0, err
			}
			return n, nil
		}
		need := 64 - len(f.hdr)
		if len(p) < need {
			f.hdr = append(f.hdr, p...)
			return n, nil
		}
		f.hdr = append(f.hdr, p[:need]...)
		p = p[need:]
		if !f.startFrames() {
			f.mode = 2
			if _, err := f.w.Write(f.hdr); err != nil {
				return 0, err
			}
			if len(p) > 0 {
				if _, err := f.w.Write(p); err != nil {
					return 0, err
				}
			}
			return n, nil
		}
		f.out = append(f.out[:0], f.hdr...)
	}
	plain := make([]byte, len(p))
	f.dec.XORKeyStream(plain, p)
	for len(plain) > 0 {
		if f.mode == 3 {
			// Parse lost mid-chunk: re-encrypt the rest as is.
			f.emit(plain)
			break
		}
		if f.remain == 0 {
			hl := f.headerLen(plain)
			take := hl - len(f.lenBuf)
			if take > len(plain) {
				take = len(plain)
			}
			f.lenBuf = append(f.lenBuf, plain[:take]...)
			plain = plain[take:]
			if len(f.lenBuf) < f.headerLen(nil) {
				continue
			}
			size := f.frameLen()
			if size <= 0 || size > tgMaxFrame {
				// Not a framing we understand after all.
				f.emit(f.lenBuf)
				f.lenBuf = f.lenBuf[:0]
				if !f.dropped {
					// Offsets still equal: hand the rest over untouched.
					if err := f.flush(); err != nil {
						return 0, err
					}
					f.mode = 2
					if len(p) > 0 {
						if _, err := f.w.Write(p[len(p)-len(plain):]); err != nil {
							return 0, err
						}
					}
					return n, nil
				}
				f.mode = 3
				continue
			}
			if err := f.flush(); err != nil {
				return 0, err
			}
			f.drop = f.decide(size)
			if !f.drop {
				f.emit(f.lenBuf)
			}
			f.lenBuf = f.lenBuf[:0]
			f.remain = size
			continue
		}
		k := f.remain
		if k > len(plain) {
			k = len(plain)
		}
		if !f.drop {
			f.emit(plain[:k])
		}
		plain = plain[k:]
		f.remain -= k
	}
	if err := f.flush(); err != nil {
		return 0, err
	}
	return n, nil
}

func (f *tgUpFilter) emit(b []byte) {
	start := len(f.out)
	f.out = append(f.out, b...)
	f.enc.XORKeyStream(f.out[start:], f.out[start:])
}

func (f *tgUpFilter) startFrames() bool {
	if !tgDedupeOn {
		return false
	}
	block, err := aes.NewCipher(f.hdr[8:40])
	if err != nil {
		return false
	}
	iv := f.hdr[40:56]
	f.dec = cipher.NewCTR(block, iv)
	dh := make([]byte, 64)
	f.dec.XORKeyStream(dh, f.hdr)
	t := dh[56]
	if dh[57] != t || dh[58] != t || dh[59] != t || (t != 0xef && t != 0xee && t != 0xdd) {
		return false
	}
	f.tag = t
	f.enc = cipher.NewCTR(block, iv)
	f.enc.XORKeyStream(dh, dh) // advance past the header (forwarded raw)
	f.mode = 1
	tgMu.Lock()
	g := tgGroups[f.key]
	if g == nil {
		g = &tgGroup{streams: map[*tgUpFilter]struct{}{}}
		tgGroups[f.key] = g
	}
	g.streams[f] = struct{}{}
	f.registered = true
	tgMu.Unlock()
	return true
}

// headerLen: bytes in this packet's length prefix (b = the bytes after
// what lenBuf already holds; nil to ask with lenBuf alone).
func (f *tgUpFilter) headerLen(b []byte) int {
	if f.tag != 0xef {
		return 4
	}
	var first byte
	if len(f.lenBuf) > 0 {
		first = f.lenBuf[0]
	} else if len(b) > 0 {
		first = b[0]
	} else {
		return 1
	}
	if first&0x7f == 0x7f {
		return 4
	}
	return 1
}

func (f *tgUpFilter) frameLen() int {
	if f.tag != 0xef {
		return int(binary.LittleEndian.Uint32(f.lenBuf) & 0x7fffffff)
	}
	if f.lenBuf[0]&0x7f != 0x7f {
		return int(f.lenBuf[0]&0x7f) * 4
	}
	return int(uint32(f.lenBuf[1])|uint32(f.lenBuf[2])<<8|uint32(f.lenBuf[3])<<16) * 4
}

// decide reports whether the packet of this size is a repeat to drop.
func (f *tgUpFilter) decide(size int) bool {
	big := size >= tgBigFrame
	now := time.Now()
	tgMu.Lock()
	defer tgMu.Unlock()
	if !f.firstSeen {
		f.firstSeen = true
		if big {
			f.confirmLocked()
			f.unans = append(f.unans, now)
		}
		return false
	}
	if !big {
		return false
	}
	if len(f.unans) > 0 {
		deadline := now.Add(tgHold)
		for {
			if f.budget > 0 && time.Since(f.budgetAt) <= tgBudgetLife {
				f.budget--
				f.dropped = true
				tgDupFrames.Add(1)
				tgDupBytes.Add(int64(size))
				return true
			}
			if len(f.unans) == 0 || !time.Now().Before(deadline) {
				break
			}
			tgMu.Unlock()
			time.Sleep(10 * time.Millisecond)
			tgMu.Lock()
		}
	}
	f.unans = append(f.unans, time.Now())
	return false
}

// confirmLocked: f is a new upload connection (its first packet is a big
// one). tgnet answers that connect by replaying, on every other upload
// socket to this DC, each part those sockets sent and have no answer for.
func (f *tgUpFilter) confirmLocked() {
	g := tgGroups[f.key]
	if g == nil {
		return
	}
	at := f.openedAt
	for o := range g.streams {
		if o == f {
			continue
		}
		before, after := 0, 0
		for _, t := range o.unans {
			if t.Before(at) {
				before++
			} else {
				after++
			}
		}
		// Replays already forwarded after the connect are at most
		// "after", so this never exceeds the replays still to come.
		if b := before - after; b > 0 {
			o.budget = b
			o.budgetAt = time.Now()
		}
	}
}

// tgDownNotify wraps the downstream writer to report downlink bytes.
type tgDownNotify struct {
	w io.Writer
	f *tgUpFilter
}

func (d *tgDownNotify) Write(p []byte) (int, error) {
	if len(p) > 0 {
		d.f.onDown()
	}
	return d.w.Write(p)
}
