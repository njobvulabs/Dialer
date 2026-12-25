package engine

import (
	"encoding/json"
	"time"

	"github.com/polymorfa/hypermeow/types"
)

// pickContactName chooses what to call someone from the contact records found under their
// phone number and hidden (LID) addresses. A name saved in your contacts always wins over
// the name they chose for themselves, whichever address it was filed under.
func pickContactName(infos []types.ContactInfo) (name string, saved bool) {
	for _, i := range infos {
		if i.FullName != "" {
			return i.FullName, true
		}
		if i.FirstName != "" {
			return i.FirstName, true
		}
	}
	for _, i := range infos {
		if i.BusinessName != "" {
			return i.BusinessName, false
		}
	}
	for _, i := range infos {
		if i.PushName != "" {
			return i.PushName, false
		}
	}
	return "", false
}

// aliasJIDs returns every address known for the given JIDs: the JIDs themselves plus the
// phone-number or LID counterpart of each.
func (c *Client) aliasJIDs(jids ...types.JID) []types.JID {
	var out []types.JID
	seen := map[types.JID]bool{}
	add := func(j types.JID) {
		j = j.ToNonAD()
		if !j.IsEmpty() && !seen[j] {
			seen[j] = true
			out = append(out, j)
		}
	}
	ctx, cancel := c.operationContext(10 * time.Second)
	defer cancel()
	for _, j := range jids {
		add(j)
		if j.IsEmpty() || c.inner.Store == nil || c.inner.Store.LIDs == nil {
			continue
		}
		if alt, err := c.inner.Store.GetAltJID(ctx, j.ToNonAD()); err == nil {
			add(alt)
		}
	}
	return out
}

// bestContactName is pickContactName over the contact store for all aliases of the JIDs.
func (c *Client) bestContactName(jids ...types.JID) (string, bool) {
	if c.inner == nil || c.inner.Store == nil || c.inner.Store.Contacts == nil {
		return "", false
	}
	ctx, cancel := c.operationContext(10 * time.Second)
	defer cancel()
	var infos []types.ContactInfo
	for _, j := range c.aliasJIDs(jids...) {
		if info, err := c.inner.Store.Contacts.GetContact(ctx, j); err == nil && info.Found {
			infos = append(infos, info)
		}
	}
	return pickContactName(infos)
}

type senderJSON struct {
	// Name is the saved name, or else the one they chose for themselves.
	Name  string `json:"name"`
	Saved bool   `json:"saved"`
	// Phone is their phone-number address, empty while only a hidden id is known.
	Phone string `json:"phone"`
}

// GetSenderJSON says how to introduce the author of a group message: whether they are in
// your contacts, and the phone number behind a hidden (LID) address where it is known.
func (c *Client) GetSenderJSON(jid string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	j, err := parseJID(jid)
	if err != nil {
		return "", err
	}
	name, saved := c.bestContactName(j)
	b, err := json.Marshal(senderJSON{Name: name, Saved: saved, Phone: phoneJID(c.aliasJIDs(j))})
	return string(b), err
}

// phoneJID is the first phone-number address among jids, or "".
func phoneJID(jids []types.JID) string {
	for _, j := range jids {
		if j.Server == types.DefaultUserServer {
			return j.String()
		}
	}
	return ""
}
