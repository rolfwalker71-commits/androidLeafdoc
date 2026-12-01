package ch.rolfwalker.leafdoc.ui.screens

import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ch.rolfwalker.leafdoc.api.userText
import ch.rolfwalker.leafdoc.app.AppModel
import ch.rolfwalker.leafdoc.core.L
import ch.rolfwalker.leafdoc.ui.Tok
import kotlinx.coroutines.launch

/** Introduction with illustrations. Shown on first start before signing in, can be opened again under «Mehr». */
@Composable
fun IntroView(finishTitle: String = L("Los geht's"), onFinish: () -> Unit) {
    data class Page(val kind: IllustrationKind, val title: String, val text: String)
    val pages = listOf(
        Page(IllustrationKind.WELCOME, L("Dein Paperless-ngx-Archiv, immer dabei"), L("Lesen, ordnen und ergänzen. Leafdoc bringt dein eigenes Dokumentenarchiv auf iPhone und iPad.")),
        Page(IllustrationKind.OFFLINE, L("Auch ohne Netz"), L("Halte alle oder nur wichtige Dokumente offline. Änderungen im Zug oder im Flugzeug werden gesammelt und später automatisch gesendet.")),
        Page(IllustrationKind.SCAN, L("Scannen und teilen"), L("Scanne Belege mit der Kamera oder sende PDFs und Fotos aus Mail, Fotos und Safari über das Teilen-Menü direkt ins Archiv.")),
        Page(IllustrationKind.SUGGEST, L("Vorschläge direkt auf dem Gerät"), L("Apple Intelligence liest Titel, Absender, Betrag und Frist aus dem Text. Alles bleibt auf deinem Gerät, nichts wird gesendet.")),
        Page(IllustrationKind.SHORTCUTS, L("Siri, Spotlight und Kurzbefehle"), L("Finde Dokumente in der Spotlight-Suche, öffne die Inbox per Siri oder verkette Aktionen mit anderen Diensten über Kurzbefehle.")),
        Page(IllustrationKind.CONNECT, L("Mit deinem Server verbinden"), L("Du brauchst einen eigenen Paperless-ngx-Server. Zum Ausprobieren gibt es einen Demo-Modus mit Beispieldokumenten.")),
    )
    val state = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    val last = state.currentPage == pages.lastIndex
    Column(Modifier.fillMaxSize().background(Tok.background).systemBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp)) {
            if (!last) TextButton(onClick = onFinish, modifier = Modifier.align(Alignment.CenterEnd)) { Text(L("Überspringen"), color = Tok.secondary) }
        }
        HorizontalPager(state, Modifier.weight(1f)) { i ->
            val p = pages[i]
            Column(Modifier.fillMaxSize().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Illustration(p.kind, 260.dp)
                Spacer(Modifier.height(22.dp))
                Text(p.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 460.dp))
                Spacer(Modifier.height(10.dp))
                Text(p.text, color = Tok.secondary, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 460.dp))
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val c = pages[state.currentPage].kind.hue.color
                pages.indices.forEach { i ->
                    Box(Modifier.animateContentSize().width(if (i == state.currentPage) 22.dp else 8.dp).height(8.dp).clip(CircleShape)
                        .background(if (i == state.currentPage) c else Tok.secondary.copy(alpha = 0.3f)))
                }
            }
            Button(onClick = { if (last) onFinish() else scope.launch { state.animateScrollToPage(state.currentPage + 1) } }, Modifier.widthIn(max = 420.dp).fillMaxWidth().height(50.dp)) {
                Text(if (last) finishTitle else L("Weiter"), fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Sign in to a Paperless-ngx server (or start the demo). */
@Composable
fun OnboardingView(onClose: (() -> Unit)? = null) {
    var url by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var useToken by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize().background(Tok.background).systemBarsPadding().imePadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(Modifier.padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Illustration(IllustrationKind.CONNECT, 170.dp)
                Text("Leafdoc", fontSize = 34.sp, fontWeight = FontWeight.Bold)
                Text(L("Dein Paperless-ngx-Archiv, auch offline."), color = Tok.secondary)
            }
            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(url, { url = it }, label = { Text(L("Server-Adresse (z. B. paperless.example.ch)")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false), modifier = Modifier.fillMaxWidth())
                if (useToken) OutlinedTextField(token, { token = it }, label = { Text(L("API-Token")) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), modifier = Modifier.fillMaxWidth())
                else {
                    OutlinedTextField(username, { username = it }, label = { Text(L("Benutzername")) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(password, { password = it }, label = { Text(L("Passwort")) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), modifier = Modifier.fillMaxWidth())
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(L("Mit API-Token anmelden"), fontSize = 15.sp, modifier = Modifier.weight(1f)); Switch(useToken, { useToken = it })
                }
                error?.let { Text(it, color = Tok.red, fontSize = 13.sp) }
                Button(
                    onClick = {
                        busy = true; error = null
                        scope.launch {
                            try { AppModel.addLive(url, username, password, if (useToken) token else null); onClose?.invoke() } catch (e: Exception) { error = e.userText }
                            busy = false
                        }
                    },
                    enabled = !busy && url.isNotBlank() && (if (useToken) token.isNotBlank() else username.isNotBlank()),
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(18.dp), color = androidx.compose.ui.graphics.Color.White, strokeWidth = 2.dp)
                    Text("  " + L("Verbinden"), fontWeight = FontWeight.Bold)
                }
            }
            Column(Modifier.widthIn(max = 480.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HorizontalDivider(color = Tok.separator)
                TextButton(onClick = { AppModel.startDemo(); onClose?.invoke() }) {
                    Icon(Icons.Filled.PlayCircle, null); Text(" " + L("Demo ausprobieren"))
                }
                Text(L("Mit Beispieldaten, ganz ohne Server."), fontSize = 13.sp, color = Tok.secondary)
            }
        }
        if (onClose != null) IconButton(onClick = onClose, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) { Icon(Icons.Filled.Close, L("Abbrechen")) }
    }
}

/** App lock (Face ID on iOS): fingerprint, face or the device PIN. */
@Composable
fun LockView() {
    val ctx = LocalContext.current
    fun unlock() {
        val activity = ctx as? ComponentActivity ?: return
        val builder = BiometricPrompt.Builder(activity).setTitle(L("Dokumente entsperren"))
        if (Build.VERSION.SDK_INT >= 30) builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        else @Suppress("DEPRECATION") builder.setDeviceCredentialAllowed(true)
        val prompt = runCatching { builder.build() }.getOrNull() ?: run { AppModel.unlocked(); return }
        prompt.authenticate(CancellationSignal(), activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) { AppModel.unlocked() }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                // No lock screen set up on the device: nothing to protect with
                if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_DEVICE_CREDENTIAL || errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT) AppModel.unlocked()
            }
        })
    }
    LaunchedEffect(Unit) { unlock() }
    Column(Modifier.fillMaxSize().background(Tok.background), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Filled.Lock, null, tint = Tok.accent, modifier = Modifier.size(52.dp))
        Spacer(Modifier.height(18.dp))
        Text(L("Leafdoc ist gesperrt"), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(18.dp))
        Button(onClick = { unlock() }) { Text(L("Entsperren")) }
    }
}

