package engine

import (
	"slices"
	"strings"

	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/reflect/protoreflect"
)

// logMessageShape records which fields a message without displayable content
// has, to find formats that are not handled yet. Only field names are logged,
// never their values, and only in debug builds.
func (c *Client) logMessageShape(e *events.Message) {
	if c.log == nil || e.RawMessage == nil {
		return
	}
	c.log.Debugf("Message %s has no displayable content: viewOnce=%t shape=%s",
		e.Info.ID, e.IsViewOnce, messageShape(e.RawMessage.ProtoReflect(), 4))
}

func messageShape(msg protoreflect.Message, depth int) string {
	var fields []string
	msg.Range(func(fd protoreflect.FieldDescriptor, v protoreflect.Value) bool {
		name := string(fd.Name())
		if depth > 1 && fd.Kind() == protoreflect.MessageKind && !fd.IsList() && !fd.IsMap() {
			name += messageShape(v.Message(), depth-1)
		}
		fields = append(fields, name)
		return true
	})
	slices.Sort(fields)
	return "{" + strings.Join(fields, ",") + "}"
}
