package soar

import (
	"testing"
	"time"
)

func TestUnverifiedBackoff(t *testing.T) {
	want := map[int]time.Duration{3: 2 * time.Second, 4: 4 * time.Second, 5: 8 * time.Second, 7: 32 * time.Second, 8: 60 * time.Second, 50: 60 * time.Second}
	for n, w := range want {
		if g := unverifiedBackoff(n); g != w {
			t.Errorf("unverifiedBackoff(%d)=%v want %v", n, g, w)
		}
	}
}
