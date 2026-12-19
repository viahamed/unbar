package soar

import (
	"testing"
	"time"
)

// (1.0.7-beta17) With nothing feasible, the stream furthest into its part
// leads and keeps the lead against fresher streams until it is answered.
func TestUplinkLateLeaderSticky(t *testing.T) {
	s, sts := newBulkSession(t, 3, 512<<10)
	s.mu.Lock()
	defer s.mu.Unlock()
	now := time.Now()
	s.upRate = 10 << 10
	s.upWinStart = now
	for _, st := range sts {
		st.upLastDown = now.Add(-30 * time.Second) // all past their deadline
	}
	sts[1].upSentHi = sts[1].upSentAtDown + 200<<10 // furthest along
	sts[2].upSentHi = sts[2].upSentAtDown + 50<<10
	order := s.uplinkOrderLocked(now)
	if order[0] != sts[1].id || s.upLeader != sts[1] {
		t.Fatalf("order %v, want %d first", order, sts[1].id)
	}
	// Another stream gets further, and a fresh one appears: the leader stays.
	sts[2].upSentHi = sts[2].upSentAtDown + 300<<10
	sts[0].upLastDown = now.Add(-20 * time.Second)
	if order = s.uplinkOrderLocked(now); order[0] != sts[1].id {
		t.Fatalf("leader lost the lead: %v", order)
	}
	// Answered: the lead moves on.
	s.noteDownLocked(sts[1], now)
	if s.upLeader != nil {
		t.Fatalf("leader kept after its reply")
	}
}

// (1.0.7-beta17) Without acks the scheduling rate falls after upRateStale.
func TestEffUpRateFallsWithoutAcks(t *testing.T) {
	s := newSession(true, streamConfig{}, &packetCipher{}, &packetCipher{})
	now := time.Now()
	s.upRate = 120 << 10
	s.upWinStart = now.Add(-10 * time.Second)
	s.upWinBytes = 120 << 10
	if r := s.effUpRateLocked(now); r > 13<<10 || r < 11<<10 {
		t.Fatalf("eff rate %.0f, want ~12 KB/s", r)
	}
	s.upWinStart = now.Add(-time.Second)
	if r := s.effUpRateLocked(now); r != s.upRate {
		t.Fatalf("fresh sample: eff %.0f want %.0f", r, s.upRate)
	}
}
