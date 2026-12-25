package engine

import (
	"encoding/json"
	"time"

	"github.com/polymorfa/hypermeow/types/events"
)

// seconds: 0 = off, 86400 = 24h, 604800 = 7d, 7776000 = 90d
func (c *Client) SetDisappearing(jid string, seconds int64) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	j, err := parseJID(jid)
	if err != nil {
		return err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	return stableError(c.inner.SetDisappearingTimer(
		ctx, j.ToNonAD(),
		time.Duration(seconds)*time.Second, time.Time{},
	))
}

func (c *Client) BlockUser(jid string) error {
	return c.updateBlock(jid, events.BlocklistChangeActionBlock)
}
func (c *Client) UnblockUser(jid string) error {
	return c.updateBlock(jid, events.BlocklistChangeActionUnblock)
}

func (c *Client) updateBlock(jid string, a events.BlocklistChangeAction) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	j, err := parseJID(jid)
	if err != nil {
		return err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	_, err = c.inner.UpdateBlocklist(ctx, j.ToNonAD(), a, "")
	return stableError(err)
}

func (c *Client) GetBlockedJSON() (string, error) {
	if err := c.requireLogin(); err != nil {
		return "[]", err
	}

	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	bl, err := c.inner.GetBlocklist(ctx, "")
	if err != nil {
		return "[]", stableError(err)
	}

	out := make([]string, 0, len(bl.Items))
	for _, item := range bl.Items {
		jid := item.PN
		if jid.IsEmpty() {
			jid = item.LID
		}
		if !jid.IsEmpty() {
			out = append(out, jid.String())
		}
	}

	b, err := json.Marshal(out)
	return string(b), err
}
