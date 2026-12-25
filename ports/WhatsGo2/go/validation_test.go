package engine

import "testing"

func TestParseJIDRejectsMalformedInput(t *testing.T) {
	for _, value := range []string{"", "12345", "@s.whatsapp.net", "123@s.whatsapp.net@evil", "123@evil.net", "123@g.us/../x", "123 @g.us"} {
		if _, err := parseJID(value); err == nil {
			t.Errorf("accepted %q", value)
		}
	}
	for _, value := range []string{"123@s.whatsapp.net", "123@lid", "123-456@g.us", "123@newsletter"} {
		if _, err := parseJID(value); err != nil {
			t.Errorf("rejected %q: %v", value, err)
		}
	}
}
