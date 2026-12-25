package engine

import (
	"encoding/json"
	"strconv"
	"strings"
	"time"

	"github.com/polymorfa/hypermeow/proto/waWeb"
	"github.com/polymorfa/hypermeow/types"
)

// historyGroupChange turns a "stub" message of a synced history, which records something that
// happened in a group, into the notice for it. ok is false for anything else.
func historyGroupChange(group types.JID, wm *waWeb.WebMessageInfo, person personFunc) (groupChange, bool) {
	id := wm.GetKey().GetID()
	if group.Server != types.GroupServer || id == "" || wm.MessageStubType == nil || wm.GetMessage() != nil {
		return groupChange{}, false
	}
	params := wm.GetMessageStubParameters()
	first := ""
	if len(params) > 0 {
		first = params[0]
	}

	var actor *groupPerson
	by := wm.GetParticipant()
	if by == "" {
		by = wm.GetKey().GetParticipant()
	}
	if jid, err := types.ParseJID(by); err == nil && jid.User != "" {
		p := person(jid)
		actor = &p
	}
	people := func() []groupPerson {
		var list []groupPerson
		for _, param := range params {
			if jid, ok := stubJID(param); ok {
				list = append(list, person(jid))
			}
		}
		return list
	}
	onOff := func(kind string) string {
		if first == "on" || first == "true" {
			return kind + "_on"
		}
		return kind + "_off"
	}

	change := groupChange{ID: "sys_" + group.User + "_history_" + id, Actor: actor, Past: true}
	switch wm.GetMessageStubType() {
	case waWeb.WebMessageInfo_GROUP_CREATE:
		change.Kind = "created"
	case waWeb.WebMessageInfo_GROUP_CHANGE_SUBJECT:
		change.Kind, change.Value = "name", first
	case waWeb.WebMessageInfo_GROUP_CHANGE_DESCRIPTION:
		change.Kind = "description"
	case waWeb.WebMessageInfo_GROUP_CHANGE_ICON:
		change.Kind = "photo"
		if first == "" {
			change.Kind = "photo_removed"
		}
	case waWeb.WebMessageInfo_GROUP_CHANGE_INVITE_LINK:
		change.Kind = "invite_link"
	case waWeb.WebMessageInfo_GROUP_CHANGE_RESTRICT:
		change.Kind = onOff("locked")
	case waWeb.WebMessageInfo_GROUP_CHANGE_ANNOUNCE:
		change.Kind = onOff("announce")
	case waWeb.WebMessageInfo_GROUP_MEMBERSHIP_JOIN_APPROVAL_MODE:
		change.Kind = onOff("approval")
	case waWeb.WebMessageInfo_CHANGE_EPHEMERAL_SETTING:
		if seconds, err := strconv.ParseInt(first, 10, 64); err == nil && seconds > 0 {
			change.Kind, change.Value = "ephemeral_on", first
		} else {
			change.Kind = "ephemeral_off"
		}
	case waWeb.WebMessageInfo_GROUP_PARTICIPANT_ADD:
		change.Kind, change.Targets = "add", people()
		// someone who "added" themselves joined
		if actor != nil && len(change.Targets) == 1 && change.Targets[0].JID == actor.JID {
			change.Kind, change.Actor = "join", nil
		}
	case waWeb.WebMessageInfo_GROUP_PARTICIPANT_INVITE:
		change.Kind, change.Actor, change.Targets = "join_link", nil, people()
	case waWeb.WebMessageInfo_GROUP_PARTICIPANT_REMOVE:
		change.Kind, change.Targets = "remove", people()
	case waWeb.WebMessageInfo_GROUP_PARTICIPANT_LEAVE:
		change.Kind, change.Actor, change.Targets = "leave", nil, people()
		if len(change.Targets) == 0 && actor != nil {
			change.Targets = []groupPerson{*actor}
		}
	case waWeb.WebMessageInfo_GROUP_PARTICIPANT_PROMOTE:
		change.Kind, change.Targets = "promote", people()
	case waWeb.WebMessageInfo_GROUP_PARTICIPANT_DEMOTE:
		change.Kind, change.Targets = "demote", people()
	default:
		return groupChange{}, false
	}
	return change, true
}

// stubJID reads the person a stub parameter names: an address, or an object holding one.
func stubJID(param string) (types.JID, bool) {
	if strings.HasPrefix(param, "{") {
		var object struct {
			ID  string `json:"id"`
			JID string `json:"jid"`
		}
		if json.Unmarshal([]byte(param), &object) != nil {
			return types.EmptyJID, false
		}
		param = object.ID
		if param == "" {
			param = object.JID
		}
	}
	if !strings.Contains(param, "@") {
		return types.EmptyJID, false
	}
	jid, err := types.ParseJID(param)
	return jid, err == nil && jid.User != ""
}

// dispatchHistoryNotice passes on a group notice found in a history, if wm holds one.
func (c *Client) dispatchHistoryNotice(group types.JID, wm *waWeb.WebMessageInfo) bool {
	change, ok := historyGroupChange(group, wm, c.groupPerson)
	if !ok {
		return false
	}
	at := time.Unix(int64(wm.GetMessageTimestamp()), 0)
	c.emit(func() { c.emitGroupChange(group, at, change) })
	return true
}
