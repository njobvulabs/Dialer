package engine

import (
	"testing"

	"github.com/polymorfa/hypermeow/types"
)

func TestChannelInviteCode(t *testing.T) {
	for link, want := range map[string]string{
		"https://whatsapp.com/channel/0029VaAbC_d-1":      "0029VaAbC_d-1",
		" http://www.whatsapp.com/channel/0029Va/123?x=1": "0029Va",
		"whatsapp.com/channel/0029Va":                     "0029Va",
		"0029Va":                                          "0029Va",
		"https://example.com/channel/0029Va":              "",
		"https://whatsapp.com/channel/":                   "",
		"two words":                                       "",
		"":                                                "",
	} {
		if got := channelInviteCode(link); got != want {
			t.Errorf("channelInviteCode(%q) = %q, want %q", link, got, want)
		}
	}
}

func TestChannelFromKeepsRoleAndSettings(t *testing.T) {
	meta := &types.NewsletterMetadata{
		ID:         types.NewJID("123", types.NewsletterServer),
		ViewerMeta: &types.NewsletterViewerMetadata{Role: types.NewsletterRoleOwner, Mute: types.NewsletterMuteOn},
	}
	meta.ThreadMeta.Name.Text = "News"
	meta.ThreadMeta.InviteCode = "abc"
	meta.ThreadMeta.Settings.ReactionCodes.Value = "ALL"
	got := channelFrom(meta)
	if got.Role != "owner" || !got.Muted || got.Invite != "abc" || got.Reactions != "all" || got.CreatedAt != 0 {
		t.Fatalf("unexpected channel: %+v", got)
	}
}

func TestParseChannelJIDRejectsOtherChats(t *testing.T) {
	if _, err := parseChannelJID("123@s.whatsapp.net"); err == nil {
		t.Fatal("a direct chat was accepted as a channel")
	}
	if _, err := parseChannelJID("123@newsletter"); err != nil {
		t.Fatal(err)
	}
}
