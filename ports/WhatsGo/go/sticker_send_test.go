package engine

import (
	"testing"

	"github.com/adithyanlabs/whatsgo/engine/enginepb"
	"github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

func TestDispatchWrappedSoundSticker(t *testing.T) {
	sink := &captureEventSink{}
	c := &Client{cb: &protoEventAdapter{sink: sink}}
	sticker := &waE2E.StickerMessage{DirectPath: proto.String("/sticker")}
	sticker.Audio = &waE2E.StickerMessage_AudioMessage{AudioMessage: &waE2E.AudioMessage{
		DirectPath: proto.String("/sound"), MediaKey: []byte{1},
	}}
	c.dispatchContent(&events.Message{Info: types.MessageInfo{ID: "id"}, Message: &waE2E.Message{
		AudioStickerMessage: &waE2E.FutureProofMessage{Message: &waE2E.Message{StickerMessage: sticker}},
	}})
	if sink.kind != int32(enginepb.EventKind_STICKER_MESSAGE) || len(c.TakeStickerSound("id")) == 0 {
		t.Fatal("wrapped sticker or its sound was not dispatched")
	}
}

func TestSoundStickerCarriesItsAudio(t *testing.T) {
	sticker := stickerContent(whatsmeow.UploadResponse{DirectPath: "/sticker"}, true, 512, 512, "")
	addStickerSound(sticker, whatsmeow.UploadResponse{DirectPath: "/sound", FileLength: 4200}, 5)
	encoded, err := proto.Marshal(&waE2E.Message{StickerMessage: sticker})
	if err != nil {
		t.Fatal(err)
	}
	var decoded waE2E.Message
	if err := proto.Unmarshal(encoded, &decoded); err != nil {
		t.Fatal(err)
	}
	got := decoded.GetStickerMessage()
	audio := got.GetAudioMessage()
	if audio.GetDirectPath() != "/sound" || audio.GetSeconds() != 5 || audio.GetPTT() ||
		audio.GetMimetype() != "audio/ogg; codecs=opus" || audio.ContextInfo == nil {
		t.Fatalf("audio %v", audio)
	}
	if got.GetDirectPath() != "/sticker" || got.GetEmojis() != soundEmoji || got.Premium == nil || !got.GetIsAnimated() {
		t.Fatalf("sticker %v", got)
	}
}

func TestSilentStickerKeepsItsEmojis(t *testing.T) {
	sticker := stickerContent(whatsmeow.UploadResponse{}, false, 512, 512, "🐈")
	if sticker.GetEmojis() != "🐈" || sticker.GetAudioMessage() != nil || sticker.Premium != nil {
		t.Fatalf("sticker %v", sticker)
	}
}

func TestStickerSoundIsTakenOnce(t *testing.T) {
	c := &Client{}
	c.keepStickerSound("none", nil)
	c.keepStickerSound("empty", &waE2E.AudioMessage{DirectPath: proto.String("/sound")})
	c.keepStickerSound("id", &waE2E.AudioMessage{
		DirectPath: proto.String("/sound"), MediaKey: []byte{1}, FileLength: proto.Uint64(9),
	})
	if c.TakeStickerSound("none") != nil || c.TakeStickerSound("empty") != nil {
		t.Fatal("kept a sound that cannot be downloaded")
	}
	var ref enginepb.MediaRef
	if err := proto.Unmarshal(c.TakeStickerSound("id"), &ref); err != nil {
		t.Fatal(err)
	}
	if ref.MediaType != "audio" || ref.DirectPath != "/sound" || ref.FileLength != 9 {
		t.Fatalf("reference %v", &ref)
	}
	if c.TakeStickerSound("id") != nil {
		t.Fatal("the sound was returned twice")
	}
}
