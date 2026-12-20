package soar

import (
	"testing"
	"time"
)

// (1.0.7-beta27) A stream stops sending new ground once it has pieceCap frames
// ahead of its oldest unacked byte, and resumes as acks free pieces.
func TestPieceCapBoundsFramesAhead(t *testing.T) {
	s, sts := newBulkSession(t, 1, 512<<10)
	s.mu.Lock()
	defer s.mu.Unlock()
	s.pieceCap = 50
	st := sts[0]
	now := time.Now()
	for i := 0; i < 400; i++ {
		_, _, data, _ := s.build(nil, 220, now, 0)
		if !data {
			break
		}
	}
	if n := len(st.pieceStarts); n != 50 {
		t.Fatalf("pieces ahead %d, want 50", n)
	}
	if st.wantsSend() {
		t.Fatalf("capped stream still wants to send")
	}
	st.onAcked(st.sbase, st.pieceStarts[10], false)
	if n := len(st.pieceStarts); n != 40 {
		t.Fatalf("after ack %d pieces, want 40", n)
	}
	if !st.wantsSend() {
		t.Fatalf("stream should resume after acks")
	}
	// A lost hole is still re-sent while capped.
	s.pieceCap = 40
	lo, hi := st.pieceStarts[0], st.pieceStarts[1]
	st.onLost(lo, hi, false)
	if !st.wantsSend() {
		t.Fatalf("hole must stay sendable at the cap")
	}
	sent0, retx0 := s.sentUp, s.retxUp
	s.build(nil, 220, now, 0)
	if s.retxUp-retx0 != hi-lo || s.sentUp-sent0 != hi-lo {
		t.Fatalf("retx %d sent %d, want %d each", s.retxUp-retx0, s.sentUp-sent0, hi-lo)
	}
}

// (1.0.7-beta27) The oldest unacked piece is repaired after 1.5 x srtt, at the
// head of the next packet, and repairs are rate-capped.
func TestHoleRepair(t *testing.T) {
	s, sts := newBulkSession(t, 6, 64<<10)
	s.mu.Lock()
	defer s.mu.Unlock()
	now := time.Now()
	for _, st := range sts { // each stream has two 500-byte frames in flight
		st.spending.remove(st.sbase, st.sbase+1000)
		st.upSentHi = st.sbase + 1000
		st.pieceStarts = []uint64{st.sbase, st.sbase + 500}
	}
	s.ackRTT = time.Second
	s.scanHolesLocked(now)
	if len(s.repairs) != 0 {
		t.Fatalf("repair before the wait")
	}
	s.scanHolesLocked(now.Add(1400 * time.Millisecond))
	if len(s.repairs) != 0 {
		t.Fatalf("repair before 1.5 x srtt")
	}
	later := now.Add(1600 * time.Millisecond)
	s.scanHolesLocked(later)
	if len(s.repairs) != int(repairBurst) {
		t.Fatalf("%d repairs, want burst %d", len(s.repairs), int(repairBurst))
	}
	r := s.repairs[0]
	st := s.streams[r.id]
	if r.lo != st.sbase || r.hi != st.sbase+500 {
		t.Fatalf("repair [%d,%d) sbase %d sentHi %d", r.lo, r.hi, st.sbase, st.upSentHi)
	}
	retx0 := s.retxUp
	_, _, _, pkt := s.build(nil, 400, later, 0)
	if pkt == nil || len(pkt.streams) == 0 || pkt.streams[0].id != r.id || pkt.streams[0].lo != r.lo {
		t.Fatalf("repair not first in packet: %+v", pkt)
	}
	if s.retxUp == retx0 || s.holeRepairs != int(repairBurst) {
		t.Fatalf("retx %d repairs %d", s.retxUp-retx0, s.holeRepairs)
	}
	// The same hole is not repaired again before another 1.5 x srtt.
	s.repairs = nil
	s.repairTok = repairBurst
	s.scanHolesLocked(later.Add(time.Second))
	for _, rp := range s.repairs {
		if rp.id == r.id {
			t.Fatalf("hole repaired again too soon")
		}
	}
	_ = sts
}

// (1.0.7-beta28) Before OPENED a stream sends only its first preOpenedBytes;
// the rest follows once the server reports the dial succeeded.
func TestNoBulkBeforeOpened(t *testing.T) {
	s, sts := newBulkSession(t, 1, 256<<10)
	s.mu.Lock()
	defer s.mu.Unlock()
	st := sts[0]
	st.openedClosed = false
	now := time.Now()
	for i := 0; i < 200; i++ {
		if _, _, data, _ := s.build(nil, 1200, now, 0); !data {
			break
		}
	}
	if st.upSentHi > preOpenedBytes {
		t.Fatalf("sent %d before OPENED, want <= %d", st.upSentHi, preOpenedBytes)
	}
	if st.wantsSend() {
		t.Fatalf("unopened stream past preOpenedBytes still wants to send")
	}
	st.openedClosed = true
	if !st.wantsSend() {
		t.Fatalf("opened stream should send")
	}
	s.build(nil, 1200, now, 0)
	if st.upSentHi <= preOpenedBytes {
		t.Fatalf("no progress after OPENED")
	}
}
