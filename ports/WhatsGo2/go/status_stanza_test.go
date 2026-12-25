package engine

import (
	"context"
	"testing"

	waBinary "github.com/polymorfa/hypermeow/binary"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

// An unavailable stanza reaches the event handlers without needing Signal
// sessions, which shows whether a <status> stanza is handled or dropped.
func TestStatusStanzasAreHandled(t *testing.T) {
	sender := types.NewJID("15550000002", types.DefaultUserServer)
	group := types.NewJID("120363000000000001", types.GroupServer)
	for _, tc := range []struct {
		name    string
		from    types.JID
		isGroup bool
	}{
		{"contact", types.StatusBroadcastJID, false},
		{"group", group, true},
	} {
		t.Run(tc.name, func(t *testing.T) {
			c := newIdentityTestClient(t)
			own := types.NewADJID("15550000001", 0, 7)
			c.inner.Store.ID = &own
			var got []*events.UndecryptableMessage
			// Reporting failure stops hypermeow before it asks the phone for a
			// resend, which needs a real linked session.
			c.inner.AddEventHandlerWithSuccessStatus(func(evt any) bool {
				if e, ok := evt.(*events.UndecryptableMessage); ok {
					got = append(got, e)
					return false
				}
				return true
			})
			c.inner.DangerousInternals().HandleStatusMessage(context.Background(), &waBinary.Node{
				Tag: "status",
				Attrs: waBinary.Attrs{
					"from": tc.from, "participant": sender, "id": "STATUS1", "t": "1700000000",
				},
				Content: []waBinary.Node{{Tag: "unavailable", Attrs: waBinary.Attrs{"type": ""}}},
			})
			if len(got) != 1 {
				t.Fatalf("events = %d, want 1", len(got))
			}
			info := got[0].Info
			if info.Chat != tc.from || info.Sender != sender || info.IsGroupStatus != tc.isGroup {
				t.Fatalf("info = %+v", info)
			}
		})
	}
}

func TestGroupStatusIsNotShownAsGroupMessage(t *testing.T) {
	sink := &captureEventSink{}
	c := &Client{cb: &protoEventAdapter{sink: sink}}
	c.dispatchMessage(&events.Message{
		Info: types.MessageInfo{
			MessageSource: types.MessageSource{
				Chat: types.NewJID("120363000000000001", types.GroupServer), IsGroup: true,
			},
			ID: "STATUS2", IsGroupStatus: true,
		},
		Message: &waE2E.Message{Conversation: proto.String("a group status")},
	})
	if sink.data != nil {
		t.Fatalf("group status was passed on as event %d", sink.kind)
	}
}

// Some group statuses arrive as ordinary messages inside their own wrapper.
func TestWrappedGroupStatusIsMarked(t *testing.T) {
	event := &events.Message{
		Info: types.MessageInfo{MessageSource: types.MessageSource{
			Chat: types.NewJID("120363000000000001", types.GroupServer), IsGroup: true,
		}},
		RawMessage: &waE2E.Message{GroupStatusMessageV2: &waE2E.FutureProofMessage{
			Message: &waE2E.Message{Conversation: proto.String("a group status")},
		}},
	}
	if !event.UnwrapRaw().Info.IsGroupStatus {
		t.Fatal("wrapped group status was not marked")
	}
}
