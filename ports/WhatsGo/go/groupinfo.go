package engine

import (
	"encoding/json"
	"fmt"
	"time"

	"github.com/polymorfa/hypermeow/types"
)

type groupMemberJSON struct {
	JID        string `json:"jid"`
	Name       string `json:"name"`
	Saved      bool   `json:"saved"`
	Me         bool   `json:"me"`
	Admin      bool   `json:"admin"`
	SuperAdmin bool   `json:"superAdmin"`
}

type groupInfoJSON struct {
	JID          string            `json:"jid"`
	Name         string            `json:"name"`
	Topic        string            `json:"topic"`
	TopicSetBy   string            `json:"topicSetBy"`
	TopicSetAt   int64             `json:"topicSetAt"`
	Owner        string            `json:"owner"`
	Created      int64             `json:"created"`
	Locked       bool              `json:"locked"`
	Announce     bool              `json:"announce"`
	Ephemeral    bool              `json:"ephemeral"`
	Timer        int64             `json:"timer"`
	AdminAddOnly bool              `json:"adminAddOnly"`
	IsParent     bool              `json:"isParent"`
	Invite       string            `json:"invite"`
	Approval     bool              `json:"approval"`
	LinkedParent string            `json:"linkedParent"`
	DefaultSub   bool              `json:"defaultSub"`
	Members      []groupMemberJSON `json:"members"`
}

func (c *Client) GetGroupInfoJSON(groupJID string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	jid, err := parseJID(groupJID)
	if err != nil {
		return "", err
	}
	if jid.Server != types.GroupServer {
		return "", ErrInvalidJID
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	info, err := c.inner.GetGroupInfo(ctx, jid)
	if err != nil {
		return "", stableError(err)
	}
	if info == nil {
		return "", fmt.Errorf("group not found")
	}

	out := groupInfoJSON{
		JID:          info.JID.String(),
		Name:         info.Name,
		Topic:        info.Topic,
		Locked:       info.IsLocked,
		Announce:     info.IsAnnounce,
		Ephemeral:    info.IsEphemeral,
		Timer:        int64(info.DisappearingTimer),
		AdminAddOnly: string(info.MemberAddMode) == "admin_add",
		IsParent:     info.IsParent,
		Approval:     info.IsJoinApprovalRequired,
		DefaultSub:   info.IsDefaultSubGroup,
		Members:      make([]groupMemberJSON, 0, len(info.Participants)),
	}
	if !info.LinkedParentJID.IsEmpty() {
		out.LinkedParent = info.LinkedParentJID.String()
	}
	if !info.OwnerJID.IsEmpty() {
		out.Owner = c.normJID(info.OwnerJID).String()
	}
	if !info.TopicSetBy.IsEmpty() {
		out.TopicSetBy = c.normJID(info.TopicSetBy).String()
	}
	if !info.TopicSetAt.IsZero() {
		out.TopicSetAt = info.TopicSetAt.Unix()
	}
	if !info.GroupCreated.IsZero() {
		out.Created = info.GroupCreated.Unix()
	}

	// one local read for all members, not one per member
	all, err := c.inner.Store.Contacts.GetAllContacts(ctx)
	if err != nil {
		return "", stableError(err)
	}

	for _, p := range info.Participants {
		j := p.JID
		if !p.PhoneNumber.IsEmpty() {
			j = p.PhoneNumber
		}
		j = c.normJID(j)

		var infos []types.ContactInfo
		for _, alias := range []types.JID{j, p.LID.ToNonAD(), p.JID.ToNonAD()} {
			if ci, ok := all[alias]; ok {
				infos = append(infos, ci)
			}
		}
		name, saved := pickContactName(infos)

		out.Members = append(out.Members, groupMemberJSON{
			JID:        j.String(),
			Name:       name,
			Saved:      saved,
			Me:         c.isOwnJID(j) || c.isOwnLID(p.LID) || c.isOwnLID(p.JID),
			Admin:      p.IsAdmin || p.IsSuperAdmin,
			SuperAdmin: p.IsSuperAdmin,
		})
	}

	if link, err := c.inner.GetGroupInviteLink(ctx, jid, false); err == nil {
		out.Invite = link
	}

	b, err := json.Marshal(out)
	return string(b), err
}
