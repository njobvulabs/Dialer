package engine

import (
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types/events"
)

// isMediaCopy reports whether e only carries another version of a photo or video that
// arrives as its own message: the HD or other-codec upload sent after the standard one, or
// the clip of a motion photo. WhatsApp shows them inside the first message, so showing them
// separately would look like the same thing being received twice.
func isMediaCopy(e *events.Message) bool {
	switch e.Message.GetMessageContextInfo().GetMessageAssociation().GetAssociationType() {
	case waE2E.MessageAssociation_HD_VIDEO_DUAL_UPLOAD,
		waE2E.MessageAssociation_HD_IMAGE_DUAL_UPLOAD,
		waE2E.MessageAssociation_HEVC_VIDEO_DUAL_UPLOAD,
		waE2E.MessageAssociation_STREAMED_HD_VIDEO_DUAL_UPLOAD,
		waE2E.MessageAssociation_MOTION_PHOTO:
		return true
	}
	info := e.Message.GetVideoMessage().GetContextInfo()
	if info == nil {
		info = e.Message.GetImageMessage().GetContextInfo()
	}
	switch info.GetPairedMediaType() {
	case waE2E.ContextInfo_HD_VIDEO_CHILD,
		waE2E.ContextInfo_HD_IMAGE_CHILD,
		waE2E.ContextInfo_MOTION_PHOTO_CHILD,
		waE2E.ContextInfo_HEVC_VIDEO_CHILD,
		waE2E.ContextInfo_AV1_VIDEO_CHILD,
		waE2E.ContextInfo_STREAMED_VIDEO_CHILD:
		return true
	}
	return false
}

// logMediaPairing records how a photo or video relates to other messages, to trace media
// that shows up twice. Field names and kinds only, and only in debug builds.
func (c *Client) logMediaPairing(e *events.Message) {
	img, vid := e.Message.GetImageMessage(), e.Message.GetVideoMessage()
	if c.log == nil || (img == nil && vid == nil) {
		return
	}
	info := vid.GetContextInfo()
	if info == nil {
		info = img.GetContextInfo()
	}
	shape := ""
	if e.RawMessage != nil {
		shape = messageShape(e.RawMessage.ProtoReflect(), 4)
	}
	c.log.Debugf("Media %s: child=%t association=%s paired=%s shape=%s", e.Info.ID, e.IsAssociatedChild,
		e.Message.GetMessageContextInfo().GetMessageAssociation().GetAssociationType(),
		info.GetPairedMediaType(), shape)
}
