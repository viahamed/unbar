package soar

import (
	"slices"
	"testing"
	"time"
)

// (beta31) A stream that sent a whole part is held out of the order while
// others can send, however long the reply takes (beta28 only put it last
// for 15 s, and the builder fed it from the leftover room).
func TestUplinkWaitingHardHeld(t *testing.T) {
	s, sts := newBulkSession(t, 4, 512<<10)
	s.mu.Lock()
	defer s.mu.Unlock()
	now := time.Now()
	s.upRate = 60 << 10
	for _, st := range sts {
		st.upLastDown = now
	}
	// sts[0] already put a whole 128 KiB part on the wire.
	sts[0].upSentHi = 128 << 10
	sts[0].spending.remove(0, 128<<10)
	sts[0].upPartAt = now.Add(-time.Minute)
	order := s.uplinkOrderLocked(now.Add(time.Minute))
	if slices.Contains(order, sts[0].id) || !sts[0].upHeld {
		t.Fatalf("waiting stream in order=%v held=%v", order, sts[0].upHeld)
	}
	// Fresh bytes of the others stop at the part boundary.
	for _, st := range sts[1:] {
		if st.upCapHi != 128<<10 {
			t.Fatalf("stream %d cap %d, want one part", st.id, st.upCapHi)
		}
	}
	_, _, _, p := s.build(nil, 1<<20, now, 0)
	for _, r := range p.streams {
		if r.hi > 128<<10 {
			t.Fatalf("stream %d sent past the part boundary to %d", r.id, r.hi)
		}
	}
}

// (beta31) When every bulk stream is waiting, exactly one leader is
// released so the link never idles and a part underestimate cannot
// deadlock the upload.
func TestUplinkWaitingLeaderReleased(t *testing.T) {
	s, sts := newBulkSession(t, 4, 512<<10)
	s.mu.Lock()
	defer s.mu.Unlock()
	now := time.Now()
	s.upRate = 60 << 10
	for i, st := range sts {
		st.upLastDown = now
		st.upSentHi = 128 << 10
		st.spending.remove(0, 128<<10)
		st.upPartAt = now.Add(time.Duration(i) * time.Second)
	}
	order := s.uplinkOrderLocked(now.Add(time.Minute))
	if len(order) != 1 || order[0] != sts[0].id {
		t.Fatalf("order=%v, want only the longest-waiting leader", order)
	}
	if sts[0].upHeld {
		t.Fatalf("leader held")
	}
	for _, st := range sts[1:] {
		if !st.upHeld {
			t.Fatalf("non-leader waiting stream %d not held", st.id)
		}
	}
}

// (beta31) Storm copies between replies must not inflate the part
// estimate; a genuinely larger part that repeats is still learned.
func TestPartEstimateRobust(t *testing.T) {
	s, sts := newBulkSession(t, 1, 512<<10)
	s.mu.Lock()
	defer s.mu.Unlock()
	now := time.Now()
	st := sts[0]
	s.upParts = []uint64{128 << 10, 128 << 10, 128 << 10}
	// One contaminated sample: 160 KiB sent between replies.
	st.upLastDown = now.Add(-time.Minute)
	st.upSentAtDown, st.upSentHi = 0, 160<<10
	s.noteDownLocked(st, now)
	if got := s.partEstLocked(); got != 128<<10 {
		t.Fatalf("estimate %d after a contaminated sample, want 128 KiB", got)
	}
	// A real 512 KiB part repeats: learned after three samples.
	for i := 0; i < 3; i++ {
		st.upLastDown = now.Add(-time.Minute)
		st.upSentAtDown, st.upSentHi = 0, 512<<10
		s.noteDownLocked(st, now)
	}
	if got := s.partEstLocked(); got != 512<<10 {
		t.Fatalf("estimate %d after repeated 512 KiB parts", got)
	}
}

// (beta31) The waiting leader rotates after one estimated part while its
// reply may still be in flight, but once the reply is overdue it keeps the
// link: the part is bigger than estimated, and spreading the bytes over
// every waiting stream again is what killed all four 512 KiB connections
// just short of a part in TestTelegramUploadSim.
func TestUplinkWaitingLeaderQuantumThenSticky(t *testing.T) {
	waiting := func(wait time.Duration) (*session, []*stream, time.Time) {
		s, sts := newBulkSession(t, 4, 512<<10)
		now := time.Now()
		s.upRate = 60 << 10
		for i, st := range sts {
			st.upLastDown = now
			st.upSentHi = 128 << 10
			st.spending.remove(0, 128<<10)
			st.upPartAt = now.Add(-wait).Add(time.Duration(i) * time.Second)
		}
		return s, sts, now
	}
	// Reply still plausible: one part of quantum, then the next leader.
	s, sts, now := waiting(3 * time.Second)
	s.mu.Lock()
	if order := s.uplinkOrderLocked(now); len(order) != 1 || order[0] != sts[0].id {
		t.Fatalf("order=%v, want the longest-waiting leader", order)
	}
	sts[0].upSentHi = 256 << 10
	sts[0].spending.remove(0, 256<<10)
	if order := s.uplinkOrderLocked(now.Add(time.Second)); len(order) != 1 || order[0] != sts[1].id {
		t.Fatalf("order=%v, want the lead rotated after one part", order)
	}
	s.mu.Unlock()
	// Reply overdue: no rotation, however much the leader sends.
	s, sts, now = waiting(time.Minute)
	s.mu.Lock()
	defer s.mu.Unlock()
	if order := s.uplinkOrderLocked(now); len(order) != 1 || order[0] != sts[0].id {
		t.Fatalf("order=%v, want the longest-waiting leader", order)
	}
	sts[0].upSentHi = 512 << 10
	sts[0].spending.remove(0, 512<<10)
	sts[0].spending.add(512<<10, 1<<61)
	if order := s.uplinkOrderLocked(now.Add(time.Second)); len(order) != 1 || order[0] != sts[0].id {
		t.Fatalf("order=%v, want the overdue leader kept until its reply", order)
	}
}

// (beta31) The first part samples already raise the estimate above the
// 128 KiB default; waiting for three samples took longer than tgnet's
// timer. A short early sample never lowers it below the default.
func TestPartEstimateEarlySamples(t *testing.T) {
	s, _ := newBulkSession(t, 1, 512<<10)
	s.mu.Lock()
	defer s.mu.Unlock()
	for _, tc := range []struct {
		samples []uint64
		want    uint64
	}{
		{nil, 128 << 10},
		{[]uint64{64 << 10}, 128 << 10},
		{[]uint64{632 << 10}, 632 << 10},
		{[]uint64{632 << 10, 512 << 10}, 512 << 10},
		{[]uint64{512 << 10, 128 << 10}, 128 << 10},
	} {
		s.upParts = tc.samples
		if got := s.partEstLocked(); got != tc.want {
			t.Fatalf("samples %v: estimate %d, want %d", tc.samples, got, tc.want)
		}
	}
}
