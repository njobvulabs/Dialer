package engine

import (
	"testing"

	"github.com/polymorfa/hypermeow/proto/waWeb"
)

func TestHistoryStatusName(t *testing.T) {
	for status, want := range map[waWeb.WebMessageInfo_Status]string{
		waWeb.WebMessageInfo_ERROR:        "",
		waWeb.WebMessageInfo_PENDING:      "",
		waWeb.WebMessageInfo_SERVER_ACK:   "",
		waWeb.WebMessageInfo_DELIVERY_ACK: "delivered_to_all",
		waWeb.WebMessageInfo_READ:         "read_by_all",
		waWeb.WebMessageInfo_PLAYED:       "played_by_all",
	} {
		if got := historyStatusName(&waWeb.WebMessageInfo{Status: status.Enum()}); got != want {
			t.Errorf("%v = %q, want %q", status, got, want)
		}
	}
	if got := historyStatusName(&waWeb.WebMessageInfo{}); got != "" {
		t.Errorf("no status = %q", got)
	}
}
