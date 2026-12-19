package io.github.lenchobel.beatveil.core

import java.util.concurrent.CopyOnWriteArrayList

/** A tiny observable value. No Android, no coroutines, so it is easy to test. */
class Observable<T>(initial: T) {
    @Volatile
    var value: T = initial
        private set

    private val listeners = CopyOnWriteArrayList<(T) -> Unit>()

    fun set(newValue: T) {
        if (newValue == value) return
        value = newValue
        for (listener in listeners) listener(newValue)
    }

    fun update(change: (T) -> T) = set(change(value))

    fun hasObservers(): Boolean = listeners.isNotEmpty()

    /** Returns a function that stops observing. */
    fun observe(listener: (T) -> Unit): () -> Unit {
        listeners.add(listener)
        return { listeners.remove(listener); Unit }
    }
}
