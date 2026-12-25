package engine

import (
	"testing"

	"github.com/adithyanlabs/whatsgo/engine/enginepb"
	"github.com/polymorfa/hypermeow/proto/waCommon"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

func TestReactionIsPassedOn(t *testing.T) {
	sink := &captureEventSink{}
	c := &Client{cb: &protoEventAdapter{sink: sink}}
	chat := types.NewJID("12345", types.DefaultUserServer)
	c.dispatchMeta(&events.Message{
		Info: types.MessageInfo{MessageSource: types.MessageSource{Chat: chat, Sender: chat}},
		Message: &waE2E.Message{ReactionMessage: &waE2E.ReactionMessage{
			Key: &waCommon.MessageKey{ID: proto.String("target")}, Text: proto.String("👍"),
			SenderTimestampMS: proto.Int64(5000),
		}},
	})
	var got enginepb.MessageReactionEvent
	if sink.kind != int32(enginepb.EventKind_MESSAGE_REACTION) || proto.Unmarshal(sink.data, &got) != nil {
		t.Fatalf("reaction was not passed on: %d", sink.kind)
	}
	if got.MessageId != "target" || got.Emoji != "👍" || got.Timestamp != 5 || got.ReactorJid != chat.String() {
		t.Fatalf("unexpected reaction: %v", &got)
	}
}

func TestMentionedJIDsSkipsBadEntries(t *testing.T) {
	got := mentionedJIDs("111@s.whatsapp.net, ,222@s.whatsapp.net")
	if len(got) != 2 || got[0] != "111@s.whatsapp.net" || got[1] != "222@s.whatsapp.net" {
		t.Fatalf("mentions = %v", got)
	}
}
