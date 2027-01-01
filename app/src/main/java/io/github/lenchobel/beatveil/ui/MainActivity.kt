package io.github.lenchobel.beatveil.ui

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.lenchobel.beatveil.android.Permissions
import io.github.lenchobel.beatveil.android.BeatVeil
import io.github.lenchobel.beatveil.ui.components.paperGrain
import io.github.lenchobel.beatveil.ui.screens.AboutScreen
import io.github.lenchobel.beatveil.ui.screens.AppsScreen
import io.github.lenchobel.beatveil.ui.screens.GuideScreen
import io.github.lenchobel.beatveil.ui.screens.HomeScreen
import io.github.lenchobel.beatveil.ui.screens.LabScreen
import io.github.lenchobel.beatveil.ui.screens.SettingsScreen
import io.github.lenchobel.beatveil.ui.screens.SetupScreen
import io.github.lenchobel.beatveil.ui.screens.WelcomeScreen
import io.github.lenchobel.beatveil.ui.theme.QB
import io.github.lenchobel.beatveil.ui.theme.BeatVeilTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
        )
        setContent { BeatVeilTheme { AppRoot() } }
    }
}

enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Filled.Home),
    Apps("Apps", Icons.AutoMirrored.Filled.List),
    Lab("Lab", Icons.Filled.Build),
    Settings("Settings", Icons.Filled.Settings),
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val joined by BeatVeil.settings.telegramJoined.observeAsState()
    if (!joined) {
        WelcomeScreen(
            onContinue = {
                BeatVeil.settings.setTelegramJoined(true)
                BeatVeil.syncAccess(context)
            },
        )
    } else {
        BeatVeilRoot()
    }
}

@Composable
private fun BeatVeilRoot() {
    val context = LocalContext.current
    val activity = remember(context) {
        var c: android.content.Context? = context
        while (c is android.content.ContextWrapper && c !is ComponentActivity) {
            c = c.baseContext
        }
        c as? ComponentActivity
    }
    val dev by BeatVeil.settings.devMode.observeAsState()
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var showSetup by rememberSaveable { mutableStateOf(!Permissions.hasListenerAccess(context)) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var showGuide by rememberSaveable { mutableStateOf(false) }
    var guideSection by rememberSaveable { mutableStateOf<Int?>(null) }

    // The Lab is a developer tool. Regular users never see it unless it is unlocked in About.
    LaunchedEffect(dev) { if (!dev && tab == Tab.Lab) tab = Tab.Home }

    // Sync permission & media session access on return from Settings or after an app update.
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        BeatVeil.syncAccess(context)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        BeatVeil.syncAccess(context)
    }

    val modeState = rememberHomeModeState()
    val pageMode by remember { derivedStateOf { if (tab == Tab.Home) modeState.value else null } }
    val page by animateColorAsState(pageColor(pageMode), tween(900), label = "page")
    val darkPage = isDarkPage(pageMode)
    val view = LocalView.current

    // Status bar icons must be readable on whatever color the page is.
    LaunchedEffect(darkPage, activity) {
        activity?.let {
            WindowCompat.getInsetsController(it.window, view).isAppearanceLightStatusBars = !darkPage
        }
    }

    BackHandler(enabled = showSetup || showAbout || showGuide) {
        when {
            showGuide -> showGuide = false
            showAbout -> showAbout = false
            else -> showSetup = false
        }
    }

    Box(Modifier.fillMaxSize().background(page).paperGrain()) {
        Scaffold(
            containerColor = Color.Transparent,
            bottomBar = {
                NavigationBar(
                    containerColor = QB.Paper,
                    tonalElevation = 0.dp,
                    modifier = Modifier.drawBehind {
                        drawLine(QB.Ink, Offset(0f, 1.5.dp.toPx()), Offset(size.width, 1.5.dp.toPx()), 3.dp.toPx())
                    },
                ) {
                    for (t in Tab.entries) {
                        if (t == Tab.Lab && !dev) continue
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = { Icon(t.icon, contentDescription = null) },
                            label = { Text(t.label) },
                            alwaysShowLabel = true,
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = QB.Ink,
                                selectedTextColor = QB.Ink,
                                unselectedIconColor = QB.InkSoft,
                                unselectedTextColor = QB.InkSoft,
                                indicatorColor = QB.Mustard,
                            ),
                        )
                    }
                }
            },
        ) { padding: PaddingValues ->
            Crossfade(targetState = tab, animationSpec = tween(250), label = "tab") { current ->
                when (current) {
                    Tab.Home -> HomeScreen(
                        padding,
                        modeState.value,
                        onOpenSetup = { showSetup = true },
                        onOpenGuide = { guideSection = null; showGuide = true },
                    )
                    Tab.Apps -> AppsScreen(padding)
                    Tab.Lab -> LabScreen(padding)
                    Tab.Settings -> SettingsScreen(
                        padding,
                        onOpenSetup = { showSetup = true },
                        onOpenGuide = { section -> guideSection = section; showGuide = true },
                        onOpenAbout = { showAbout = true },
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showSetup,
            enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 10 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 10 },
        ) {
            SetupScreen(
                onClose = { showSetup = false },
                onOpenGuide = { guideSection = null; showGuide = true },
            )
        }

        AnimatedVisibility(
            visible = showAbout,
            enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 10 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 10 },
        ) { AboutScreen(onClose = { showAbout = false }) }

        AnimatedVisibility(
            visible = showGuide,
            enter = fadeIn(tween(300)) + slideInVertically(tween(300)) { it / 10 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 10 },
        ) { GuideScreen(onClose = { showGuide = false }, initialSection = guideSection) }
    }
}
