package engine

import "github.com/polymorfa/hypermeow/types/events"

func connectionState(evt interface{}) (state, reason string, ok bool) {
	switch e := evt.(type) {
	case *events.Connected:
		return "connected", "", true
	case *events.Disconnected:
		return "disconnected", "socket_closed", true
	case *events.StreamReplaced:
		return "disconnected", "stream_replaced", true
	case *events.TemporaryBan:
		return "banned", e.Code.String(), true
	case *events.ConnectFailure:
		return "connection_failed", e.Reason.NumberString(), true
	case *events.ClientOutdated:
		return "client_outdated", "", true
	case *events.KeepAliveTimeout:
		return "degraded", "keepalive_timeout", true
	case *events.KeepAliveRestored:
		return "connected", "keepalive_restored", true
	case *events.StreamError:
		return "connection_failed", e.Code, true
	case *events.LoggedOut:
		return "logged_out", e.Reason.NumberString(), true
	default:
		return "", "", false
	}
}
