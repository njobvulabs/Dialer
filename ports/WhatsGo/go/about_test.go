package engine

import "testing"

func TestCheckAboutUpdated(t *testing.T) {
	if err := checkAboutUpdated([]byte(`{"xwa2_update_text_status":{"result":"SUCCESS"}}`)); err != nil {
		t.Error(err)
	}
	for _, reply := range []string{`{}`, `{"xwa2_update_text_status":{"result":"FAILURE"}}`, `not json`} {
		if err := checkAboutUpdated([]byte(reply)); err == nil {
			t.Errorf("accepted %s", reply)
		}
	}
}
