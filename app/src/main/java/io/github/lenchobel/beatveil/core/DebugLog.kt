package io.github.lenchobel.beatveil.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The last 200 events, kept in memory only. Nothing is written to disk or sent anywhere. */
object DebugLog {
    const val MAX_ENTRIES = 200

    data class Entry(val timeMs: Long, val tag: String, val text: String, val id: Long = 0L)

    val entries = Observable<List<Entry>>(emptyList())

    private val lock = Any()
    private val buffer = ArrayDeque<Entry>()
    private var nextId = 0L

    fun add(tag: String, text: String) {
        synchronized(lock) {
            buffer.addLast(Entry(System.currentTimeMillis(), tag, text, ++nextId))
            while (buffer.size > MAX_ENTRIES) buffer.removeFirst()
            if (entries.hasObservers()) entries.set(buffer.toList())
        }
    }

    /** Publishes the current buffered entries to observers (call when opening the log UI). */
    fun sync() {
        val snapshot = synchronized(lock) { buffer.toList() }
        entries.set(snapshot)
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            entries.set(emptyList())
        }
    }

    /** Plain text for the Copy button. Newest entry last. */
    fun exportText(header: String): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val snapshot = synchronized(lock) { buffer.toList() }
        return buildString {
            appendLine(header.trimEnd())
            appendLine("---")
            for (e in snapshot) appendLine("${fmt.format(Date(e.timeMs))} [${e.tag}] ${e.text}")
        }
    }
}
