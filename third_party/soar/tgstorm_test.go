package soar

import (
	"fmt"
	"testing"
	"time"
)

// (beta28) tgnet as the 2026-12-20 Telegram debug log shows it (7.7 MB,
// 62 parts of 128 KB): FileUploadOperation keeps `window` saveFilePart
// requests in flight; tgnet spreads them over `nconn` upload connections
// (request i on connection i % nconn). When any upload connection has read
// nothing for 25 s it is closed and reopened (disconnect reason 2), and tgnet
// then sends EVERY unanswered upload request again, each on its own
// connection (a "storm": 54, 30, 20 ... sends in the log). The reopened
// connection's first answer carries new_session_created, which storms again.
// Telegram answers every copy; tgnet takes the first answer per request.

var stormDebug func(string, ...any) // set by a debugging test

type stormCopy struct{ req, size, sent int }

type stormConn struct {
	st       *stream
	q        []stormCopy // copies written, in order; q[:done] fully sent
	done     int
	replies  []struct {
		at  time.Time
		req int
	}
	lastRecv time.Time
	fresh    bool // reopened: its first answer storms (new_session_created)
}

type stormResult struct {
	finished       bool
	dur            time.Duration
	sent, file     int
	storms, kills  int
	firstKill      time.Duration
	copies         int
}

func runTGStorm(t *testing.T, fileSize, part, nconn, window int, rate func(time.Duration) float64, reply func(time.Duration) time.Duration) stormResult {
	t.Helper()
	cfg := streamConfig{StreamWindow: 1 << 20, SendBuffer: 512 << 10, MaxStreams: 256, UpBudgetMin: 128 << 10, UpBudgetMax: 512 << 10}
	s := newSession(true, cfg, &packetCipher{}, &packetCipher{})
	s.wakeFn = func() {}
	start := time.Unix(1_800_000_000, 0)
	now := start
	const base = 1 << 30
	open := func() *stormConn {
		st, err := s.openStream()
		if err != nil {
			t.Fatal(err)
		}
		st.upLastDown = now
		st.sbase = base
		st.upSentHi, st.upSentAtDown = base, base
		st.smax = 1 << 62
		st.upFull = true
		st.openedClosed = true
		return &stormConn{st: st, lastRecv: now}
	}
	nparts := (fileSize + part - 1) / part
	size := func(r int) int { return min(part, fileSize-r*part) }
	conns := make([]*stormConn, nconn)
	for i := range conns {
		conns[i] = open()
	}
	answered := make([]bool, nparts)
	nAns, next := 0, 0
	write := func(c *stormConn, r int) {
		if len(c.replies) == 0 && c.done >= len(c.q) {
			c.lastRecv = now // idle until now: tgnet's timer starts with the request
		}
		c.q = append(c.q, stormCopy{req: r, size: size(r)})
		c.st.sbase += uint64(size(r))
	}
	issue := func() {
		for next < nparts && next-nAns < window {
			write(conns[next%nconn], next)
			next++
		}
	}
	issue()
	var res stormResult
	res.file = fileSize
	storm := func() {
		res.storms++
		for i, c := range conns {
			for r := 0; r < next; r++ {
				if !answered[r] && r%nconn == i {
					write(c, r)
					res.copies++
				}
			}
		}
	}
	kill := func(i int) {
		c := conns[i]
		res.kills++
		if res.firstKill == 0 {
			res.firstKill = now.Sub(start)
		}
		c.st.reset = true
		delete(s.streams, c.st.id)
		for j, id := range s.rr {
			if id == c.st.id {
				s.rr = append(s.rr[:j], s.rr[j+1:]...)
				break
			}
		}
		nc := open()
		nc.fresh = true
		conns[i] = nc
	}
	s.ackRTT = 2 * time.Second
	const chunk = 1024
	for now.Sub(start) < 20*time.Minute {
		now = now.Add(time.Duration(float64(chunk) / rate(now.Sub(start)) * float64(time.Second)))
		for _, c := range conns {
			for len(c.replies) > 0 && !c.replies[0].at.After(now) {
				r := c.replies[0].req
				c.replies = c.replies[1:]
				c.lastRecv = now
				s.noteDownLocked(c.st, now)
				if stormDebug != nil && now.Sub(start) < 60*time.Second {
					stormDebug("%5.1fs reply stream %d req %d", now.Sub(start).Seconds(), c.st.id, r)
				}
				if !answered[r] {
					answered[r] = true
					nAns++
				}
				if c.fresh {
					c.fresh = false
					storm()
				}
			}
		}
		if nAns == nparts {
			res.finished, res.dur = true, now.Sub(start)
			break
		}
		issue()
		for i, c := range conns {
			waiting := len(c.replies) > 0 || c.done < len(c.q)
			if waiting && now.Sub(c.lastRecv) > tgRecvTimeout {
				if stormDebug != nil {
					stormDebug("%5.1fs KILL conn %d stream %d done=%d/%d", now.Sub(start).Seconds(), i, c.st.id, c.done, len(c.q))
				}
				kill(i)
				storm()
			}
		}
		for _, c := range conns {
			if c.done >= len(c.q) {
				c.st.spending = nil
			} else if len(c.st.spending) == 0 {
				c.st.spending.add(c.st.upSentHi, 1<<61)
			}
		}
		ord := s.uplinkOrderLocked(now)
		if stormDebug != nil && now.Sub(start) < 12*time.Second && int(now.Sub(start).Milliseconds())%1000 < 12 {
			var ds []string
			for _, c := range conns {
				ds = append(ds, fmt.Sprintf("%d:dl%.0f u%v d%v h%v light%v", c.st.id, c.st.upLastDown.Add(tgRecvTimeout).Sub(start).Seconds(), c.st.upUrgent, c.st.upDeferred, c.st.upHeld, s.isLightLocked(c.st.id)))
			}
			stormDebug("%5.1fs order=%v rate=%.0f part=%d %v", now.Sub(start).Seconds(), ord, s.upRateEff, s.partEstLocked(), ds)
		}
		for _, id := range ord {
			var c *stormConn
			for _, x := range conns {
				if x.st.id == id {
					c = x
				}
			}
			if c == nil || c.done >= len(c.q) {
				continue
			}
			cp := &c.q[c.done]
			n := min(chunk, cp.size-cp.sent)
			cp.sent += n
			res.sent += n
			c.st.upSentHi += uint64(n)
			s.noteUpBytesLocked(n, now)
			if cp.sent == cp.size {
				c.done++
				c.replies = append(c.replies, struct {
					at  time.Time
					req int
				}{now.Add(reply(now.Sub(start))), cp.req})
			}
			break
		}
	}
	return res
}

func TestTelegramStormSim(t *testing.T) {
	defer func() { upPartAhead = true }()
	for _, um := range []int{0, 1} {
		upPartAhead = um == 1
		for _, kbs := range []float64{30, 40, 60, 90} {
			var tot, file float64
			fin := 0
			var storms int
			for seed := int64(1); seed <= 4; seed++ {
				rateF, replyF := fieldEnv(seed)
				// scale the field rate pattern (mean ~70 KB/s) to kbs
				rf := func(d time.Duration) float64 { return rateF(d) * kbs / 70 }
				rp := func(d time.Duration) time.Duration { return min(replyF(d), 4500*time.Millisecond) }
				r := runTGStorm(t, 7700<<10, 128<<10, 8, 30, rf, rp)
				tot += float64(r.sent)
				file += float64(r.file)
				storms += r.storms
				if r.finished {
					fin++
				}
				_ = r
			}
			t.Logf("partAhead=%d rate~%3.0fKB/s x%.2f finished=%d/4 storms=%d", um, kbs, tot/file, fin, storms)
			if um == 1 && (fin < 4 || kbs >= 90 && tot/file > 1.10 || kbs >= 60 && tot/file > 1.40) {
				t.Errorf("partAhead at ~%.0f KB/s: x%.2f finished %d/4", kbs, tot/file, fin)
			}
		}
	}
}
