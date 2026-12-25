package engine

import (
	"fmt"
	"regexp"

	waLog "github.com/polymorfa/hypermeow/util/log"
)

var jidInLog = regexp.MustCompile(`(?i)[a-z0-9._:-]+@(s\.whatsapp\.net|lid|g\.us|newsletter|broadcast|bot)`)

type redactingLogger struct{ inner waLog.Logger }

func (l redactingLogger) log(level string, message string, args ...any) {
	clean := jidInLog.ReplaceAllString(fmt.Sprintf(message, args...), "[jid]")
	switch level {
	case "debug":
		l.inner.Debugf("%s", clean)
	case "info":
		l.inner.Infof("%s", clean)
	case "warn":
		l.inner.Warnf("%s", clean)
	default:
		l.inner.Errorf("%s", clean)
	}
}

func (l redactingLogger) Debugf(message string, args ...any) { l.log("debug", message, args...) }
func (l redactingLogger) Infof(message string, args ...any)  { l.log("info", message, args...) }
func (l redactingLogger) Warnf(message string, args ...any)  { l.log("warn", message, args...) }
func (l redactingLogger) Errorf(message string, args ...any) { l.log("error", message, args...) }
func (l redactingLogger) Sub(module string) waLog.Logger {
	return redactingLogger{inner: l.inner.Sub(module)}
}
