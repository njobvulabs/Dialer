package engine

import (
	"context"
	"encoding/json"
	"fmt"

	"github.com/beeper/argo-go/codec"
	argobuf "github.com/beeper/argo-go/pkg/buf"
	"github.com/elliotchance/orderedmap/v3"
	wa "github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/argo"
	waBinary "github.com/polymorfa/hypermeow/binary"
	"github.com/polymorfa/hypermeow/types"
)

// WhatsApp answers the GraphQL ("mex") queries of an Android login in Argo, a binary format
// hypermeow refuses to read. These queries are therefore sent from here. Argo cannot be read
// without the shape of the reply, so each query is sent under the ID that hypermeow's bundled
// shapes belong to, which is not always the ID hypermeow itself would use.

// The operation names, as hypermeow's argo package knows them.
const (
	mexSubscribedChannels = "NewsletterSubscribed"
	mexChannelMetadata    = "NewsletterMetadata"
	mexCreateChannel      = "NewsletterCreate"
	mexFollowChannel      = "NewsletterJoin"
	mexUnfollowChannel    = "NewsletterLeave"
	mexMuteChannel        = "NewsletterMute"
	mexUnmuteChannel      = "NewsletterUnmute"
	mexDeleteChannel      = "NewsletterDelete"
	mexUpdateAbout        = "UpdateTextStatus"
)

// mexQuery runs one operation and returns the "data" object of its reply.
func (c *Client) mexQuery(ctx context.Context, operation string, variables any) (json.RawMessage, error) {
	queryID, err := mexQueryID(operation)
	if err != nil {
		return nil, err
	}
	payload, err := json.Marshal(map[string]any{"variables": variables})
	if err != nil {
		return nil, err
	}
	resp, err := c.inner.DangerousInternals().SendIQ(ctx, wa.DangerousInfoQuery{
		Namespace: "w:mex",
		Type:      wa.DangerousInfoQueryType("get"),
		To:        types.ServerJID,
		Content: []waBinary.Node{{
			Tag:     "query",
			Attrs:   waBinary.Attrs{"query_id": queryID},
			Content: payload,
		}},
	})
	if err != nil {
		return nil, err
	}
	return mexData(operation, resp)
}

func mexQueryID(operation string) (string, error) {
	names, err := argo.GetQueryIDToMessageName()
	if err != nil {
		return "", fmt.Errorf("load query IDs: %w", err)
	}
	for id, name := range names {
		if name == operation {
			return id, nil
		}
	}
	return "", fmt.Errorf("unknown query %s", operation)
}

// mexData reads a reply in either format. Errors WhatsApp reports come back with whatever
// data arrived beside them.
func mexData(operation string, resp *waBinary.Node) (json.RawMessage, error) {
	result, ok := resp.GetOptionalChildByTag("result")
	if !ok {
		return nil, &wa.ElementMissingError{Tag: "result", In: "mex response"}
	}
	content, ok := result.Content.([]byte)
	if !ok {
		return nil, fmt.Errorf("unexpected content type %T in mex response", result.Content)
	}
	if result.AttrGetter().OptionalString("format") == "argo" {
		var err error
		if content, err = argoToJSON(operation, content); err != nil {
			return nil, fmt.Errorf("decode %s reply: %w", operation, err)
		}
	}
	var reply types.GraphQLResponse
	if err := json.Unmarshal(content, &reply); err != nil {
		return nil, fmt.Errorf("read %s reply: %w", operation, err)
	}
	if len(reply.Errors) > 0 {
		return reply.Data, fmt.Errorf("graphql error: %w", reply.Errors)
	}
	return reply.Data, nil
}

func argoToJSON(operation string, content []byte) (out []byte, err error) {
	shapes, err := argo.GetStore()
	if err != nil {
		return nil, err
	}
	shape, ok := shapes[operation]
	if !ok {
		return nil, fmt.Errorf("no reply shape")
	}
	// a reply that doesn't match its shape must not take the app down
	defer func() {
		if r := recover(); r != nil {
			out, err = nil, fmt.Errorf("malformed reply: %v", r)
		}
	}()
	decoder, err := codec.NewArgoDecoder(argobuf.NewBufReadonly(content))
	if err != nil {
		return nil, err
	}
	decoded, err := decoder.ArgoToMap(shape)
	if err != nil {
		return nil, err
	}
	return json.Marshal(plainValue(decoded))
}

// plainValue turns the decoder's ordered maps into ones encoding/json can write.
func plainValue(value any) any {
	switch v := value.(type) {
	case *orderedmap.OrderedMap[string, any]:
		out := make(map[string]any, v.Len())
		for key, item := range v.AllFromFront() {
			out[key] = plainValue(item)
		}
		return out
	case []any:
		for i, item := range v {
			v[i] = plainValue(item)
		}
	}
	return value
}
