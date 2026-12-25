package com.whatsgo2.app.core

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where [PendingReceipts] keeps its list between runs. */
interface PendingReceiptsStore {
    fun load(): Set<String>
    fun save(lines: Set<String>)
}

class PreferencesReceiptsStore(private val prefs: SharedPreferences) : PendingReceiptsStore {
    override fun load(): Set<String> = prefs.getStringSet(KEY, emptySet()).orEmpty().toSet()
    override fun save(lines: Set<String>) = prefs.edit().putStringSet(KEY, lines).apply()
    private companion object { const val KEY = "pending_read_receipts" }
}

/**
 * Messages and statuses that were read while read receipts were off, so the sender has not been told.
 * They stay listed until the receipt is sent, so a button (or a reply) can send them later.
 * A [scope] is a chat address, or "status:" and a sender's address for their statuses.
 */
class PendingReceipts(private val store: PendingReceiptsStore) {
    data class Entry(val id: String, val sender: String)

    private val lock = Any()
    private val byScope = LinkedHashMap<String, MutableList<Entry>>()
    private val _counts = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** How many are waiting, by scope. */
    val counts: StateFlow<Map<String, Int>> = _counts.asStateFlow()

    init {
        store.load().forEach { line ->
            val parts = line.split('\t')
            if (parts.size == 3) byScope.getOrPut(parts[0]) { ArrayList() }.add(Entry(parts[1], parts[2]))
        }
        publish()
    }

    fun add(scope: String, entries: List<Entry>) {
        if (entries.isEmpty()) return
        synchronized(lock) {
            val list = byScope.getOrPut(scope) { ArrayList() }
            entries.filter { e -> list.none { it.id == e.id } }.forEach(list::add)
            // a long silent chat keeps only the newest ones
            while (list.size > MAX_PER_SCOPE) list.removeAt(0)
            persist()
        }
    }

    fun entries(scope: String): List<Entry> = synchronized(lock) { byScope[scope].orEmpty().toList() }

    fun remove(scope: String, ids: Set<String>) {
        synchronized(lock) {
            val list = byScope[scope] ?: return
            list.removeAll { it.id in ids }
            if (list.isEmpty()) byScope.remove(scope)
            persist()
        }
    }

    private fun persist() {
        store.save(byScope.flatMap { (scope, list) -> list.map { "$scope\t${it.id}\t${it.sender}" } }.toSet())
        publish()
    }

    private fun publish() {
        _counts.value = byScope.mapValues { it.value.size }
    }

    companion object {
        const val MAX_PER_SCOPE = 500
        fun statusScope(senderJid: String) = "status:$senderJid"
    }
}

/** Whether replying in a chat sends the read receipts held back while read receipts were off. */
const val RECEIPTS_ON_REPLY_KEY = "receipts_on_reply"

/** Whether playing a received voice note tells its sender. Off: it is told when you reply to that note. */
const val PLAYED_RECEIPTS_KEY = "send_played_receipts"

/** Where the voice notes played while [PLAYED_RECEIPTS_KEY] was off wait, among the pending receipts. */
fun playedScope(chatJid: String) = "played:$chatJid"

/** Statuses are watched without telling their posters; a button sends the view when you choose. */
const val ANONYMOUS_STATUS_KEY = "anonymous_status_view"
