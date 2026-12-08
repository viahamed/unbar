package soar

import (
	"testing"
	"time"
)

func newBulkSession(t *testing.T, n, size int) (*session, []*stream) {
	t.Helper()
	cfg := streamConfig{StreamWindow: 1 << 20, SendBuffer: 1 << 20, MaxStreams: 32}
	s := newSession(true, cfg, &packetCipher{}, &packetCipher{})
	s.wakeFn = func() {}
	var sts []*stream
	for i := 0; i < n; i++ {
		s.mu.Lock()
		st, _ := s.openStream()
		s.mu.Unlock()
		st.wdl.set(time.Now().Add(50 * time.Millisecond))
		if w, _ := (&Conn{st: st}).Write(make([]byte, size)); w != size {
			t.Fatalf("bulk write %d", w)
		}
		sts = append(sts, st)
	}
	s.mu.Lock()
	for _, st := range sts {
		st.smax = 1 << 30
	}
	s.mu.Unlock()
	return s, sts
}

// (1.0.5-beta39) With many bulk uploads waiting, only the cap's worth are
// served while they have data, and the admitted ones share evenly.
func TestUplinkBulkAdmission(t *testing.T) {
	s, sts := newBulkSession(t, 8, 200<<10)
	s.mu.Lock()
	defer s.mu.Unlock()
	capK := s.bulkActiveCapLocked() // upRate 0: bulkActiveMin
	sent := map[uint64]uint64{}
	for i := 0; i < 1500; i++ {
		_, _, _, p := s.build(nil, 150, time.Now(), 0)
		if p == nil {
			break
		}
		for _, r := range p.streams {
			sent[r.id] += r.hi - r.lo
		}
	}
	served := 0
	for _, st := range sts {
		if sent[st.id] > 0 {
			served++
		}
	}
	if served != capK {
		t.Fatalf("served %d bulk streams, want cap %d: %v", served, capK, sent)
	}
	a, b := sent[sts[0].id], sent[sts[1].id]
	if a == 0 || b == 0 || a > 2*b || b > 2*a {
		t.Fatalf("admitted streams not sharing: %d %d", a, b)
	}
	if sts[5].upActive {
		t.Fatalf("stream 5 should be waiting")
	}
}

// (1.0.5-beta39) Waiting streams take the room admitted ones can't use, so
// no uplink capacity is left idle.
func TestUplinkWorkConserving(t *testing.T) {
	s, sts := newBulkSession(t, 4, 64<<10)
	s.mu.Lock()
	defer s.mu.Unlock()
	s.build(nil, 150, time.Now(), 0) // admit
	for _, st := range sts {
		if st.upActive {
			st.smax = st.sbase // flow-blocked
		}
	}
	_, _, _, p := s.build(nil, 150, time.Now(), 0)
	if p == nil || len(p.streams) == 0 {
		t.Fatalf("blocked admitted streams left the packet empty")
	}
	for _, r := range p.streams {
		if s.streams[r.id].upActive {
			t.Fatalf("blocked stream %d sent", r.id)
		}
	}
}

// (1.0.5-beta39) An admitted stream yields its slot after bulkQuantum while
// others wait, and a stream with nothing left frees its slot at once.
func TestUplinkQuantumRotation(t *testing.T) {
	s, sts := newBulkSession(t, 3, 900<<10)
	s.mu.Lock()
	defer s.mu.Unlock()
	third := sts[2]
	for i := 0; i < 20000 && third.sbase == 0 && !third.upActive; i++ {
		_, _, _, p := s.build(nil, 1200, time.Now(), 0)
		if p == nil {
			break
		}
	}
	if !third.upActive {
		t.Fatalf("third stream never admitted after quantum")
	}
}

// (1.0.5-beta39) A waiting stream reports UplinkQueued; an admitted one and a
// flow-blocked one do not.
func TestUplinkQueuedFlag(t *testing.T) {
	s, sts := newBulkSession(t, 3, 64<<10)
	s.mu.Lock()
	s.build(nil, 150, time.Now(), 0)
	var waiting *stream
	for _, st := range sts {
		if !st.upActive {
			waiting = st
		}
	}
	active := sts[0]
	s.mu.Unlock()
	if waiting == nil || !(&Conn{st: waiting}).UplinkQueued() {
		t.Fatalf("waiting stream not queued")
	}
	if (&Conn{st: active}).UplinkQueued() {
		t.Fatalf("admitted stream reported queued")
	}
	s.mu.Lock()
	waiting.smax = waiting.sbase
	s.mu.Unlock()
	if (&Conn{st: waiting}).UplinkQueued() {
		t.Fatalf("flow-blocked stream reported queued")
	}
}
