package io.github.lenchobel.beatveil.ui

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.lenchobel.beatveil.android.Permissions
import io.github.lenchobel.beatveil.core.Observable

/** Bridges BeatVeil's plain Observable into Compose state. */
@Composable
fun <T> Observable<T>.observeAsState(): State<T> {
    val source = this
    val state = remember(source) { mutableStateOf(source.value) }
    DisposableEffect(source) {
        state.value = source.value
        val stop = source.observe { state.value = it }
        onDispose { stop() }
    }
    return state
}

/** Permission state, re-read on start/resume (with a brief delayed re-check for OEM battery toggles). */
@Composable
fun rememberPermState(): State<Permissions.State> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(Permissions.read(context)) }
    val refresh = { state.value = Permissions.read(context) }
    val resumeTick = remember { mutableStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        refresh()
        resumeTick.value += 1
    }
    androidx.compose.runtime.LaunchedEffect(resumeTick.value) {
        if (resumeTick.value > 0) {
            kotlinx.coroutines.delay(450L)
            refresh()
        }
    }
    return state
}

/** True when the user switched system animations off. We then draw a still picture. */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

fun formatQuietTime(ms: Long): String {
    val totalSeconds = ms / 1000
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return when {
        h > 0 -> "${h}h ${m}m"
        m > 0 -> "${m}m ${s}s"
        else -> "${s}s"
    }
}
