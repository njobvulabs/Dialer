package engine

import (
	"testing"

	"github.com/polymorfa/hypermeow/types"
)

func TestPlayedReceiptKind(t *testing.T) {
	for _, tc := range []struct {
		receipt types.ReceiptType
		fromMe  bool
		want    string
	}{
		{types.ReceiptTypePlayed, false, "played"},
		{types.ReceiptTypePlayed, true, "played_self"},
		{types.ReceiptTypePlayedSelf, true, "played_self"},
		{types.ReceiptTypeRead, false, ""},
		{types.ReceiptTypeDelivered, true, ""},
	} {
		if got := playedReceiptKind(tc.receipt, tc.fromMe); got != tc.want {
			t.Errorf("playedReceiptKind(%q, %v) = %q, want %q", tc.receipt, tc.fromMe, got, tc.want)
		}
	}
}
