package engine

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"time"

	wa "github.com/polymorfa/hypermeow"
)

type groupInviteJSON struct {
	JID         string `json:"jid"`
	Name        string `json:"name"`
	Description string `json:"description"`
	Members     int    `json:"members"`
	Created     int64  `json:"created"`
	Approval    bool   `json:"approval"`
	Joined      bool   `json:"joined"`
	PictureURL  string `json:"pictureUrl"`
}

var ErrInviteInvalid = errors.New("E_INVITE_INVALID: that invite link no longer works")

func inviteError(err error) error {
	// WhatsApp refuses a bad or dead link in several ways; only being told to slow down, or not
	// getting an answer, says nothing about the link
	var refused *wa.IQError
	if errors.Is(err, wa.ErrInviteLinkRevoked) || errors.Is(err, wa.ErrInviteLinkInvalid) ||
		(errors.As(err, &refused) && refused.Code >= 400 && refused.Code < 500 && refused.Code != 429) {
		return fmt.Errorf("%w: %v", ErrInviteInvalid, err)
	}
	return stableError(err)
}

func (c *Client) inviteContext() (context.Context, context.CancelFunc) {
	return c.operationContext(30 * time.Second)
}

// GetGroupInviteJSON describes the group behind an invite code, without joining it.
func (c *Client) GetGroupInviteJSON(code string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	ctx, cancel := c.inviteContext()
	defer cancel()
	info, err := c.inner.GetGroupInfoFromLink(ctx, code)
	if err != nil {
		return "", inviteError(err)
	}
	out := groupInviteJSON{
		JID:         info.JID.String(),
		Name:        info.Name,
		Description: info.Topic,
		Members:     max(info.ParticipantCount, len(info.Participants)),
		Approval:    info.IsJoinApprovalRequired,
	}
	if !info.GroupCreated.IsZero() {
		out.Created = info.GroupCreated.Unix()
	}
	// only a member may ask for the group itself
	_, err = c.inner.GetGroupInfo(ctx, info.JID)
	out.Joined = err == nil
	// a picture is a nicety: many groups keep it from people outside
	if picture, err := c.inner.GetProfilePictureInfo(ctx, info.JID,
		&wa.GetProfilePictureParams{Preview: true, InviteCode: code}); err == nil && picture != nil {
		out.PictureURL = picture.URL
	}
	b, err := json.Marshal(out)
	return string(b), err
}

// JoinGroupInvite joins the group behind an invite code, or asks to when an admin must approve,
// and returns the group's address.
func (c *Client) JoinGroupInvite(code string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	ctx, cancel := c.inviteContext()
	defer cancel()
	jid, err := c.inner.JoinGroupWithLink(ctx, code)
	if err != nil {
		return "", inviteError(err)
	}
	return jid.String(), nil
}
