package engine

import (
	"encoding/json"
	"time"
)

type groupRow struct {
	Jid  string `json:"jid"`
	Name string `json:"name"`
}

func (c *Client) GetJoinedGroupsJSON() (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	groups, err := c.inner.GetJoinedGroups(ctx)
	if err != nil {
		return "", stableError(err)
	}
	out := make([]groupRow, 0, len(groups))
	for _, g := range groups {
		if g == nil {
			continue
		}
		out = append(out, groupRow{Jid: g.JID.String(), Name: g.Name})
	}
	b, err := json.Marshal(out)
	if err != nil {
		return "", err
	}
	return string(b), nil
}
