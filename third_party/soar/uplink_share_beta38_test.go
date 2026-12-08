package soar

import (
	"strings"
	"testing"
	"time"
)

// (1.0.5-beta38) Oldest-first with a minority share: while the oldest bulk
// stream is still sending, each younger bulk stream keeps getting bytes (so
// none goes without acks long enough to be reaped), and the oldest keeps the
// clear majority so it still finishes first.
func TestUplinkBulkShare(t *testing.T) {
	cfg := streamConfig{StreamWindow: 1 << 17, SendBuffer: 64 << 10, MaxStreams: 8}
	s := newSession(true, cfg, &packetCipher{}, &packetCipher{})
	s.wakeFn = func() {}
	s.mu.Lock()
	var sts []*stream
	for i := 0; i < 3; i++ {
		st, _ := s.openStream()
		sts = append(sts, st)
	}
	s.mu.Unlock()
	for _, st := range sts {
		st.wdl.set(time.Now().Add(50 * time.Millisecond))
		if n, _ := (&Conn{st: st}).Write(make([]byte, 48<<10)); n != 48<<10 {
			t.Fatalf("bulk write %d", n)
		}
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	for _, st := range sts {
		st.smax = 1 << 20
	}
	sent := map[uint64]uint64{}
	oldest := sts[0].id
	for i := 0; i < 5000 && s.hasData(); i++ {
		_, _, _, p := s.build(nil, 150, time.Now(), 0)
		if p == nil {
			break
		}
		for _, r := range p.streams {
			sent[r.id] += r.hi - r.lo
		}
		if sent[oldest] >= 24<<10 {
			break // halfway through the oldest: judge the shares here
		}
	}
	a, b, c := sent[sts[0].id], sent[sts[1].id], sent[sts[2].id]
	if b == 0 || c == 0 {
		t.Fatalf("a younger bulk stream was starved: a=%d b=%d c=%d", a, b, c)
	}
	if a < 2*(b+c) {
		t.Fatalf("oldest lost its majority: a=%d b=%d c=%d", a, b, c)
	}
}

// (1.0.5-beta38) A bulk client stream leaves one close record saying how it
// ended; a light one that ended normally leaves none.
func TestStreamCloseRecord(t *testing.T) {
	cfg := streamConfig{StreamWindow: 1 << 17, SendBuffer: 64 << 10, MaxStreams: 8}
	s := newSession(true, cfg, &packetCipher{}, &packetCipher{})
	s.wakeFn = func() {}
	s.mu.Lock()
	bulk, _ := s.openStream()
	light, _ := s.openStream()
	s.mu.Unlock()
	bulk.wdl.set(time.Now().Add(50 * time.Millisecond))
	(&Conn{st: bulk}).Write(make([]byte, 20<<10))
	(&Conn{st: light}).Write(make([]byte, 100))

	bc := &Conn{st: bulk}
	bc.SetCloseNote("wd-stall")
	s.mu.Lock()
	bulk.abort(ErrStreamReset)
	s.maybeRemove(bulk)
	light.abort(nil)
	light.rfin, light.sfin = true, true
	s.maybeRemove(light)
	s.mu.Unlock()

	recs, dropped := s.drainCloseLog()
	if dropped != 0 {
		t.Fatalf("dropped %d", dropped)
	}
	var gotBulk bool
	for _, r := range recs {
		if strings.Contains(r, "up=20480") && strings.Contains(r, "first=abort:") && strings.Contains(r, ":wd-stall") && strings.Contains(r, "unacked=20480") {
			gotBulk = true
		}
	}
	if !gotBulk {
		t.Fatalf("no bulk close record in %q", recs)
	}
	if again, _ := s.drainCloseLog(); len(again) != 0 {
		t.Fatalf("drain did not clear: %q", again)
	}
}
