package engine

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"slices"
	"strings"
	"time"
	"unicode/utf8"

	whatsmeow "github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/types"
)

// WhatsApp's own limits.
const (
	maxGroupNameLength        = 100
	maxGroupDescriptionLength = 2048
)

var (
	ErrNotAllowed       = errors.New("E_NOT_ALLOWED: you don't have permission to do that")
	ErrGroupGone        = errors.New("E_NOT_FOUND: that group no longer exists")
	ErrBadImage         = errors.New("E_BAD_IMAGE: WhatsApp rejected the photo")
	ErrBadGroupName     = errors.New("E_BAD_NAME: group names need 1 to 100 characters")
	ErrDescriptionSize  = errors.New("E_BAD_DESCRIPTION: description is too long")
	ErrUnknownGroupVerb = errors.New("E_BAD_ACTION: unknown member action")
)

// groupError turns a server refusal into an error whose prefix the app can explain.
func groupError(err error) error {
	switch {
	case err == nil:
		return nil
	case errors.Is(err, whatsmeow.ErrIQNotAuthorized), errors.Is(err, whatsmeow.ErrIQForbidden),
		errors.Is(err, whatsmeow.ErrNotInGroup), errors.Is(err, whatsmeow.ErrGroupInviteLinkUnauthorized):
		return fmt.Errorf("%w: %v", ErrNotAllowed, err)
	case errors.Is(err, whatsmeow.ErrInvalidImageFormat):
		return fmt.Errorf("%w: %v", ErrBadImage, err)
	case errors.Is(err, whatsmeow.ErrGroupNotFound), errors.Is(err, whatsmeow.ErrIQNotFound):
		return fmt.Errorf("%w: %v", ErrGroupGone, err)
	default:
		return stableError(err)
	}
}

func parseGroupJID(s string) (types.JID, error) {
	jid, err := parseJID(s)
	if err != nil {
		return types.EmptyJID, err
	}
	if jid.Server != types.GroupServer {
		return types.EmptyJID, ErrInvalidJID
	}
	return jid, nil
}

// groupOp runs one request against a group.
func (c *Client) groupOp(groupJID string, run func(context.Context, types.JID) error) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	jid, err := parseGroupJID(groupJID)
	if err != nil {
		return err
	}
	ctx, cancel := c.operationContext(60 * time.Second)
	defer cancel()
	if err = run(ctx, jid); err != nil {
		c.log.Warnf("group request failed: %v", err)
		return groupError(err)
	}
	return nil
}

func cleanGroupName(name string) (string, error) {
	name = strings.TrimSpace(name)
	if name == "" || utf8.RuneCountInString(name) > maxGroupNameLength {
		return "", ErrBadGroupName
	}
	return name, nil
}

func (c *Client) SetGroupName(groupJID, name string) error {
	name, err := cleanGroupName(name)
	if err != nil {
		return err
	}
	return c.groupOp(groupJID, func(ctx context.Context, jid types.JID) error {
		return c.inner.SetGroupName(ctx, jid, name)
	})
}

// SetGroupDescription changes the description; an empty one removes it.
func (c *Client) SetGroupDescription(groupJID, description string) error {
	description = strings.TrimSpace(description)
	if utf8.RuneCountInString(description) > maxGroupDescriptionLength {
		return ErrDescriptionSize
	}
	return c.groupOp(groupJID, func(ctx context.Context, jid types.JID) error {
		return c.inner.SetGroupTopic(ctx, jid, "", "", description)
	})
}

// SetGroupPhoto uploads a square JPEG as the group photo; an empty path removes the photo.
func (c *Client) SetGroupPhoto(groupJID, jpegPath string) error {
	var data []byte
	if jpegPath != "" {
		var err error
		if data, err = os.ReadFile(jpegPath); err != nil {
			return err
		}
		if len(data) == 0 {
			return ErrBadImage
		}
	}
	return c.groupOp(groupJID, func(ctx context.Context, jid types.JID) error {
		_, err := c.inner.SetGroupPhoto(ctx, jid, data)
		return err
	})
}

// SetGroupDisappearingTimer sets how long new messages last; 0 turns the timer off.
func (c *Client) SetGroupDisappearingTimer(groupJID string, seconds int64) error {
	return c.groupOp(groupJID, func(ctx context.Context, jid types.JID) error {
		return c.inner.SetDisappearingTimer(ctx, jid, time.Duration(seconds)*time.Second, time.Now())
	})
}

// SetGroupLocked chooses whether only admins can edit the group's name, photo and description.
func (c *Client) SetGroupLocked(groupJID string, adminsOnly bool) error {
	return c.groupOp(groupJID, func(ctx context.Context, jid types.JID) error {
		return c.inner.SetGroupLocked(ctx, jid, adminsOnly)
	})
}

// SetGroupAnnounce chooses whether only admins can send messages.
func (c *Client) SetGroupAnnounce(groupJID string, adminsOnly bool) error {
	return c.groupOp(groupJID, func(ctx context.Context, jid types.JID) error {
		return c.inner.SetGroupAnnounce(ctx, jid, adminsOnly)
	})
}

// SetGroupAdminAddOnly chooses whether only admins can add members.
func (c *Client) SetGroupAdminAddOnly(groupJID string, adminsOnly bool) error {
	mode := types.GroupMemberAddModeAllMember
	if adminsOnly {
		mode = types.GroupMemberAddModeAdmin
	}
	return c.groupOp(groupJID, func(ctx context.Context, jid types.JID) error {
		return c.inner.SetGroupMemberAddMode(ctx, jid, mode)
	})
}

// SetGroupJoinApproval chooses whether an admin must approve people before they join.
func (c *Client) SetGroupJoinApproval(groupJID string, required bool) error {
	return c.groupOp(groupJID, func(ctx context.Context, jid types.JID) error {
		return c.inner.SetGroupJoinApprovalMode(ctx, jid, required)
	})
}

// sameMember reports whether jid is any of the addresses of a participant.
func sameMember(p types.GroupParticipant, jid types.JID, norm func(types.JID) types.JID) bool {
	for _, alias := range []types.JID{p.JID, p.PhoneNumber, p.LID} {
		if !alias.IsEmpty() && (alias.ToNonAD() == jid || norm(alias) == jid) {
			return true
		}
	}
	return false
}

// memberAddress is the address the group itself uses for the person the app calls jid.
func memberAddress(members []types.GroupParticipant, jid types.JID, norm func(types.JID) types.JID) types.JID {
	for _, p := range members {
		if sameMember(p, jid, norm) {
			return p.JID
		}
	}
	return jid
}

// memberFailure is someone a member change didn't work for, with WhatsApp's status code.
type memberFailure struct {
	JID  string `json:"jid"`
	Code int    `json:"code"`
}

func memberFailures(results []types.GroupParticipant, norm func(types.JID) types.JID) []memberFailure {
	out := []memberFailure{}
	for _, p := range results {
		if p.Error == 0 {
			continue
		}
		j := p.PhoneNumber
		if j.IsEmpty() {
			j = p.JID
		}
		out = append(out, memberFailure{JID: norm(j).String(), Code: p.Error})
	}
	return out
}

// UpdateGroupMembers adds, removes, promotes or demotes the comma-separated JIDs. It returns the
// people it failed for as JSON; an error means nothing was changed.
func (c *Client) UpdateGroupMembers(groupJID, memberJIDs, action string) (string, error) {
	change := whatsmeow.ParticipantChange(action)
	if !slices.Contains([]whatsmeow.ParticipantChange{
		whatsmeow.ParticipantChangeAdd, whatsmeow.ParticipantChangeRemove,
		whatsmeow.ParticipantChangePromote, whatsmeow.ParticipantChangeDemote,
	}, change) {
		return "", ErrUnknownGroupVerb
	}
	var wanted []types.JID
	for _, s := range strings.Split(memberJIDs, ",") {
		j, err := parseJID(strings.TrimSpace(s))
		if err != nil {
			return "", err
		}
		wanted = append(wanted, j.ToNonAD())
	}
	var failures []memberFailure
	err := c.groupOp(groupJID, func(ctx context.Context, jid types.JID) error {
		info, err := c.inner.GetGroupInfo(ctx, jid)
		if err != nil {
			return err
		}
		targets := make([]types.JID, len(wanted))
		for i, w := range wanted {
			switch {
			case change != whatsmeow.ParticipantChangeAdd:
				targets[i] = memberAddress(info.Participants, w, c.normJID)
			case info.AddressingMode == types.AddressingModeLID:
				targets[i] = c.toLID(ctx, w)
			default:
				targets[i] = w
			}
		}
		results, err := c.inner.UpdateGroupParticipants(ctx, jid, targets, change)
		if err != nil {
			return err
		}
		failures = memberFailures(results, c.normJID)
		return nil
	})
	if err != nil {
		return "", err
	}
	data, err := json.Marshal(failures)
	return string(data), err
}

type joinRequestJSON struct {
	// ID is the address to approve or reject; JID is the one to show.
	ID          string `json:"id"`
	JID         string `json:"jid"`
	Name        string `json:"name"`
	RequestedAt int64  `json:"requestedAt"`
}

// GetGroupJoinRequestsJSON lists the people waiting for an admin to let them in.
func (c *Client) GetGroupJoinRequestsJSON(groupJID string) (string, error) {
	out := []joinRequestJSON{}
	err := c.groupOp(groupJID, func(ctx context.Context, jid types.JID) error {
		requests, err := c.inner.GetGroupRequestParticipants(ctx, jid)
		if err != nil {
			return err
		}
		for _, r := range requests {
			shown := c.normJID(r.JID)
			name, _ := c.bestContactName(r.JID, shown)
			out = append(out, joinRequestJSON{
				ID: r.JID.String(), JID: shown.String(), Name: name, RequestedAt: r.RequestedAt.Unix(),
			})
		}
		return nil
	})
	if err != nil {
		return "", err
	}
	data, err := json.Marshal(out)
	return string(data), err
}

// ResolveGroupJoinRequest approves or rejects one person waiting to join.
func (c *Client) ResolveGroupJoinRequest(groupJID, requestID string, approve bool) error {
	member, err := parseJID(requestID)
	if err != nil {
		return err
	}
	action := whatsmeow.ParticipantChangeReject
	if approve {
		action = whatsmeow.ParticipantChangeApprove
	}
	return c.groupOp(groupJID, func(ctx context.Context, jid types.JID) error {
		results, err := c.inner.UpdateGroupRequestParticipants(ctx, jid, []types.JID{member}, action)
		if err != nil {
			return err
		}
		if failed := memberFailures(results, c.normJID); len(failed) > 0 {
			return fmt.Errorf("E_REQUEST_FAILED: status %d", failed[0].Code)
		}
		return nil
	})
}

// ResetGroupInviteLink revokes the invite link and returns the new one.
func (c *Client) ResetGroupInviteLink(groupJID string) (string, error) {
	var link string
	err := c.groupOp(groupJID, func(ctx context.Context, jid types.JID) (err error) {
		link, err = c.inner.GetGroupInviteLink(ctx, jid, true)
		return err
	})
	return link, err
}

func (c *Client) LeaveGroup(groupJID string) error {
	return c.groupOp(groupJID, func(ctx context.Context, jid types.JID) error {
		return c.inner.LeaveGroup(ctx, jid)
	})
}

type communityGroupJSON struct {
	JID       string `json:"jid"`
	Name      string `json:"name"`
	IsDefault bool   `json:"isDefault"`
}

// GetCommunityGroupsJSON lists the groups linked to a community.
func (c *Client) GetCommunityGroupsJSON(communityJID string) (string, error) {
	out := []communityGroupJSON{}
	err := c.groupOp(communityJID, func(ctx context.Context, jid types.JID) error {
		groups, err := c.inner.GetSubGroups(ctx, jid)
		if err != nil {
			return err
		}
		for _, g := range groups {
			out = append(out, communityGroupJSON{JID: g.JID.String(), Name: g.Name, IsDefault: g.IsDefaultSubGroup})
		}
		return nil
	})
	if err != nil {
		return "", err
	}
	data, err := json.Marshal(out)
	return string(data), err
}

// LinkCommunityGroup adds an existing group to a community.
func (c *Client) LinkCommunityGroup(communityJID, groupJID string) error {
	child, err := parseGroupJID(groupJID)
	if err != nil {
		return err
	}
	return c.groupOp(communityJID, func(ctx context.Context, parent types.JID) error {
		return c.inner.LinkGroup(ctx, parent, child)
	})
}

// UnlinkCommunityGroup removes a group from a community; the group itself stays.
func (c *Client) UnlinkCommunityGroup(communityJID, groupJID string) error {
	child, err := parseGroupJID(groupJID)
	if err != nil {
		return err
	}
	return c.groupOp(communityJID, func(ctx context.Context, parent types.JID) error {
		return c.inner.UnlinkGroup(ctx, parent, child)
	})
}
