package engine

import (
	"encoding/json"
	"time"

	"github.com/polymorfa/hypermeow/types"
)

type mentionJSON struct {
	// JID is the person's phone address, or their hidden one when the number isn't known.
	JID  string `json:"jid"`
	Name string `json:"name"`
	Me   bool   `json:"me"`
}

// ResolveMentionJSON finds who "@user" in a message stands for. Mentions carry either a phone
// number or a hidden (LID) id, and the text doesn't say which.
func (c *Client) ResolveMentionJSON(user string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	ctx, cancel := c.operationContext(10 * time.Second)
	defer cancel()
	lid := types.NewJID(user, types.HiddenUserServer)
	phone := types.NewJID(user, types.DefaultUserServer)
	jid := lid
	if known, err := c.inner.Store.LIDs.GetPNForLID(ctx, lid); err == nil && !known.IsEmpty() {
		jid = known.ToNonAD()
	} else if other, err := c.inner.Store.LIDs.GetLIDForPN(ctx, phone); err == nil && !other.IsEmpty() {
		jid = phone
	} else if info, err := c.inner.Store.Contacts.GetContact(ctx, phone); err == nil && info.Found {
		jid = phone
	}
	name, _ := c.bestContactName(jid)
	b, err := json.Marshal(mentionJSON{JID: jid.String(), Name: name, Me: c.isOwnJID(jid) || c.isOwnLID(lid)})
	return string(b), err
}
