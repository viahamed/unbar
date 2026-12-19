package soar

import (
	"testing"
	"time"
)

// (1.0.7-beta13) With every in-flight slot taken, a light stream's bytes still
// go out at once (light reserve), and twice (another path), while a bulk
// stream's do not.
func TestLightDataUsesReserveWhenSaturated(t *testing.T) {
	c := gapClient(t, Config{Resolvers: []string{"192.0.2.1:53", "192.0.2.2:53"}, TCP: "off"})
	cs := establish(c)
	c.mu.Lock()
	defer c.mu.Unlock()
	now := time.Now()
	for _, p := range c.paths {
		p.verified = true
		p.cwnd = 4096
	}
	maxQ := c.effectiveMaxInflightLocked()
	for i := 0; i < maxQ; i++ {
		c.pending[uint16(60000-i)] = &pendingQuery{txn: uint16(60000 - i), p: c.paths[0], sess: cs, poll: true, deadline: now.Add(time.Minute)}
	}
	cs.mu.Lock()
	st, err := cs.openStream()
	if err != nil {
		cs.mu.Unlock()
		t.Fatal(err)
	}
	cs.ctrlQ = nil
	put := func(st *stream, n int) {
		st.sbuf = append(st.sbuf, make([]byte, n)...)
		st.smax = 1 << 40
		st.spending.add(st.sbase, st.send())
	}
	put(st, 300)
	if !cs.hasLightDataLocked() {
		cs.mu.Unlock()
		t.Fatal("a 300-byte stream should be light")
	}
	cs.mu.Unlock()

	before := len(c.pending)
	c.fillLocked(now)
	sent := len(c.pending) - before
	if sent < 2 {
		t.Fatalf("light data at a full in-flight cap: %d queries sent, want 2 (reserve + its copy)", sent)
	}
	if sent > lightReserve {
		t.Fatalf("sent %d past the cap, reserve is %d", sent, lightReserve)
	}

	// Bulk only: nothing past the cap.
	cs.mu.Lock()
	delete(cs.streams, st.id)
	b, err := cs.openStream()
	if err != nil {
		cs.mu.Unlock()
		t.Fatal(err)
	}
	cs.ctrlQ, cs.lostQ = nil, nil
	// Past its first chunk (see needsFirstChunkLocked).
	b.sbase, b.upSentHi, b.upSentAtDown, b.upWrittenAtDown = 1<<20, 1<<20, 1<<20, 1<<20
	put(b, 600<<10)
	light := cs.hasLightDataLocked()
	cs.mu.Unlock()
	if light {
		t.Fatal("a 600 KiB upload is not light")
	}
	before = len(c.pending)
	c.fillLocked(now)
	if n := len(c.pending) - before; n != 0 {
		t.Fatalf("bulk data at a full cap sent %d queries, want 0", n)
	}
}
