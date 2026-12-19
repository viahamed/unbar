package soar

import (
	"context"
	"errors"
	"testing"
	"time"
)

// (1.0.7-beta11) A dial at the stream cap waits for a slot rather than failing at once, and
// still fails when the caller's context ends first.
func TestDialWaitsForStreamSlot(t *testing.T) {
	c := gapClient(t, Config{Resolvers: []string{"192.0.2.1:53"}, TCP: "off"})
	cs := establish(c) // MaxStreams 4
	cs.mu.Lock()
	var held []*stream
	for range 4 {
		st, err := cs.openStream()
		if err != nil {
			t.Fatal(err)
		}
		held = append(held, st)
	}
	cs.mu.Unlock()

	ctx, cancel := context.WithTimeout(context.Background(), 300*time.Millisecond)
	defer cancel()
	if _, err := c.DialContext(ctx, "tcp", "example.com:443"); !errors.Is(err, errTooManyStreams) {
		t.Fatalf("dial at the cap with a short context: %v, want too many streams", err)
	}

	go func() {
		time.Sleep(300 * time.Millisecond)
		cs.mu.Lock()
		delete(cs.streams, held[0].id)
		cs.mu.Unlock()
	}()
	start := time.Now()
	conn, err := c.DialContext(context.Background(), "tcp", "example.com:443")
	if err != nil {
		t.Fatalf("dial did not wait for the freed slot: %v", err)
	}
	conn.Close()
	if d := time.Since(start); d < 250*time.Millisecond || d > 3*time.Second {
		t.Fatalf("dial took %v", d)
	}
}
