package engine

import (
	"context"
	"fmt"
	"time"

	wa "github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
)

// SendStatusReaction reacts to a contact's status with any emoji, or takes the reaction away when
// emoji is empty. ownerJid is who posted the status.
func (c *Client) SendStatusReaction(ownerJid, statusID, emoji string) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	owner, err := parseJID(ownerJid)
	if err != nil {
		return err
	}
	own := c.inner.Store.ID.ToNonAD()
	participants, err := statusReactionParticipants(own, owner)
	if err != nil {
		return err
	}
	if statusID == "" {
		return fmt.Errorf("missing status ID")
	}
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()

	// A status reaction is sent to the status address, encrypted only for the owner and this
	// account. SendMessage would encrypt it for everyone who can see this account's statuses,
	// so hypermeow's group send is called with the two participants.
	internals := c.inner.DangerousInternals()
	id := c.inner.GenerateMessageID()
	message := c.inner.BuildReaction(types.StatusBroadcastJID, participants[0], statusID, emoji)
	// kept so a participant that could not decrypt it can ask for it again
	if err = internals.AddRecentMessage(ctx, types.StatusBroadcastJID, id, message, nil); err != nil {
		return stableError(err)
	}
	response := internals.WaitResponse(id)
	err = sendToStatusParticipants(ctx, internals.SendGroup, own, participants, id, message)
	if err != nil {
		internals.CancelResponse(id, response)
		c.log.Errorf("status reaction failed: %v", err)
		return stableError(err)
	}
	select {
	case node := <-response:
		if node.Tag != "ack" {
			return fmt.Errorf("status reaction was interrupted")
		}
		if code := node.AttrGetter().OptionalInt("error"); code != 0 {
			return fmt.Errorf("status reaction was rejected with error %d", code)
		}
		return nil
	case <-ctx.Done():
		internals.CancelResponse(id, response)
		return stableError(ctx.Err())
	}
}

// statusReactionParticipants is who can read a reaction: the status's owner, then this account.
func statusReactionParticipants(own, owner types.JID) ([]types.JID, error) {
	owner = owner.ToNonAD()
	if owner.User == "" || (owner.Server != types.DefaultUserServer && owner.Server != types.HiddenUserServer) {
		return nil, ErrInvalidJID
	}
	if owner.User == own.User {
		return nil, fmt.Errorf("cannot react to your own status")
	}
	return []types.JID{owner, own.ToNonAD()}, nil
}

// sendToStatusParticipants calls hypermeow's group send for the status address. Its last
// parameter has a type this package cannot name; the zero value means no extra options.
func sendToStatusParticipants[Extra any](
	ctx context.Context,
	send func(context.Context, types.JID, types.JID, []types.JID, types.MessageID, *waE2E.Message, *wa.MessageDebugTimings, Extra) (string, []byte, error),
	own types.JID,
	participants []types.JID,
	id types.MessageID,
	message *waE2E.Message,
) error {
	var extra Extra
	_, _, err := send(ctx, own, types.StatusBroadcastJID, participants, id, message, &wa.MessageDebugTimings{}, extra)
	return err
}
