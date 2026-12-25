package engine

import (
	"encoding/hex"
	"errors"
	"fmt"
	"strings"
	"time"

	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

const (
	pollOptionSeparator = "\x1f"
	pollMinOptions      = 2
	pollMaxOptions      = 12
	pollMaxQuestion     = 255
	pollMaxOption       = 100
)

var (
	errPollChannel = errors.New("polls can't be sent to a channel")
	errPollInvalid = errors.New("a poll needs a question and two to twelve different options")
)

func splitPollOptions(joined string) []string {
	if joined == "" {
		return nil
	}
	return strings.Split(joined, pollOptionSeparator)
}

func validPoll(question string, options []string, selectable int64) bool {
	if strings.TrimSpace(question) == "" || len([]rune(question)) > pollMaxQuestion {
		return false
	}
	if len(options) < pollMinOptions || len(options) > pollMaxOptions {
		return false
	}
	if selectable < 0 || selectable > int64(len(options)) {
		return false
	}
	seen := make(map[string]bool, len(options))
	for _, option := range options {
		if strings.TrimSpace(option) == "" || len([]rune(option)) > pollMaxOption || seen[option] {
			return false
		}
		seen[option] = true
	}
	return true
}

func (c *Client) SendPollMessage(chatJid, question, options string, selectable int64, quotedStanzaID, quotedSenderJid, quotedText string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	jid, err := parseJID(chatJid)
	if err != nil {
		return "", err
	}
	if jid.Server == types.NewsletterServer {
		return "", errPollChannel
	}
	names := splitPollOptions(options)
	if !validPoll(question, names, selectable) {
		return "", errPollInvalid
	}
	msg := c.inner.BuildPollCreation(question, names, int(selectable))
	if quotedStanzaID != "" {
		participant, err := parseJID(quotedSenderJid)
		if err != nil {
			return "", err
		}
		msg.PollCreationMessage.ContextInfo = &waE2E.ContextInfo{
			StanzaID:      proto.String(quotedStanzaID),
			Participant:   proto.String(c.participantFor(jid, participant).String()),
			QuotedMessage: c.quotedMessage(quotedStanzaID, quotedText),
		}
	}
	c.inner.WaitForConnection(reconnectWait)
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	resp, err := c.inner.SendMessage(ctx, jid, msg)
	if err != nil {
		c.log.Errorf("poll send failed: %v", err)
		return "", stableError(err)
	}
	return result(resp.ID, resp.Timestamp.Unix()), nil
}

func (c *Client) SendPollVote(chatJid, pollSenderJid, pollID string, pollFromMe bool, selected string) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	if pollID == "" {
		return "", fmt.Errorf("missing poll ID")
	}
	chat, err := parseJID(chatJid)
	if err != nil {
		return "", err
	}
	sender := c.inner.Store.ID.ToNonAD()
	if !pollFromMe {
		sender, err = parseJID(pollSenderJid)
		if err != nil {
			return "", err
		}
	}
	sender = c.participantFor(chat, sender)
	info := &types.MessageInfo{
		MessageSource: types.MessageSource{
			Chat:     chat,
			Sender:   sender,
			IsFromMe: pollFromMe,
			IsGroup:  chat.Server == types.GroupServer,
		},
		ID: pollID,
	}
	c.inner.WaitForConnection(reconnectWait)
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	vote, err := c.inner.BuildPollVote(ctx, info, splitPollOptions(selected))
	if err != nil {
		c.log.Errorf("poll vote could not be built: %v", err)
		return "", stableError(err)
	}
	resp, err := c.inner.SendMessage(ctx, chat, vote)
	if err != nil {
		c.log.Errorf("poll vote failed: %v", err)
		return "", stableError(err)
	}
	return result(resp.ID, resp.Timestamp.Unix()), nil
}

func pollCreation(m *waE2E.Message) *waE2E.PollCreationMessage {
	candidates := []*waE2E.PollCreationMessage{
		m.GetPollCreationMessage(),
		m.GetPollCreationMessageV2(),
		m.GetPollCreationMessageV3(),
		m.GetPollCreationMessageV4().GetMessage().GetPollCreationMessage(),
		m.GetPollCreationMessageV5(),
		m.GetPollCreationMessageV6(),
	}
	for _, poll := range candidates {
		if poll != nil {
			return poll
		}
	}
	return nil
}

func (c *Client) dispatchPoll(e *events.Message, poll *waE2E.PollCreationMessage) {
	options := make([]string, 0, len(poll.GetOptions()))
	for _, option := range poll.GetOptions() {
		options = append(options, option.GetOptionName())
	}
	quotedID, quotedText, quotedSender := c.quoteOf(poll.GetContextInfo())
	c.cb.OnPollMessage(
		c.normJID(e.Info.Chat).String(), c.normJID(e.Info.Sender).String(), e.Info.ID,
		poll.GetName(), strings.Join(options, pollOptionSeparator), int64(poll.GetSelectableOptionsCount()),
		e.Info.Timestamp.Unix(), e.Info.IsFromMe,
		quotedID, quotedText, quotedSender, e.Info.PushName,
	)
}

func (c *Client) dispatchPollVote(e *events.Message) {
	update := e.Message.GetPollUpdateMessage()
	pollID := update.GetPollCreationMessageKey().GetID()
	if pollID == "" {
		return
	}
	ctx, cancel := c.operationContext(15 * time.Second)
	defer cancel()
	vote, err := c.inner.DecryptPollVote(ctx, e)
	if err != nil {
		c.log.Debugf("a poll vote could not be read")
		return
	}
	hashes := make([]string, 0, len(vote.GetSelectedOptions()))
	for _, hash := range vote.GetSelectedOptions() {
		hashes = append(hashes, hex.EncodeToString(hash))
	}
	at := e.Info.Timestamp.Unix()
	if ms := update.GetSenderTimestampMS(); ms > 0 {
		at = ms / 1000
	}
	c.cb.OnPollVote(
		c.normJID(e.Info.Chat).String(), pollID, c.normJID(e.Info.Sender).String(),
		e.Info.IsFromMe, strings.Join(hashes, ","), at,
	)
}
