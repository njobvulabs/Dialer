package com.whatsgo.app.core.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallStateMachineTest {
    private fun state(id: String = "call-2", stage: CallStage = CallStage.CALLING) = CallUiState(
        callId = id, peerJid = "peer@s.whatsapp.net", displayName = "Peer", avatarPath = null,
        direction = CallDirection.OUTGOING, isVideo = false, stage = stage
    )

    @Test fun staleEndCannotFinishNewCall() {
        assertNull(CallStateMachine.ended(state(), "call-1", "hangup"))
        assertNull(CallStateMachine.phase(state(), "call-1", "active"))
    }

    @Test fun phaseProducesExplicitEffect() {
        val ringing = CallStateMachine.phase(state(), "call-2", "ringing")!!
        assertEquals(CallStage.RINGING, ringing.state.stage)
        assertEquals(emptyList<CallStateMachine.Effect>(), ringing.effects)
        assertEquals(listOf(CallStateMachine.Effect.Activate),
            CallStateMachine.phase(ringing.state, "call-2", "active")!!.effects)
    }

    @Test fun unansweredCallMapsReason() {
        val result = CallStateMachine.ended(state(), "call-2", "remote_timeout")!!
        assertEquals(listOf(CallStateMachine.Effect.Finish(CallStage.NO_ANSWER, "remote_timeout")), result.effects)
    }

    @Test fun incomingMissedCallEmitsNotificationEffect() {
        val incoming = state(stage = CallStage.INCOMING).copy(direction = CallDirection.INCOMING)
        assertEquals(listOf(
            CallStateMachine.Effect.MissedIncoming,
            CallStateMachine.Effect.Finish(CallStage.ENDED, "remote_hangup")
        ), CallStateMachine.ended(incoming, "call-2", "remote_hangup")!!.effects)
    }

    @Test fun actionsProduceStateAndEffects() {
        val incoming = state(stage = CallStage.INCOMING).copy(direction = CallDirection.INCOMING)
        val accepted = CallStateMachine.action(incoming, CallStateMachine.Action.Accept)!!
        assertEquals(CallStage.CONNECTING, accepted.state.stage)
        assertEquals(listOf(CallStateMachine.Effect.Answer), accepted.effects)

        val muted = CallStateMachine.action(accepted.state, CallStateMachine.Action.ToggleMute)!!
        assertEquals(true, muted.state.muted)
        assertEquals(listOf(CallStateMachine.Effect.SetMuted(true)), muted.effects)
        assertNull(CallStateMachine.action(state(stage = CallStage.ENDED), CallStateMachine.Action.Hangup()))
    }
}
