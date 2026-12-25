package engine

import (
	"context"

	"github.com/polymorfa/hypermeow/types"
)

func (c *Client) normJID(j types.JID) types.JID {
	j = j.ToNonAD()
	if j.Server != types.HiddenUserServer || c.inner.Store == nil || c.inner.Store.LIDs == nil {
		return j
	}
	if v, ok := c.lidCache.Load(j.User); ok {
		return v.(types.JID)
	}
	if pn, err := c.inner.Store.LIDs.GetPNForLID(c.ctx, j); err == nil && !pn.IsEmpty() {
		c.lidCache.Store(j.User, pn)
		return pn
	}
	return j
}

func (c *Client) normJIDStr(s string) string {
	if s == "" {
		return s
	}
	jid, err := types.ParseJID(s)
	if err != nil {
		return s
	}
	return c.normJID(jid).String()
}

func (c *Client) isOwnJID(j types.JID) bool {
	if c.inner == nil || c.inner.Store == nil || c.inner.Store.ID == nil {
		return false
	}
	own := c.inner.Store.ID.ToNonAD()
	other := j.ToNonAD()
	return own == other || c.normJID(own) == c.normJID(other)
}

// isOwnLID reports whether j is your own hidden (LID) address.
func (c *Client) isOwnLID(j types.JID) bool {
	if j.Server != types.HiddenUserServer || c.inner == nil || c.inner.Store == nil {
		return false
	}
	return j.User == c.inner.Store.GetLID().User
}

func (c *Client) toLID(ctx context.Context, jid types.JID) types.JID {
	if jid.Server != types.DefaultUserServer || c.inner.Store == nil || c.inner.Store.LIDs == nil {
		return jid
	}
	if lid, err := c.inner.Store.LIDs.GetLIDForPN(ctx, jid); err == nil && !lid.IsEmpty() {
		return lid
	}
	return jid
}
