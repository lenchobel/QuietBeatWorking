package io.github.lenchobel.beatveil.android

import android.os.Handler
import io.github.lenchobel.beatveil.core.Scheduler

/** Runs delayed work on the main thread, one pending task per tag. */
class HandlerScheduler(private val handler: Handler) : Scheduler {
    private val pending = HashMap<String, Runnable>()

    override fun postDelayed(tag: String, delayMs: Long, block: () -> Unit) {
        cancel(tag)
        val task = Runnable {
            pending.remove(tag)
            block()
        }
        pending[tag] = task
        handler.postDelayed(task, delayMs)
    }

    override fun cancel(tag: String) {
        pending.remove(tag)?.let { handler.removeCallbacks(it) }
    }
}
