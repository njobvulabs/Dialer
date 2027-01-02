package engine

import (
	"encoding/binary"
	"encoding/json"
	"errors"
	"strings"
	"sync"
	"sync/atomic"
	"time"

	waBinary "github.com/polymorfa/hypermeow/binary"
	"github.com/polymorfa/hypermeow/types"
	"github.com/polymorfa/hypermeow/types/events"
	"github.com/purpshell/meowcaller"
	"github.com/rs/zerolog"
)

type activeCall struct {
	call        *meowcaller.Call
	source      atomic.Pointer[kotlinAudioSource]
	group       atomic.Bool // >= 2 remote participants: per-participant video, not the 1:1 sink
	audioFrames chan []byte
	audioDone   chan struct{}
	audioClose  sync.Once
	audioDrops  atomic.Int64
}

var audioBufferPool = sync.Pool{New: func() any { return make([]byte, 0, 2048) }}

func (c *Client) newActiveCall(call *meowcaller.Call) *activeCall {
	ac := &activeCall{call: call, audioFrames: make(chan []byte, 4), audioDone: make(chan struct{})}
	go func() {
		for {
			select {
			case <-ac.audioDone:
				for {
					select {
					case frame := <-ac.audioFrames:
						audioBufferPool.Put(frame[:0])
					default:
						return
					}
				}
			case frame := <-ac.audioFrames:
				func() {
					defer func() {
						if r := recover(); r != nil {
							c.log.Errorf("audio callback panic: %v", r)
						}
					}()
					c.cb.OnCallAudioFrame(call.ID(), frame)
				}()
				audioBufferPool.Put(frame[:0])
			}
		}
	}()
	return ac
}

func (ac *activeCall) stopAudio() {
	ac.audioClose.Do(func() { close(ac.audioDone) })
}

func (ac *activeCall) sendAudio(frame []float32) {
	select {
	case <-ac.audioDone:
		return
	default:
	}
	buffer := audioBufferPool.Get().([]byte)
	needed := len(frame) * 2
	if cap(buffer) < needed {
		buffer = make([]byte, needed)
	}
	buffer = buffer[:needed]
	for i, sample := range frame {
		if sample > 1 {
			sample = 1
		} else if sample < -1 {
			sample = -1
		}
		binary.LittleEndian.PutUint16(buffer[i*2:], uint16(int16(sample*32767)))
	}
	select {
	case <-ac.audioDone:
		audioBufferPool.Put(buffer[:0])
	case ac.audioFrames <- buffer:
	default:
		ac.audioDrops.Add(1)
		audioBufferPool.Put(buffer[:0])
	}
}

// ---------------------------------------------------------------- setup

func (c *Client) initCallClient() {
	if c.callClient != nil {
		return
	}
	// Registered before meowcaller's own handler so the offer's time and group are known
	// by the time OnIncomingCall fires (whatsmeow runs handlers in registration order).
	c.inner.AddEventHandler(func(evt any) {
		if ev, ok := evt.(*events.CallOffer); ok {
			c.offerMeta.Store(ev.CallID, offerMeta{at: ev.Timestamp, groupJID: ev.GroupJID})
		}
		if ev, ok := evt.(*events.CallPreAccept); ok {
			if _, live := c.calls.Load(ev.CallID); live {
				id := ev.CallID
				c.emit(func() { c.cb.OnCallStateChanged(id, "ringing") })
			}
		}
	})
	c.callClient = meowcaller.NewClient(c.inner, meowcaller.WithLogger(zerolog.New(callLogWriter{c}).Level(zerolog.DebugLevel)))
	c.callClient.OnIncomingCall(func(call *meowcaller.Call) {
		if c.applyCallRules(call) {
			return
		}
		if !c.callsEnabled.Load() {
			// The user turned calls off: no ring, no call log, nothing for the app to show.
			// The library has already sent its preaccept; the call ends when the caller gives up.
			c.offerMeta.Delete(call.ID())
			c.log.Infof("call %s: ignored, calls are turned off", call.ID())
			return
		}
		c.log.Warnf("call %s: offer received", call.ID())
		meta := offerMeta{}
		if v, ok := c.offerMeta.LoadAndDelete(call.ID()); ok {
			meta = v.(offerMeta)
		}
		_, isGroup := call.GroupState()
		ring := c.shouldRing(call, meta, time.Now())
		ts := meta.at.Unix()
		if meta.at.IsZero() {
			ts = time.Now().Unix()
		}
		groupJID := ""
		if !meta.groupJID.IsEmpty() {
			groupJID = meta.groupJID.String()
		}
		if ring {
			ac := c.newActiveCall(call)
			c.calls.Store(call.ID(), ac)
			c.wireCall(ac)
		}
		// peer is a LID: map it to the phone JID so Kotlin can find the saved contact name
		peer := c.normJID(call.Peer()).String()
		c.emit(func() { c.cb.OnIncomingCall(call.ID(), peer, call.IsVideo(), groupJID, isGroup, ts, ring) })
	})
}

type callRuleSet struct {
	Mode  string   `json:"mode"`
	Users []string `json:"users"`
}

type callRules struct {
	Reject callRuleSet `json:"reject"`
	Busy   callRuleSet `json:"busy"`
}

func (r callRuleSet) matches(user string) bool {
	switch r.Mode {
	case "all":
		return true
	case "selected":
		for _, u := range r.Users {
			if u == user {
				return true
			}
		}
	}
	return false
}

// SetCallRules sets which callers are turned away without ringing, as JSON:
// {"reject":{"mode":"off|all|selected","users":[...]},"busy":{...}}. It works with calls off.
func (c *Client) SetCallRules(rules string) error {
	var parsed callRules
	if rules != "" {
		if err := json.Unmarshal([]byte(rules), &parsed); err != nil {
			return err
		}
	}
	c.callRules.Store(&parsed)
	return nil
}

// applyCallRules turns a 1:1 call away at once when a rule matches, and tells the app so that it
// is logged. Late offers are left alone: the caller has long given up.
func (c *Client) applyCallRules(call *meowcaller.Call) bool {
	rules := c.callRules.Load()
	if rules == nil {
		return false
	}
	if _, isGroup := call.GroupState(); isGroup {
		return false
	}
	user := c.normJID(call.Peer()).User
	if !rules.Reject.matches(user) && !rules.Busy.matches(user) {
		return false
	}
	meta := offerMeta{}
	if v, ok := c.offerMeta.LoadAndDelete(call.ID()); ok {
		meta = v.(offerMeta)
	}
	now := time.Now()
	if !meta.at.IsZero() && now.Sub(meta.at) > staleOfferAge {
		return false
	}
	ts := meta.at.Unix()
	if meta.at.IsZero() {
		ts = now.Unix()
	}
	if rules.Reject.matches(user) {
		if err := call.Reject(); err != nil {
			c.log.Warnf("call %s: could not turn the caller away: %v", call.ID(), err)
		}
	} else if err := c.sendBusyReject(call); err != nil {
		c.log.Warnf("call %s: could not answer busy: %v", call.ID(), err)
	}
	c.log.Infof("call %s: turned away by a call rule", call.ID())
	peer := c.normJID(call.Peer()).String()
	c.emit(func() { c.cb.OnIncomingCall(call.ID(), peer, call.IsVideo(), "", false, ts, false) })
	return true
}

// sendBusyReject answers an offer the way a phone that is already on a call does: a reject with
// the reason "busy", which the caller shows as busy instead of declined.
func (c *Client) sendBusyReject(call *meowcaller.Call) error {
	internal := c.inner.DangerousInternals()
	peer := call.Peer()
	ctx, cancel := c.operationContext(15 * time.Second)
	defer cancel()
	return internal.SendNode(ctx, waBinary.Node{
		Tag: "call",
		Attrs: waBinary.Attrs{
			"to": peer,
			"id": c.inner.GenerateMessageID(),
		},
		Content: []waBinary.Node{{
			Tag: "reject",
			Attrs: waBinary.Attrs{
				"call-id":      call.ID(),
				"call-creator": peer,
				"count":        "0",
				"reason":       "busy",
			},
		}},
	})
}

// offerMeta is what the raw <offer> says about a call that meowcaller's Call doesn't expose.
type offerMeta struct {
	at       time.Time
	groupJID types.JID
}

// staleOfferAge is how old an offer can be and still ring. Offers delivered during
// offline sync are usually minutes or hours old: the caller has long given up.
const staleOfferAge = 60 * time.Second

// shouldRing decides whether an incoming offer rings the phone or is only logged.
// It does not ring for an offer that arrived late (offline sync), or for a group
// voice chat: a call bound to a group chat whose roster doesn't show us being rung.
func (c *Client) shouldRing(call *meowcaller.Call, meta offerMeta, now time.Time) bool {
	state, isGroup := call.GroupState()
	selfState, listed := "", false
	if isGroup {
		selfState, listed = c.selfRosterState(state.Participants)
		c.log.Infof("call %s: group offer, group chat=%t, %d participants, self listed=%t state=%q",
			call.ID(), !meta.groupJID.IsEmpty(), len(state.Participants), listed, selfState)
	}
	ring := decideRing(now, meta.at, isGroup, !meta.groupJID.IsEmpty(), listed, selfState)
	if !ring {
		c.log.Infof("call %s: not ringing (offer age %s)", call.ID(), now.Sub(meta.at).Round(time.Second))
	}
	return ring
}

// decideRing is the pure ring rule behind shouldRing.
func decideRing(now, offeredAt time.Time, isGroup, boundToGroupChat, selfListed bool, selfState string) bool {
	if !offeredAt.IsZero() && now.Sub(offeredAt) > staleOfferAge {
		return false
	}
	if !isGroup || !boundToGroupChat {
		return true
	}
	return selfListed && ringingState(selfState)
}

func ringingState(s string) bool {
	switch s {
	case "ringing", "calling", "invited":
		return true
	}
	return false
}

// selfRosterState finds our own entry (by LID or phone JID) in a group call roster.
func (c *Client) selfRosterState(ps []meowcaller.GroupCallParticipant) (string, bool) {
	if c.inner.Store == nil {
		return "", false
	}
	var ownPN, ownLID string
	if c.inner.Store.ID != nil {
		ownPN = c.inner.Store.ID.User
	}
	ownLID = c.inner.Store.GetLID().User
	for _, p := range ps {
		for _, j := range []types.JID{p.JID, p.PN} {
			if j.IsEmpty() {
				continue
			}
			if (ownPN != "" && j.User == ownPN) || (ownLID != "" && j.User == ownLID) {
				return p.State, true
			}
		}
	}
	return "", false
}

// wireCall registers every listener once, for incoming and outgoing calls alike.
func (c *Client) wireCall(ac *activeCall) {
	call := ac.call
	id := call.ID()

	call.OnStateChange(func(p meowcaller.CallPhase) {
		c.log.Warnf("call %s: phase %s", id, phaseString(p))
		c.emit(func() { c.cb.OnCallStateChanged(id, phaseString(p)) })
	})
	call.OnReady(func() {
		c.log.Warnf("call %s: media ready", id)
		c.emit(func() { c.cb.OnCallStateChanged(id, "active") })
	})
	call.OnEnd(func(reason string) {
		c.log.Warnf("call %s: ended (%s)", id, reason)
		c.calls.Delete(id)
		ac.stopAudio()
		if drops := ac.audioDrops.Load(); drops > 0 {
			c.log.Warnf("call audio dropped %d frames", drops)
		}
		if source := ac.source.Load(); source != nil {
			_ = source.Close()
		}
		c.emit(func() { c.cb.OnCallEnded(id, reason) })
	})

	call.OnVideoState(func(v meowcaller.VideoState) {
		c.emit(func() { c.cb.OnCallVideoState(id, v.Active, v.Upgrade, int64(v.Orientation), int64(v.Raw)) })
	})
	call.OnVideoKeyframeRequest(func() { c.emit(func() { c.cb.OnCallKeyframeRequest(id) }) })
	call.OnMuteState(func(muted bool) {
		c.log.Warnf("call %s: peer mute state %v (the library sends the accept when the first one arrives after Answer)", id, muted)
		c.emit(func() { c.cb.OnCallPeerMuted(id, muted) })
	})
	call.OnReaction(func(r meowcaller.CallReaction) {
		c.emit(func() { c.cb.OnCallReaction(id, r.Emoji, c.normJID(r.Sender).String(), r.Removed) })
	})
	call.OnGroupState(func(s meowcaller.GroupCallState) { c.emit(func() { c.emitParticipants(ac, s) }) })

	// 1:1 video arrives here; group video arrives per participant below
	call.ReceiveVideo(meowcaller.VideoSinkFunc(func(au []byte) {
		if !ac.group.Load() {
			c.cb.OnCallVideoFrame(id, "", -1, au)
		}
	}))
	call.OnParticipantVideoFrame(func(f meowcaller.ParticipantVideoFrame) {
		if ac.group.Load() {
			c.cb.OnCallVideoFrame(id, c.normJID(f.Sender).String(), int64(f.Orientation), f.AccessUnit)
		}
	})

	// phases that fired before the listeners were attached (calling/ringing) are replayed here,
	// otherwise the UI can stay on "Calling…" and never show "Ringing…"
	if p := call.State(); p != meowcaller.CallPhaseIdle {
		c.emit(func() { c.cb.OnCallStateChanged(id, phaseString(p)) })
	}
}

type participantJSON struct {
	JID   string `json:"jid"`
	State string `json:"state"`
	Hand  bool   `json:"hand"`
}

func (c *Client) emitParticipants(ac *activeCall, s meowcaller.GroupCallState) {
	own := ""
	if c.inner.Store != nil && c.inner.Store.ID != nil {
		own = c.inner.Store.ID.User
	}
	out := make([]participantJSON, 0, len(s.Participants))
	others := 0
	for _, p := range s.Participants {
		jid := c.normJID(p.JID)
		if !p.PN.IsEmpty() {
			jid = p.PN.ToNonAD()
		}
		if jid.User != own {
			others++
		}
		out = append(out, participantJSON{JID: jid.String(), State: p.State, Hand: p.HandRaised})
	}
	ac.group.Store(others >= 2)
	if b, err := json.Marshal(out); err == nil {
		c.cb.OnCallParticipants(ac.call.ID(), string(b))
	}
}

// ---------------------------------------------------------------- lifecycle

// SetCallsEnabled turns calls on or off for this app. While off, incoming calls are ignored and
// new calls can't be placed.
func (c *Client) SetCallsEnabled(enabled bool) { c.callsEnabled.Store(enabled) }

func (c *Client) InitiateCall(jid string, isVideo bool) (string, error) {
	if err := c.requireLogin(); err != nil {
		return "", err
	}
	if !c.callsEnabled.Load() {
		return "", ErrCallsDisabled
	}
	if _, err := parseJID(jid); err != nil {
		return "", err
	}
	c.initCallClient()
	ctx, cancel := c.operationContext(30 * time.Second)
	defer cancel()
	call, err := c.callClient.CallWithOptions(ctx, jid, meowcaller.CallOptions{Video: isVideo})
	if err != nil {
		return "", stableError(err)
	}
	ac := c.newActiveCall(call)
	ac.source.Store(newKotlinAudioSource(call.ID()))
	c.calls.Store(call.ID(), ac)
	call.Receive(&kotlinAudioSink{call: ac})
	call.Play(ac.source.Load())
	c.wireCall(ac)
	id := call.ID()
	call.OnPeerAccept(func() {
		c.log.Warnf("call %s: peer accepted, showing the call as active", id)
		c.emit(func() { c.cb.OnCallStateChanged(id, "active") })
	})
	return id, nil
}

func (c *Client) AnswerCall(callID string) error {
	c.log.Warnf("call %s: answer requested", callID)
	err := c.withCall(callID, func(ac *activeCall) error {
		ac.source.Store(newKotlinAudioSource(callID))
		ac.call.Receive(&kotlinAudioSink{call: ac})
		ac.call.Play(ac.source.Load())
		c.log.Warnf("call %s: phase before answer is %s", callID, phaseString(ac.call.State()))
		return ac.call.Answer()
	})
	c.log.Warnf("call %s: Answer returned %v", callID, err)
	return err
}

func (c *Client) RejectCall(callID string) error {
	c.log.Warnf("call %s: reject requested", callID)
	err := c.withCall(callID, func(ac *activeCall) error { return ac.call.Reject() })
	c.log.Warnf("call %s: Reject returned %v", callID, err)
	return err
}

func (c *Client) HangupCall(callID string) error {
	return c.withCall(callID, func(ac *activeCall) error { return ac.call.Hangup() })
}

// ---------------------------------------------------------------- video

func (c *Client) StartCallVideo(callID string) error {
	return c.withCall(callID, func(ac *activeCall) error { return ac.call.StartVideo() })
}

func (c *Client) StopCallVideo(callID string) error {
	return c.withCall(callID, func(ac *activeCall) error { return ac.call.StopVideo() })
}

func (c *Client) AcceptCallVideo(callID string) error {
	return c.withCall(callID, func(ac *activeCall) error { return ac.call.AcceptVideo() })
}

func (c *Client) SetCallVideoEnabled(callID string, enabled bool) error {
	return c.withCall(callID, func(ac *activeCall) error { return ac.call.SetVideoEnabled(enabled) })
}

func (c *Client) SetCallVideoOrientation(callID string, quarterTurns int64) error {
	return c.withCall(callID, func(ac *activeCall) error { return ac.call.SetVideoOrientation(int(quarterTurns)) })
}

// PushCallVideoFrame sends one Annex-B H.264 access unit. Errors are expected until the peer
// has acknowledged the video transition, so they are reported as false instead of thrown.
func (c *Client) PushCallVideoFrame(callID string, accessUnit []byte, durationMs int64) bool {
	ac, ok := c.loadCall(callID)
	if !ok {
		return false
	}
	return ac.call.SendVideoWithDuration(accessUnit, time.Duration(durationMs)*time.Millisecond) == nil
}

// ---------------------------------------------------------------- reactions + participants

func (c *Client) SendCallReaction(callID string, emoji string) error {
	return c.withCall(callID, func(ac *activeCall) error { return ac.call.SendReaction(emoji) })
}

func (c *Client) AddCallParticipant(callID string, jid string) error {
	if _, err := parseJID(jid); err != nil {
		return err
	}
	return c.withCall(callID, func(ac *activeCall) error {
		ctx, cancel := c.operationContext(25 * time.Second)
		defer cancel()
		return ac.call.AddParticipant(ctx, jid)
	})
}

// ---------------------------------------------------------------- audio

func (c *Client) PushCallAudioFrame(callID string, pcm []byte) {
	ac, ok := c.loadCall(callID)
	if !ok || ac.source.Load() == nil {
		return
	}
	ac.source.Load().PushFrame(pcm16ToFloat32(pcm))
}

func (c *Client) loadCall(callID string) (*activeCall, bool) {
	v, ok := c.calls.Load(callID)
	if !ok {
		return nil, false
	}
	return v.(*activeCall), true
}

func (c *Client) CallAudioDropCount(callID string) int64 {
	if ac, ok := c.loadCall(callID); ok {
		return ac.audioDrops.Load()
	}
	return 0
}

func (c *Client) withCall(callID string, operation func(*activeCall) error) error {
	if err := c.requireLogin(); err != nil {
		return err
	}
	ac, ok := c.loadCall(callID)
	if !ok {
		return ErrUnknownCall
	}
	return stableError(operation(ac))
}

func phaseString(p meowcaller.CallPhase) string {
	switch p {
	case meowcaller.CallPhaseIdle:
		return "idle"
	case meowcaller.CallPhaseCalling:
		return "calling"
	case meowcaller.CallPhaseRinging:
		return "ringing"
	case meowcaller.CallPhaseConnecting:
		return "connecting"
	case meowcaller.CallPhaseActive:
		return "active"
	case meowcaller.CallPhaseEnded:
		return "ended"
	case meowcaller.CallPhaseWaitingRoom:
		return "waiting"
	default:
		return "unknown"
	}
}

func pcm16ToFloat32(buf []byte) []float32 {
	out := make([]float32, len(buf)/2)
	for i := range out {
		out[i] = float32(int16(binary.LittleEndian.Uint16(buf[i*2:]))) / 32768
	}
	return out
}

type kotlinAudioSink struct {
	call *activeCall
}

func (s *kotlinAudioSink) WriteFrame(frame []float32) error {
	s.call.sendAudio(frame)
	return nil
}
func (s *kotlinAudioSink) Close() error { return nil }

type kotlinAudioSource struct {
	callID string
	inbox  chan []float32
	closed chan struct{}
}

func newKotlinAudioSource(callID string) *kotlinAudioSource {
	return &kotlinAudioSource{callID: callID, inbox: make(chan []float32, 4), closed: make(chan struct{})}
}

func (s *kotlinAudioSource) PushFrame(frame []float32) {
	select {
	case s.inbox <- frame:
	default:
	}
}

func (s *kotlinAudioSource) ReadFrame() ([]float32, error) {
	select {
	case frame := <-s.inbox:
		return frame, nil
	case <-s.closed:
		return nil, errCallClosed
	}
}

func (s *kotlinAudioSource) Close() error {
	select {
	case <-s.closed:
	default:
		close(s.closed)
	}
	return nil
}

var errCallClosed = errors.New("call audio source closed")

// callLogWriter passes the call library's log lines to the engine log, so the media and relay steps
// show up in logcat next to the signaling. The library never logs keys or audio.
type callLogWriter struct{ c *Client }

func (w callLogWriter) Write(p []byte) (int, error) {
	w.c.log.Warnf("call lib: %s", strings.TrimSpace(string(p)))
	return len(p), nil
}
