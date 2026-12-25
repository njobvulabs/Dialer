package engine

import (
	"github.com/polymorfa/hypermeow/proto/waWeb"
	"github.com/polymorfa/hypermeow/types"
)

// historyReaction is a reaction a synced history keeps beside the message it is on.
type historyReaction struct {
	messageID, reactor, emoji string
	fromMe                    bool
	// at is in seconds, as for a live reaction
	at int64
}

// historyReactions reads the reactions on one message of a synced history.
func (c *Client) historyReactions(info types.MessageInfo, wm *waWeb.WebMessageInfo) []historyReaction {
	var out []historyReaction
	for _, r := range wm.GetReactions() {
		if r.GetText() == "" {
			continue
		}
		key := r.GetKey()
		fromMe := key.GetFromMe()
		var reactor types.JID
		switch {
		case fromMe:
			if c.inner.Store.ID != nil {
				reactor = *c.inner.Store.ID
			}
		case key.GetParticipant() != "":
			reactor, _ = types.ParseJID(key.GetParticipant())
		case !info.IsGroup:
			// between two people, a reaction that isn't yours is the other's
			reactor = info.Chat
		}
		if reactor.IsEmpty() && !fromMe {
			continue
		}
		out = append(out, historyReaction{
			messageID: info.ID, reactor: c.normJID(reactor).String(), emoji: r.GetText(),
			fromMe: fromMe, at: r.GetSenderTimestampMS() / 1000,
		})
	}
	return out
}
