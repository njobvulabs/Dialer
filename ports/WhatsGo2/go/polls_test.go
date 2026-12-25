package engine

import (
	"crypto/sha256"
	"encoding/hex"
	"strings"
	"testing"

	"github.com/polymorfa/hypermeow"
	"github.com/polymorfa/hypermeow/proto/waE2E"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
	"google.golang.org/protobuf/proto"
)

type pollSink struct {
	loginCallback
	question   string
	options    string
	selectable int64
	fromMe     bool
	quotedID   string
	messages   int
}

func (s *pollSink) OnPollMessage(_, _, _, question, options string, selectable, _ int64, fromMe bool, quotedID, _, _, _ string) {
	s.messages++
	s.question, s.options, s.selectable, s.fromMe, s.quotedID = question, options, selectable, fromMe, quotedID
}

func pollOf(name string, selectable uint32, options ...string) *waE2E.PollCreationMessage {
	poll := &waE2E.PollCreationMessage{Name: proto.String(name), SelectableOptionsCount: proto.Uint32(selectable)}
	for _, option := range options {
		poll.Options = append(poll.Options, &waE2E.PollCreationMessage_Option{OptionName: proto.String(option)})
	}
	return poll
}

func TestValidPollRules(t *testing.T) {
	long := strings.Repeat("a", pollMaxOption+1)
	many := make([]string, pollMaxOptions+1)
	for i := range many {
		many[i] = string(rune('a' + i))
	}
	for _, test := range []struct {
		name       string
		question   string
		options    []string
		selectable int64
		want       bool
	}{
		{"two options", "Lunch?", []string{"Pizza", "Sushi"}, 1, true},
		{"any number of answers", "Lunch?", []string{"Pizza", "Sushi", "Tacos"}, 0, true},
		{"all of them", "Lunch?", []string{"Pizza", "Sushi"}, 2, true},
		{"no question", "  ", []string{"Pizza", "Sushi"}, 1, false},
		{"one option", "Lunch?", []string{"Pizza"}, 1, false},
		{"too many options", "Lunch?", many, 1, false},
		{"duplicate option", "Lunch?", []string{"Pizza", "Pizza"}, 1, false},
		{"empty option", "Lunch?", []string{"Pizza", " "}, 1, false},
		{"option too long", "Lunch?", []string{"Pizza", long}, 1, false},
		{"more answers than options", "Lunch?", []string{"Pizza", "Sushi"}, 3, false},
		{"negative answers", "Lunch?", []string{"Pizza", "Sushi"}, -1, false},
		{"question too long", strings.Repeat("q", pollMaxQuestion+1), []string{"Pizza", "Sushi"}, 1, false},
	} {
		if got := validPoll(test.question, test.options, test.selectable); got != test.want {
			t.Errorf("%s: valid = %t, want %t", test.name, got, test.want)
		}
	}
}

func TestSplitPollOptions(t *testing.T) {
	if got := splitPollOptions(""); got != nil {
		t.Fatalf("empty options = %v", got)
	}
	got := splitPollOptions("a" + pollOptionSeparator + "b c" + pollOptionSeparator + "d")
	if len(got) != 3 || got[0] != "a" || got[1] != "b c" || got[2] != "d" {
		t.Fatalf("options = %v", got)
	}
}

func TestPollCreationFindsEveryVersion(t *testing.T) {
	poll := pollOf("Q", 1, "a", "b")
	for name, message := range map[string]*waE2E.Message{
		"v1": {PollCreationMessage: poll},
		"v2": {PollCreationMessageV2: poll},
		"v3": {PollCreationMessageV3: poll},
		"v4": {PollCreationMessageV4: &waE2E.FutureProofMessage{Message: &waE2E.Message{PollCreationMessage: poll}}},
		"v5": {PollCreationMessageV5: poll},
		"v6": {PollCreationMessageV6: poll},
	} {
		if pollCreation(message) == nil {
			t.Errorf("%s poll not found", name)
		}
	}
	if pollCreation(&waE2E.Message{Conversation: proto.String("hi")}) != nil {
		t.Fatal("a text message is not a poll")
	}
}

func TestDispatchContentReportsAPoll(t *testing.T) {
	sink := &pollSink{}
	client := &Client{cb: sink}
	poll := pollOf("Where to?", 0, "Beach", "Hills", "City")
	poll.ContextInfo = &waE2E.ContextInfo{StanzaID: proto.String("quoted-id")}
	client.dispatchContent(&events.Message{
		Info:    types.MessageInfo{ID: "poll-id", MessageSource: types.MessageSource{IsFromMe: true}},
		Message: &waE2E.Message{PollCreationMessage: poll},
	})
	if sink.messages != 1 {
		t.Fatalf("poll reported %d times", sink.messages)
	}
	if sink.question != "Where to?" || sink.selectable != 0 || !sink.fromMe || sink.quotedID != "quoted-id" {
		t.Fatalf("poll = %q selectable=%d fromMe=%t quoted=%q", sink.question, sink.selectable, sink.fromMe, sink.quotedID)
	}
	if got := strings.Split(sink.options, pollOptionSeparator); len(got) != 3 || got[0] != "Beach" || got[2] != "City" {
		t.Fatalf("options = %q", sink.options)
	}
}

func TestPollOptionHashIsSHA256OfTheName(t *testing.T) {
	want := sha256.Sum256([]byte("Beach"))
	got := whatsmeow.HashPollOptions([]string{"Beach"})
	if len(got) != 1 || hex.EncodeToString(got[0]) != hex.EncodeToString(want[:]) {
		t.Fatal("option hash differs from SHA-256 of the option name")
	}
}
