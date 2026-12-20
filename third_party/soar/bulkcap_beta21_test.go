package soar

import (
	"testing"
	"time"
)

// (1.0.7-beta21) The bulk byte budget follows the light reply latency.
func TestBulkBudgetAIMD(t *testing.T) {
	if !bulkBudgetOn {
		t.Skip("bulk budget off (beta22)")
	}
	s := &session{client: true}
	now := time.Now()
	if !s.bulkAllowedLocked(now) {
		t.Fatal("fresh budget refused")
	}
	s.spendBulkLocked(bulkCapStart + 1)
	if s.bulkAllowedLocked(now) {
		t.Fatal("spent budget allowed")
	}
	// Slow light replies: the cap falls.
	s.lightAt, s.lightEWMA = now, 5*time.Second
	s.bulkAllowedLocked(now.Add(bulkAdjEvery))
	if s.bulkCap >= bulkCapStart {
		t.Fatalf("cap %.0f did not fall", s.bulkCap)
	}
	// Fast light replies: it grows again.
	c0 := s.bulkCap
	s.lightAt, s.lightEWMA = now.Add(2*bulkAdjEvery), 500*time.Millisecond
	s.bulkAllowedLocked(now.Add(2 * bulkAdjEvery))
	if s.bulkCap <= c0 {
		t.Fatalf("cap %.0f did not grow", s.bulkCap)
	}
	// Floor and ceiling.
	s.lightEWMA = time.Minute
	for i := 3; i < 40; i++ {
		s.lightAt = now.Add(time.Duration(i) * bulkAdjEvery)
		s.bulkAllowedLocked(s.lightAt)
	}
	if s.bulkCap != bulkCapMin {
		t.Fatalf("cap %.0f, want floor %d", s.bulkCap, bulkCapMin)
	}
}
