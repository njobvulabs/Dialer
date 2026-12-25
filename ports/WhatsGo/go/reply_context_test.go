package engine

import (
	"testing"

	"github.com/polymorfa/hypermeow/types"
)

func TestMessageContextReplyIsConsumedOnce(t *testing.T) {
	c := &Client{}
	chat := types.NewJID("15550001111", types.DefaultUserServer)
	c.SetReplyContext("local_1", "QUOTED1", "15550002222@s.whatsapp.net", "hello")

	ci := c.messageContext(chat, "local_1")
	if ci.GetStanzaID() != "QUOTED1" {
		t.Fatalf("stanza id = %q", ci.GetStanzaID())
	}
	if ci.GetParticipant() != "15550002222@s.whatsapp.net" {
		t.Fatalf("participant = %q", ci.GetParticipant())
	}
	if ci.GetQuotedMessage().GetConversation() != "hello" {
		t.Fatalf("quoted text = %q", ci.GetQuotedMessage().GetConversation())
	}
	if ci.GetIsForwarded() {
		t.Fatal("reply must not be marked forwarded")
	}
	if again := c.messageContext(chat, "local_1"); again != nil {
		t.Fatalf("reply context reused: %v", again)
	}
}

func TestMessageContextCombinesForwardAndReply(t *testing.T) {
	c := &Client{}
	chat := types.NewJID("15550001111", types.DefaultUserServer)
	c.MarkForwarded("local_2")
	c.SetReplyContext("local_2", "QUOTED2", "15550002222@s.whatsapp.net", "")
	ci := c.messageContext(chat, "local_2")
	if !ci.GetIsForwarded() || ci.GetStanzaID() != "QUOTED2" {
		t.Fatalf("got %v", ci)
	}
}

func TestMessageContextNoneIsNil(t *testing.T) {
	c := &Client{}
	if ci := c.messageContext(types.EmptyJID, ""); ci != nil {
		t.Fatalf("expected nil, got %v", ci)
	}
}
