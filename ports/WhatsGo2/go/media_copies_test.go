package engine

import (
	"testing"

	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types/events"
)

func TestIsMediaCopy(t *testing.T) {
	video := func(paired waE2E.ContextInfo_PairedMediaType) *waE2E.Message {
		return &waE2E.Message{VideoMessage: &waE2E.VideoMessage{
			ContextInfo: &waE2E.ContextInfo{PairedMediaType: paired.Enum()},
		}}
	}
	associated := &waE2E.Message{
		VideoMessage: &waE2E.VideoMessage{},
		MessageContextInfo: &waE2E.MessageContextInfo{MessageAssociation: &waE2E.MessageAssociation{
			AssociationType: waE2E.MessageAssociation_HD_VIDEO_DUAL_UPLOAD.Enum(),
		}},
	}
	album := &waE2E.Message{
		ImageMessage: &waE2E.ImageMessage{},
		MessageContextInfo: &waE2E.MessageContextInfo{MessageAssociation: &waE2E.MessageAssociation{
			AssociationType: waE2E.MessageAssociation_MEDIA_ALBUM.Enum(),
		}},
	}
	for name, test := range map[string]struct {
		message *waE2E.Message
		want    bool
	}{
		"plain video":    {&waE2E.Message{VideoMessage: &waE2E.VideoMessage{}}, false},
		"standard of HD": {video(waE2E.ContextInfo_SD_VIDEO_PARENT), false},
		"HD child":       {video(waE2E.ContextInfo_HD_VIDEO_CHILD), true},
		"associated HD":  {associated, true},
		"album item":     {album, false},
		"text":           {&waE2E.Message{}, false},
	} {
		if got := isMediaCopy(&events.Message{Message: test.message}); got != test.want {
			t.Errorf("%s: isMediaCopy = %t, want %t", name, got, test.want)
		}
	}
}
