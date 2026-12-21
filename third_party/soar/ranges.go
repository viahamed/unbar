package soar

// span is the half-open interval [lo, hi).
type span struct{ lo, hi uint64 }

// rangeSet is a sorted set of disjoint, non-adjacent spans.
type rangeSet []span

func (s *rangeSet) add(lo, hi uint64) {
	if lo >= hi {
		return
	}
	rs := *s
	// First span that could touch [lo, hi).
	i := 0
	for i < len(rs) && rs[i].hi < lo {
		i++
	}
	j := i
	for j < len(rs) && rs[j].lo <= hi {
		lo = min(lo, rs[j].lo)
		hi = max(hi, rs[j].hi)
		j++
	}
	if i == j {
		rs = append(rs, span{})
		copy(rs[i+1:], rs[i:])
		rs[i] = span{lo, hi}
	} else {
		rs[i] = span{lo, hi}
		rs = append(rs[:i+1], rs[j:]...)
	}
	*s = rs
}

func (s *rangeSet) remove(lo, hi uint64) {
	if lo >= hi {
		return
	}
	var out rangeSet
	for _, r := range *s {
		if r.hi <= lo || r.lo >= hi {
			out = append(out, r)
			continue
		}
		if r.lo < lo {
			out = append(out, span{r.lo, lo})
		}
		if r.hi > hi {
			out = append(out, span{hi, r.hi})
		}
	}
	*s = out
}

func (s rangeSet) contains(v uint64) bool {
	// First span ending above v; v is in the set only if that span starts at or below it.
	i, j := 0, len(s)
	for i < j {
		h := int(uint(i+j) >> 1)
		if s[h].hi <= v {
			i = h + 1
		} else {
			j = h
		}
	}
	return i < len(s) && s[i].lo <= v
}

// coveredFrom returns the end of the span containing v, or v if none does.
func (s rangeSet) coveredFrom(v uint64) uint64 {
	for _, r := range s {
		if r.lo <= v && v < r.hi {
			return r.hi
		}
	}
	return v
}

// trimBelow drops everything below v.
func (s *rangeSet) trimBelow(v uint64) {
	// Fast path: nothing below v (the common case for the per-packet
	// replay-window trim), so no copy of the set.
	rs := *s
	if len(rs) == 0 || rs[0].lo >= v {
		return
	}
	// In place (add already edits the set in place; nothing aliases it):
	// drop the spans ending at or below v and clip the one straddling it.
	i, j := 0, len(rs)
	for i < j {
		h := int(uint(i+j) >> 1)
		if rs[h].hi <= v {
			i = h + 1
		} else {
			j = h
		}
	}
	if i == len(rs) {
		*s = nil
		return
	}
	if rs[i].lo < v {
		rs[i].lo = v
	}
	*s = rs[i:]
}
