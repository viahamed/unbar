package soar

import (
	"fmt"
	"testing"
	"time"
)

// (1.0.7-beta6) The upload boost: above 512, in steps, only while a bulk
// upload is live on many clean carriers; gone at once on loss, on mass
// suspensions, or when the upload ends.
func TestUploadBoost(t *testing.T) {
	var rs []string
	for i := 1; i <= 40; i++ {
		rs = append(rs, fmt.Sprintf("192.0.2.%d:53", i))
	}
	c := gapClient(t, Config{Resolvers: rs, TCP: "off", MaxInflight: 256})
	c.mu.Lock()
	defer c.mu.Unlock()
	cs := establish(c)
	setLive := func(n int) {
		c.pending = make(map[uint16]*pendingQuery)
		for i := 0; i < n; i++ {
			c.pending[uint16(i)] = liveQuery(c.paths[0])
		}
	}
	setLoss := func(lost int) {
		for _, p := range c.paths {
			p.verified = true
			p.successes = carrierMinSuccesses
			setLossRate(t, p, lost, 20)
		}
	}
	upload := func(on bool) {
		cs.mu.Lock()
		defer cs.mu.Unlock()
		for id := range cs.streams {
			delete(cs.streams, id)
		}
		if on {
			st := newStream(cs.session, 1)
			st.sbuf = make([]byte, 64<<10)
			st.spending.add(0, 64<<10)
			cs.streams[1] = st
		}
	}
	tick := func() {
		c.upBoostAt = time.Time{} // let each tick be a rise opportunity
		c.updateAdaptedMaxInflightLocked()
		c.updateUpBoostLocked(time.Now())
	}

	setLoss(0)
	upload(true)
	setLive(250)
	tick() // 256 -> 512 (the beta10 rise); no boost yet at a 256 cap
	if got := c.effectiveMaxInflightLocked(); got != 512 {
		t.Fatalf("first rise: %d, want 512", got)
	}
	setLive(500)
	tick()
	if got := c.effectiveMaxInflightLocked(); got != 640 {
		t.Fatalf("boost step 1: %d, want 640", got)
	}
	setLive(600)
	tick()
	tick() // live 600 < 90% of 768: no further rise
	if got := c.effectiveMaxInflightLocked(); got != 768 {
		t.Fatalf("boost step 2 then hold: %d, want 768", got)
	}
	for range 10 {
		setLive(c.effectiveMaxInflightLocked())
		tick()
	}
	// 40 carriers x 24 = 960 ceiling.
	if got := c.effectiveMaxInflightLocked(); got != 960 {
		t.Fatalf("ceiling: %d, want 960", got)
	}
	// Mass suspensions drop the boost (not the 512 base).
	for _, p := range c.paths[:upBoostMaxSuspended] {
		p.suspended = time.Now().Add(time.Minute)
	}
	tick()
	if got := c.effectiveMaxInflightLocked(); got != 512 {
		t.Fatalf("suspensions: %d, want 512", got)
	}
	for _, p := range c.paths {
		p.suspended = time.Time{}
	}
	setLive(500)
	tick()
	if got := c.effectiveMaxInflightLocked(); got != 640 {
		t.Fatalf("re-rise: %d, want 640", got)
	}
	// Upload ends: boost gone.
	upload(false)
	tick()
	if got := c.effectiveMaxInflightLocked(); got != 512 {
		t.Fatalf("no upload: %d, want 512", got)
	}
	// Loss above the fall threshold drops everything to the base.
	upload(true)
	setLive(500)
	tick()
	setLoss(8) // 0.40
	tick()
	if got := c.effectiveMaxInflightLocked(); got != 256 {
		t.Fatalf("lossy: %d, want 256", got)
	}
}

// Too few carriers: no boost, whatever else holds.
func TestUploadBoostNeedsCarriers(t *testing.T) {
	var rs []string
	for i := 1; i <= 10; i++ {
		rs = append(rs, fmt.Sprintf("192.0.2.%d:53", i))
	}
	c := gapClient(t, Config{Resolvers: rs, TCP: "off", MaxInflight: 256})
	c.mu.Lock()
	defer c.mu.Unlock()
	cs := establish(c)
	for _, p := range c.paths {
		p.verified = true
		p.successes = carrierMinSuccesses
		setLossRate(t, p, 0, 20)
	}
	cs.mu.Lock()
	st := newStream(cs.session, 1)
	st.sbuf = make([]byte, 64<<10)
	st.spending.add(0, 64<<10)
	cs.streams[1] = st
	cs.mu.Unlock()
	c.pending = make(map[uint16]*pendingQuery)
	for i := 0; i < 510; i++ {
		c.pending[uint16(i)] = liveQuery(c.paths[0])
	}
	c.adaptedMaxInflight = adaptedMaxInflightHigh
	for range 5 {
		c.upBoostAt = time.Time{}
		c.updateUpBoostLocked(time.Now())
	}
	if got := c.effectiveMaxInflightLocked(); got != 512 {
		t.Fatalf("10 carriers: %d, want 512", got)
	}
}
