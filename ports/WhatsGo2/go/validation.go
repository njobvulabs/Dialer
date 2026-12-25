package engine

import (
	"fmt"
	"strings"

	"github.com/polymorfa/hypermeow/types"
)

// parseJID validates user supplied JIDs before they reach the network library.
func parseJID(value string) (types.JID, error) {
	if strings.Count(value, "@") != 1 || strings.ContainsAny(value, " \t\r\n/\\") {
		return types.EmptyJID, ErrInvalidJID
	}
	jid, err := types.ParseJID(value)
	if err != nil || jid.User == "" {
		return types.EmptyJID, ErrInvalidJID
	}
	switch jid.Server {
	case types.DefaultUserServer, types.HiddenUserServer, types.GroupServer,
		types.NewsletterServer, types.BroadcastServer, types.BotServer:
		return jid.ToNonAD(), nil
	default:
		return types.EmptyJID, fmt.Errorf("%w: unsupported server", ErrInvalidJID)
	}
}

func parseIDs(csv string) []types.MessageID {
	var ids []types.MessageID
	for _, part := range strings.Split(csv, ",") {
		id := strings.TrimSpace(part)
		if id != "" {
			ids = append(ids, types.MessageID(id))
		}
	}
	return ids
}
