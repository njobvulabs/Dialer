package engine

import (
	"testing"

	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

func TestQuotedPreviewUsesTextAndCaptions(t *testing.T) {
	for _, test := range []struct {
		message *waE2E.Message
		want    string
	}{
		{&waE2E.Message{Conversation: proto.String("plain")}, "plain"},
		{&waE2E.Message{ExtendedTextMessage: &waE2E.ExtendedTextMessage{Text: proto.String("long")}}, "long"},
		{&waE2E.Message{ImageMessage: &waE2E.ImageMessage{Caption: proto.String("image caption")}}, "image caption"},
		{&waE2E.Message{VideoMessage: &waE2E.VideoMessage{Caption: proto.String("video caption")}}, "video caption"},
		{&waE2E.Message{DocumentMessage: &waE2E.DocumentMessage{Caption: proto.String("document caption")}}, "document caption"},
	} {
		if got := quotedPreview(test.message); got != test.want {
			t.Errorf("preview = %q, want %q", got, test.want)
		}
	}
}

func TestJIDInLogIsRedacted(t *testing.T) {
	got := jidInLog.ReplaceAllString("send to 12345@s.whatsapp.net failed", "[jid]")
	if got != "send to [jid] failed" {
		t.Fatalf("log = %q", got)
	}
}

type viewOnceSink struct {
	loginCallback
	mediaType string
	key       []byte
}

func (s *viewOnceSink) OnMediaMessage(_, _, _, mediaType, _ string, _ int64, _ bool, _, _ string,
	key, _, _ []byte, _ int64, _ string, _ []byte, _, _, _, _ string, _ int64,
) {
	s.mediaType = mediaType
	s.key = key
}

func TestDispatchViewOnceVoiceUsesProtectedMediaPath(t *testing.T) {
	for _, test := range []struct {
		name                  string
		fromMe, flag, wrapped bool
		wantKey               bool
	}{
		{name: "incoming flagged audio", flag: true, wantKey: true},
		{name: "incoming wrapped audio", wrapped: true, wantKey: true},
		// the app decides whether to keep what this account sent from another device
		{name: "sent voice echo", fromMe: true, flag: true, wrapped: true, wantKey: true},
	} {
		t.Run(test.name, func(t *testing.T) {
			sink := &viewOnceSink{}
			client := &Client{cb: sink}
			client.dispatchContent(&events.Message{
				Info: types.MessageInfo{MessageSource: types.MessageSource{IsFromMe: test.fromMe}},
				Message: &waE2E.Message{AudioMessage: &waE2E.AudioMessage{
					PTT: proto.Bool(true), ViewOnce: proto.Bool(test.flag), MediaKey: []byte{1},
				}},
				IsViewOnce: test.wrapped,
			})
			if sink.mediaType != "voice_once" || (len(sink.key) != 0) != test.wantKey {
				t.Fatal("view-once voice was misclassified or its download key had the wrong visibility")
			}
		})
	}
}

func TestUnavailableViewOnceEventKeepsChatBubble(t *testing.T) {
	info := types.MessageInfo{
		ID: "unavailable-id",
		MessageSource: types.MessageSource{
			Chat:   types.NewJID("12345", types.DefaultUserServer),
			Sender: types.NewJID("12345", types.DefaultUserServer),
		},
	}
	for _, tc := range []struct{ mediaType, want string }{
		{"image", "image_once_unavailable"},
		{"video", "video_once_unavailable"},
		{"ptt", "voice_once_unavailable"},
		{"", "media_once_unavailable"},
	} {
		t.Run(tc.want, func(t *testing.T) {
			sink := &viewOnceSink{}
			client := &Client{cb: sink}
			info.MediaType = tc.mediaType
			client.processEvent(&events.UndecryptableMessage{
				Info: info, IsUnavailable: true, UnavailableType: events.UnavailableTypeViewOnce,
			})
			if sink.mediaType != tc.want || len(sink.key) != 0 {
				t.Fatalf("placeholder type = %q, want %q without a key", sink.mediaType, tc.want)
			}
		})
	}

	sink := &viewOnceSink{}
	client := &Client{cb: sink}
	client.processEvent(&events.UndecryptableMessage{Info: info, IsUnavailable: true})
	if sink.mediaType != "" {
		t.Fatal("unrelated unavailable message was shown as view once")
	}
}

func TestViewOnceImageWithoutPayloadAndLaterDelivery(t *testing.T) {
	jid := types.NewJID("12345", types.DefaultUserServer)
	info := types.MessageInfo{ID: "photo-id", MediaType: "image", MessageSource: types.MessageSource{Chat: jid, Sender: jid}}
	sink := &viewOnceSink{}
	client := &Client{cb: sink}
	client.dispatchContent(&events.Message{
		Info:    info,
		Message: &waE2E.Message{ViewOnceMessageV2: &waE2E.FutureProofMessage{}},
	})
	if sink.mediaType != "image_once_unavailable" {
		t.Fatalf("placeholder type = %q", sink.mediaType)
	}
	client.dispatchContent(&events.Message{
		Info: info, IsViewOnce: true,
		Message: &waE2E.Message{ImageMessage: &waE2E.ImageMessage{MediaKey: []byte{1}}},
	})
	if sink.mediaType != "image_once" || len(sink.key) == 0 {
		t.Fatal("received image did not retain its protected download reference")
	}
}
