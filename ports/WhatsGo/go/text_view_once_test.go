package engine

import (
	"strings"
	"testing"

	"github.com/adithyanlabs/whatsgo/engine/enginepb"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

func TestTextViewOnceShapesAreDelivered(t *testing.T) {
	plain := &waE2E.Message{Conversation: proto.String("secret")}
	extended := &waE2E.Message{ExtendedTextMessage: &waE2E.ExtendedTextMessage{Text: proto.String("secret")}}
	flagged := &waE2E.Message{ExtendedTextMessage: &waE2E.ExtendedTextMessage{
		Text: proto.String("secret"), ViewOnce: proto.Bool(true),
	}}
	wrap := func(m *waE2E.Message) *waE2E.FutureProofMessage { return &waE2E.FutureProofMessage{Message: m} }
	for name, raw := range map[string]*waE2E.Message{
		"v1 plain":        {ViewOnceMessage: wrap(plain)},
		"v2 extended":     {ViewOnceMessageV2: wrap(extended)},
		"v2 flagged":      {ViewOnceMessageV2: wrap(flagged)},
		"extension":       {ViewOnceMessageV2Extension: wrap(extended)},
		"flag only":       flagged,
		"disappearing":    {EphemeralMessage: wrap(&waE2E.Message{ViewOnceMessageV2: wrap(flagged)})},
		"from own device": {DeviceSentMessage: &waE2E.DeviceSentMessage{Message: &waE2E.Message{ViewOnceMessageV2: wrap(flagged)}}},
	} {
		t.Run(name, func(t *testing.T) {
			sink := &captureEventSink{}
			c := &Client{cb: &protoEventAdapter{sink: sink}}
			jid := types.NewJID("15550000002", types.DefaultUserServer)
			event := &events.Message{
				Info:       types.MessageInfo{ID: "text-once", MessageSource: types.MessageSource{Chat: jid, Sender: jid}},
				RawMessage: raw,
			}
			c.dispatchContent(event.UnwrapRaw())
			if sink.kind != int32(enginepb.EventKind_MEDIA_MESSAGE) {
				t.Fatalf("kind = %d", sink.kind)
			}
			var got enginepb.MediaMessageEvent
			if err := proto.Unmarshal(sink.data, &got); err != nil {
				t.Fatal(err)
			}
			if got.MediaType != "text_once" || got.Caption != "secret" {
				t.Fatalf("event = %+v", &got)
			}
		})
	}
}

func TestMessageShapeNamesFieldsWithoutValues(t *testing.T) {
	msg := &waE2E.Message{ViewOnceMessageV2: &waE2E.FutureProofMessage{Message: &waE2E.Message{
		Conversation: proto.String("secret"),
	}}}
	shape := messageShape(msg.ProtoReflect(), 4)
	if shape != "{viewOnceMessageV2{message{conversation}}}" || strings.Contains(shape, "secret") {
		t.Fatalf("shape = %s", shape)
	}
}
