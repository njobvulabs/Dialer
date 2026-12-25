package engine

import (
	"encoding/json"
	"fmt"
	"hash/fnv"
	"time"

	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
)

// groupPerson is someone named in a group notice.
type groupPerson struct {
	JID  string `json:"jid"`
	Me   bool   `json:"me,omitempty"`
	Name string `json:"name,omitempty"`
}

// groupChange is one thing that happened in a group, shown as a notice in its chat.
type groupChange struct {
	ID      string        `json:"id"`
	Kind    string        `json:"kind"`
	Actor   *groupPerson  `json:"actor,omitempty"`
	Targets []groupPerson `json:"targets,omitempty"`
	Value   string        `json:"value,omitempty"`
	// Past marks one read from a synced history: it is shown, but the group has since moved on.
	Past bool `json:"past,omitempty"`
}

// personFunc turns a JID into a groupPerson (normalised JID, whether it is you, known name).
type personFunc func(types.JID) groupPerson

// changeID is stable for the same notification, so one delivered twice is stored once.
func changeID(group types.JID, at time.Time, kind string, actor *groupPerson, targets []groupPerson, value string) string {
	h := fnv.New64a()
	if actor != nil {
		_, _ = h.Write([]byte(actor.JID))
	}
	for _, t := range targets {
		_, _ = h.Write([]byte("|" + t.JID))
	}
	_, _ = h.Write([]byte("=" + value))
	return fmt.Sprintf("sys_%s_%d_%s_%x", group.User, at.Unix(), kind, h.Sum64())
}

// groupChanges splits a group notification into the notices it stands for. Someone who
// joins or leaves on their own is told apart from someone added or removed by another.
func groupChanges(evt *events.GroupInfo, person personFunc) []groupChange {
	var actor *groupPerson
	switch {
	case evt.Sender != nil && !evt.Sender.IsEmpty():
		p := person(*evt.Sender)
		actor = &p
	case evt.SenderPN != nil && !evt.SenderPN.IsEmpty():
		p := person(*evt.SenderPN)
		actor = &p
	}

	var out []groupChange
	add := func(kind string, by *groupPerson, targets []groupPerson, value string) {
		out = append(out, groupChange{
			ID:   changeID(evt.JID, evt.Timestamp, kind, by, targets, value),
			Kind: kind, Actor: by, Targets: targets, Value: value,
		})
	}
	split := func(jids []types.JID) (own, others []groupPerson) {
		for _, j := range jids {
			p := person(j)
			if actor == nil || actor.JID == p.JID {
				own = append(own, p)
			} else {
				others = append(others, p)
			}
		}
		return own, others
	}
	people := func(jids []types.JID) []groupPerson {
		list := make([]groupPerson, 0, len(jids))
		for _, j := range jids {
			list = append(list, person(j))
		}
		return list
	}

	if len(evt.Join) > 0 {
		self, added := split(evt.Join)
		if evt.JoinReason == "invite" {
			add("join_link", nil, people(evt.Join), "")
		} else {
			if len(added) > 0 {
				add("add", actor, added, "")
			}
			if len(self) > 0 {
				add("join", nil, self, "")
			}
		}
	}
	if len(evt.Leave) > 0 {
		self, removed := split(evt.Leave)
		if len(removed) > 0 {
			add("remove", actor, removed, "")
		}
		if len(self) > 0 {
			add("leave", nil, self, "")
		}
	}
	if len(evt.Promote) > 0 {
		add("promote", actor, people(evt.Promote), "")
	}
	if len(evt.Demote) > 0 {
		add("demote", actor, people(evt.Demote), "")
	}
	toggle := func(kind string, on bool) {
		if on {
			add(kind+"_on", actor, nil, "")
		} else {
			add(kind+"_off", actor, nil, "")
		}
	}
	if evt.Name != nil {
		add("name", actor, nil, evt.Name.Name)
	}
	if evt.Topic != nil {
		add("description", actor, nil, evt.Topic.Topic)
	}
	if evt.Locked != nil {
		toggle("locked", evt.Locked.IsLocked)
	}
	if evt.Announce != nil {
		toggle("announce", evt.Announce.IsAnnounce)
	}
	if evt.Ephemeral != nil {
		if evt.Ephemeral.IsEphemeral {
			add("ephemeral_on", actor, nil, fmt.Sprint(evt.Ephemeral.DisappearingTimer))
		} else {
			add("ephemeral_off", actor, nil, "")
		}
	}
	if evt.MembershipApprovalMode != nil {
		toggle("approval", evt.MembershipApprovalMode.IsJoinApprovalRequired)
	}
	if evt.NewInviteLink != nil {
		add("invite_link", actor, nil, "")
	}
	return out
}

func (c *Client) groupPerson(jid types.JID) groupPerson {
	n := c.normJID(jid)
	name, _ := c.bestContactName(jid, n)
	return groupPerson{JID: n.String(), Me: c.isOwnJID(jid), Name: name}
}

func (c *Client) emitGroupChange(group types.JID, at time.Time, change groupChange) {
	data, err := json.Marshal(change)
	if err != nil {
		c.log.Warnf("group change encode failed: %v", err)
		return
	}
	c.cb.OnGroupChange(group.String(), string(data), at.Unix())
}

func (c *Client) handleGroupInfo(evt *events.GroupInfo) {
	for _, change := range groupChanges(evt, c.groupPerson) {
		c.emitGroupChange(evt.JID, evt.Timestamp, change)
	}
}

// joinedGroupChange is the notice for a group you just created or were added to.
func joinedGroupChange(evt *events.JoinedGroup, person personFunc, me groupPerson, now time.Time) (groupChange, time.Time) {
	var actor *groupPerson
	if evt.Sender != nil && !evt.Sender.IsEmpty() {
		p := person(*evt.Sender)
		actor = &p
	}
	kind, at, targets := "add", now, []groupPerson{me}
	switch {
	case evt.Type == "new":
		kind, targets = "created", nil
		if !evt.GroupCreated.IsZero() {
			at = evt.GroupCreated
		}
	case evt.Reason == "invite":
		kind, actor = "join_link", nil
	case actor != nil && actor.Me:
		kind, actor = "join", nil
	}
	// no timestamp comes with this notification, so the id uses what identifies the join
	version := evt.ParticipantVersionID
	if version == "" {
		version = fmt.Sprint(at.Unix())
	}
	id := fmt.Sprintf("sys_%s_joined_%s_%s", evt.JID.User, kind, version)
	return groupChange{ID: id, Kind: kind, Actor: actor, Targets: targets, Value: evt.Name}, at
}

func (c *Client) handleJoinedGroup(evt *events.JoinedGroup) {
	if c.inner == nil || c.inner.Store == nil || c.inner.Store.ID == nil {
		return
	}
	me := c.groupPerson(*c.inner.Store.ID)
	change, at := joinedGroupChange(evt, c.groupPerson, me, time.Now())
	c.emitGroupChange(evt.JID, at, change)
}

// handleGroupPicture adds a notice when a group's icon changes.
func (c *Client) handleGroupPicture(evt *events.Picture) {
	var actor *groupPerson
	if !evt.Author.IsEmpty() {
		p := c.groupPerson(evt.Author)
		actor = &p
	}
	kind := "photo"
	if evt.Remove {
		kind = "photo_removed"
	}
	c.emitGroupChange(evt.JID, evt.Timestamp, groupChange{
		ID:   changeID(evt.JID, evt.Timestamp, kind, actor, nil, evt.PictureID),
		Kind: kind, Actor: actor,
	})
}
