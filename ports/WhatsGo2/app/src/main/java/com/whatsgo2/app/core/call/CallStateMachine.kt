package com.whatsgo2.app.core.call

/** Call identity and stage decisions. Android effects are performed by [CallManager]. */
internal object CallStateMachine {
    sealed interface Action {
        data object Accept : Action
        data object Reject : Action
        data class Hangup(val noAnswer: Boolean = false) : Action
        data object ToggleMute : Action
    }

    sealed interface Effect {
        data object Activate : Effect
        data object Reconnecting : Effect
        data object StopNoAnswerTimer : Effect
        data class Finish(val stage: CallStage, val reason: String) : Effect
        data object MissedIncoming : Effect
        data object Answer : Effect
        data object Reject : Effect
        data object Hangup : Effect
        data class SetMuted(val muted: Boolean) : Effect
    }

    data class Transition(val state: CallUiState, val effects: List<Effect> = emptyList())

    fun action(state: CallUiState, action: Action): Transition? {
        if (state.isTerminal) return null
        return when (action) {
            Action.Accept -> if (state.stage == CallStage.INCOMING && state.callId != null)
                Transition(state.copy(stage = CallStage.CONNECTING, needsMicPermission = false), listOf(Effect.Answer))
            else null
            Action.Reject -> if (state.stage == CallStage.INCOMING)
                Transition(state, listOf(Effect.Reject, Effect.Finish(CallStage.ENDED, "rejected_locally")))
            else null
            is Action.Hangup -> Transition(state, listOf(
                Effect.Hangup,
                Effect.Finish(if (action.noAnswer) CallStage.NO_ANSWER else CallStage.ENDED, "local_hangup")
            ))
            Action.ToggleMute -> Transition(state.copy(muted = !state.muted), listOf(Effect.SetMuted(!state.muted)))
        }
    }

    fun phase(state: CallUiState, id: String, phase: String): Transition? {
        if (state.callId != id || state.isTerminal) return null
        return when (phase) {
            "active" -> Transition(state, listOf(Effect.Activate))
            "calling", "ringing" -> if (state.direction == CallDirection.OUTGOING &&
                (state.stage in setOf(CallStage.CALLING, CallStage.RINGING) ||
                    (phase == "ringing" && state.stage == CallStage.CONNECTING))) {
                Transition(state.copy(stage = if (phase == "ringing") CallStage.RINGING else CallStage.CALLING))
            } else Transition(state)
            "connecting" -> when {
                state.stage == CallStage.ACTIVE -> Transition(state, listOf(Effect.Reconnecting))
                state.direction == CallDirection.OUTGOING || state.stage == CallStage.CONNECTING ->
                    Transition(state.copy(stage = CallStage.CONNECTING), listOf(Effect.StopNoAnswerTimer))
                else -> Transition(state)
            }
            else -> Transition(state)
        }
    }

    fun ended(state: CallUiState, id: String, reason: String): Transition? {
        if (state.callId != id || state.isTerminal) return null
        if (state.direction == CallDirection.INCOMING && state.stage == CallStage.INCOMING) {
            return Transition(state, listOf(Effect.MissedIncoming, Effect.Finish(CallStage.ENDED, reason)))
        }
        val r = reason.lowercase()
        fun has(vararg words: String) = words.any(r::contains)
        val unanswered = state.direction == CallDirection.OUTGOING &&
            state.stage in setOf(CallStage.CALLING, CallStage.RINGING)
        val stage = when {
            has("busy") -> CallStage.BUSY
            has("reject", "declin", "denied") ->
                if (state.direction == CallDirection.OUTGOING) CallStage.DECLINED else CallStage.ENDED
            has("timeout", "timed_out", "no_answer", "noanswer", "unanswer", "not_answered", "missed") ->
                if (unanswered) CallStage.NO_ANSWER else CallStage.ENDED
            has("error", "fail") && state.stage != CallStage.ACTIVE -> CallStage.FAILED
            unanswered -> CallStage.NO_ANSWER
            else -> CallStage.ENDED
        }
        return Transition(state, listOf(Effect.Finish(stage, reason)))
    }
}
