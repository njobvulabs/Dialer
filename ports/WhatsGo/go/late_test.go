package engine

import (
	"testing"
	"time"

	"github.com/polymorfa/hypermeow/types"
)

func TestResentMessageKeepsFirstDeliveryTime(t *testing.T) {
	c := &Client{historyDir: t.TempDir()}
	info := types.MessageInfo{ID: "A", Timestamp: time.Unix(1000, 0)}
	info.Chat = types.NewJID("1", types.GroupServer)
	info.Sender = types.NewJID("2", types.DefaultUserServer)
	if err := c.keepFirstSeen(info); err != nil {
		t.Fatal(err)
	}
	// a failed retry must not move the time forward
	again := info
	again.Timestamp = time.Unix(2000, 0)
	if err := c.keepFirstSeen(again); err != nil {
		t.Fatal(err)
	}
	if !c.restoreFirstSeen(&again) || again.Timestamp.Unix() != 1000 {
		t.Fatalf("got %d", again.Timestamp.Unix())
	}
	other := info
	other.ID, other.Timestamp = "B", time.Unix(3000, 0)
	if c.restoreFirstSeen(&other) || other.Timestamp.Unix() != 3000 {
		t.Fatal("another message was changed")
	}
}
