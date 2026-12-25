package engine

import (
	"errors"
	"fmt"
	"testing"

	wa "github.com/polymorfa/hypermeow"
)

func TestInviteError(t *testing.T) {
	for _, err := range []error{
		wa.ErrInviteLinkRevoked, wa.ErrInviteLinkInvalid,
		&wa.IQError{Code: 400}, fmt.Errorf("lookup: %w", &wa.IQError{Code: 404}),
	} {
		if !errors.Is(inviteError(err), ErrInviteInvalid) {
			t.Errorf("%v should mean a dead link", err)
		}
	}
	for _, err := range []error{&wa.IQError{Code: 429}, &wa.IQError{Code: 500}, errors.New("no network")} {
		if errors.Is(inviteError(err), ErrInviteInvalid) {
			t.Errorf("%v says nothing about the link", err)
		}
	}
}
