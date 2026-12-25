package engine

import (
	"slices"

	"github.com/polymorfa/hypermeow/proto/waHistorySync"
)

func oldestFirst(messages []*waHistorySync.HistorySyncMsg) []*waHistorySync.HistorySyncMsg {
	stamp := func(m *waHistorySync.HistorySyncMsg) uint64 { return m.GetMessage().GetMessageTimestamp() }
	ordered := slices.Clone(messages)
	if n := len(ordered); n > 1 && stamp(ordered[0]) >= stamp(ordered[n-1]) {
		slices.Reverse(ordered)
	}
	slices.SortStableFunc(ordered, func(a, b *waHistorySync.HistorySyncMsg) int {
		switch x, y := stamp(a), stamp(b); {
		case x < y:
			return -1
		case x > y:
			return 1
		}
		return 0
	})
	return ordered
}
