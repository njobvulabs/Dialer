package engine

import (
	"strings"
	"testing"

	"github.com/beeper/argo-go/codec"
	"github.com/elliotchance/orderedmap/v3"
	"github.com/polymorfa/hypermeow/argo"
	waBinary "github.com/polymorfa/hypermeow/binary"
	"github.com/polymorfa/hypermeow/types"
)

func mexReply(format string, content []byte) *waBinary.Node {
	return &waBinary.Node{Tag: "iq", Content: []waBinary.Node{{
		Tag: "result", Attrs: waBinary.Attrs{"format": format}, Content: content,
	}}}
}

// A hypermeow update that drops a query ID or reply shape would stop channels working.
func TestMexOperationsAreKnown(t *testing.T) {
	shapes, err := argo.GetStore()
	if err != nil {
		t.Fatal(err)
	}
	for _, operation := range []string{
		mexSubscribedChannels, mexChannelMetadata, mexCreateChannel, mexFollowChannel,
		mexUnfollowChannel, mexMuteChannel, mexUnmuteChannel, mexDeleteChannel, mexUpdateAbout,
	} {
		if _, ok := shapes[operation]; !ok {
			t.Errorf("%s has no reply shape", operation)
		}
		if _, err := mexQueryID(operation); err != nil {
			t.Error(err)
		}
	}
}

func TestMexDataReadsArgo(t *testing.T) {
	shapes, err := argo.GetStore()
	if err != nil {
		t.Fatal(err)
	}
	encoder := codec.NewArgoEncoder()
	object := func(key string, value any) *orderedmap.OrderedMap[string, any] {
		m := orderedmap.NewOrderedMap[string, any]()
		m.Set(key, value)
		return m
	}
	deleted := object("id", "123@newsletter")
	deleted.Set("newsletter_state", object("type", "DELETED"))
	err = encoder.ValueToArgoWithType(
		object("data", object("xwa2_newsletter_delete_v2", deleted)), shapes[mexDeleteChannel])
	if err != nil {
		t.Fatal(err)
	}
	encoded, err := encoder.GetResult()
	if err != nil {
		t.Fatal(err)
	}
	data, err := mexData(mexDeleteChannel, mexReply("argo", encoded.Bytes()))
	if err != nil {
		t.Fatal(err)
	}
	if err := checkChannelDeleted(data, types.NewJID("123", types.NewsletterServer)); err != nil {
		t.Errorf("%v in %s", err, data)
	}
	if err := checkChannelDeleted(data, types.NewJID("456", types.NewsletterServer)); err == nil {
		t.Error("accepted another channel's deletion")
	}
}

func TestMexDataReportsErrors(t *testing.T) {
	_, err := mexData(mexFollowChannel, mexReply("", []byte(`{"errors":[{"message":"nope"}]}`)))
	if err == nil || !strings.Contains(err.Error(), "nope") {
		t.Errorf("err = %v", err)
	}
	if _, err := mexData(mexSubscribedChannels, mexReply("argo", []byte{0xff, 0xff, 0xff})); err == nil {
		t.Error("accepted a malformed reply")
	}
}
