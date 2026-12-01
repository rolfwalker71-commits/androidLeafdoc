package ch.rolfwalker.leafdoc.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import ch.rolfwalker.leafdoc.LeafdocApp
import ch.rolfwalker.leafdoc.app.AppModel
import ch.rolfwalker.leafdoc.app.DeepLink
import ch.rolfwalker.leafdoc.core.Lang
import ch.rolfwalker.leafdoc.core.Prefs
import ch.rolfwalker.leafdoc.ui.screens.IntroView
import ch.rolfwalker.leafdoc.ui.screens.LockView
import ch.rolfwalker.leafdoc.ui.screens.OnboardingView
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        LeafdocApp.ensureInit(this)
        Lang.update(this)
        enableEdgeToEdge()
        handle(intent)
        setContent {
            LeafdocTheme {
                val rev = Prefs.revision
                // Formats apply everywhere: rebuild when they change (like `.id(...)` on iOS).
                key(Prefs.string("dateOrder"), Prefs.string("timeFormat")) {
                    Box(Modifier.fillMaxSize().background(Tok.background)) {
                        val s = AppModel.session
                        when {
                            s != null -> key(s.account.id) { CompositionLocalProvider(LocalSession provides s) { MainView() } }
                            !AppModel.introSeen && rev >= 0 -> IntroView { AppModel.introSeen = true }
                            else -> OnboardingView()
                        }
                        if (AppModel.locked) LockView()
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        AppModel.pickUpPendingLink()
        val s = AppModel.session ?: return
        if (s.sync.settings.syncOnForeground) lifecycleScope.launch { s.sync.sync() }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) AppModel.lockIfNeeded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    /** leafdoc://… from links, notifications, app shortcuts and widgets. */
    private fun handle(intent: Intent?) {
        DeepLink.parse(intent?.data)?.let { AppModel.route(it) }
    }
}
