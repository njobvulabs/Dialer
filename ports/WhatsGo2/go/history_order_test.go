package engine

import (
	"testing"

	"github.com/polymorfa/hypermeow/proto/waHistorySync"
	"github.com/polymorfa/hypermeow/proto/waWeb"
)

func historyMsg(id string, ts uint64) *waHistorySync.HistorySyncMsg {
	return &waHistorySync.HistorySyncMsg{Message: &waWeb.WebMessageInfo{
		Key:              nil,
		MessageTimestamp: &ts,
		PushName:         &id,
	}}
}

func ids(ms []*waHistorySync.HistorySyncMsg) string {
	out := ""
	for _, m := range ms {
		out += m.GetMessage().GetPushName()
	}
	return out
}

func TestHistoryNewestFirstBecomesChronological(t *testing.T) {
	in := []*waHistorySync.HistorySyncMsg{historyMsg("d", 12), historyMsg("c", 11), historyMsg("b", 11), historyMsg("a", 10)}
	if got := ids(oldestFirst(in)); got != "abcd" {
		t.Fatalf("got %s", got)
	}
	if ids(in) != "dcba" {
		t.Fatal("input was changed")
	}
}

func TestHistoryOldestFirstStaysAsIs(t *testing.T) {
	in := []*waHistorySync.HistorySyncMsg{historyMsg("a", 10), historyMsg("b", 11), historyMsg("c", 11), historyMsg("d", 12)}
	if got := ids(oldestFirst(in)); got != "abcd" {
		t.Fatalf("got %s", got)
	}
}
