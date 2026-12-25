package engine

import (
	"testing"

	"github.com/polymorfa/hypermeow/proto/waCommon"
	"github.com/polymorfa/hypermeow/proto/waWeb"
	"github.com/polymorfa/hypermeow/types"
	"google.golang.org/protobuf/proto"
)

func TestHistoryReactions(t *testing.T) {
	c := newIdentityTestClient(t)
	own := types.NewADJID("15550000001", 0, 7)
	c.inner.Store.ID = &own
	other := types.NewJID("15550000002", types.DefaultUserServer)
	reaction := func(emoji string, fromMe bool, participant string) *waWeb.Reaction {
		return &waWeb.Reaction{
			Key:  &waCommon.MessageKey{FromMe: proto.Bool(fromMe), Participant: proto.String(participant)},
			Text: proto.String(emoji), SenderTimestampMS: proto.Int64(5_000),
		}
	}
	wm := &waWeb.WebMessageInfo{Reactions: []*waWeb.Reaction{
		reaction("a", true, ""), reaction("b", false, ""), reaction("", false, ""),
	}}
	got := c.historyReactions(types.MessageInfo{
		ID: "M1", MessageSource: types.MessageSource{Chat: other},
	}, wm)
	if len(got) != 2 || !got[0].fromMe || got[1].reactor != other.String() || got[1].at != 5 || got[1].messageID != "M1" {
		t.Fatalf("direct chat = %+v", got)
	}
	// in a group, someone unnamed can't be told apart from anyone else
	got = c.historyReactions(types.MessageInfo{
		ID: "M1", MessageSource: types.MessageSource{Chat: types.NewJID("1", types.GroupServer), IsGroup: true},
	}, wm)
	if len(got) != 1 || !got[0].fromMe {
		t.Fatalf("group = %+v", got)
	}
}
