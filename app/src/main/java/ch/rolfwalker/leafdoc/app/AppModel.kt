package ch.rolfwalker.leafdoc.app

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ch.rolfwalker.leafdoc.api.ApiError
import ch.rolfwalker.leafdoc.api.ApiJson
import ch.rolfwalker.leafdoc.api.DemoApi
import ch.rolfwalker.leafdoc.api.LiveApi
import ch.rolfwalker.leafdoc.api.PaperlessApi
import ch.rolfwalker.leafdoc.core.Prefs
import ch.rolfwalker.leafdoc.store.DashboardStore
import ch.rolfwalker.leafdoc.store.FileStore
import ch.rolfwalker.leafdoc.store.LibraryStore
import ch.rolfwalker.leafdoc.store.LocalDatabase
import ch.rolfwalker.leafdoc.sync.InboxNotifier
import ch.rolfwalker.leafdoc.sync.NetworkMonitor
import ch.rolfwalker.leafdoc.sync.SyncEngine
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
data class Account(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val serverUrl: String,
    val username: String,
    val isDemo: Boolean,
)

/** API tokens, encrypted with a key in the Android Keystore (Keychain on iOS). */
object SecureStore {
    private const val ALIAS = "leafdoc.tokens"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return gen.generateKey()
    }

    fun set(value: String, account: String) {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val data = c.iv + c.doFinal(value.toByteArray())
        Prefs.set("token.$account", Base64.encodeToString(data, Base64.NO_WRAP))
    }

    fun get(account: String): String? = runCatching {
        val data = Base64.decode(Prefs.string("token.$account") ?: return null, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12)) }
        String(c.doFinal(data, 12, data.size - 12))
    }.getOrNull()

    fun remove(account: String) = Prefs.remove("token.$account")
}

/** Everything that belongs to a signed-in account: API, database, files, sync. */
class Session(ctx: Context, val account: Account, network: NetworkMonitor) {
    val api: PaperlessApi
    val db: LocalDatabase
    val files: FileStore
    val library = LibraryStore()
    val sync: SyncEngine
    val dashboard: DashboardStore
    val isDemo: Boolean get() = account.isDemo

    companion object {
        fun directory(ctx: Context, a: Account) = File(ctx.filesDir, "Accounts/${a.id}")
    }

    init {
        val dir = directory(ctx, account)
        // The demo server lives in memory. So that local stock and "server" don't drift apart, the demo always starts fresh.
        if (account.isDemo) dir.deleteRecursively()
        dir.mkdirs()
        api = if (account.isDemo) DemoApi(ctx) else LiveApi(account.serverUrl, SecureStore.get(account.id))
        db = LocalDatabase(ctx, File(dir, "store.sqlite"))
        files = FileStore(dir)
        sync = SyncEngine(ctx, account.id, api, db, files, library, network)
        dashboard = DashboardStore(account.id)
    }

    fun close() { sync.close(); db.close() }
}

/** Targets that can be opened from outside: links `leafdoc://…`, notifications, app shortcuts, widgets. */
sealed class DeepLink {
    data class Document(val id: Int) : DeepLink()
    data object Inbox : DeepLink()
    data class Search(val query: String) : DeepLink()
    data object Scan : DeepLink()
    data object Dashboard : DeepLink()

    companion object {
        /** `leafdoc://document/123`, `leafdoc://inbox`, `leafdoc://search?q=Police`, `leafdoc://scan`, `leafdoc://dashboard` */
        fun parse(uri: Uri?): DeepLink? {
            if (uri?.scheme?.lowercase() != "leafdoc") return null
            return when (uri.host?.lowercase()) {
                "document", "dokument", "doc" -> uri.lastPathSegment?.toIntOrNull()?.let { Document(it) }
                "inbox" -> Inbox
                "search", "suche" -> Search(uri.getQueryParameter("q") ?: "")
                "scan" -> Scan
                "dashboard" -> Dashboard
                else -> null
            }
        }
    }
}

/** Global app state: accounts, active session, app lock. */
object AppModel {
    private lateinit var ctx: Context
    lateinit var network: NetworkMonitor
        private set

    var accounts by mutableStateOf<List<Account>>(emptyList()); private set
    var session by mutableStateOf<Session?>(null); private set
    var locked by mutableStateOf(false)
    /** Target from outside (link, notification, shortcut). The UI takes it and resets it. */
    var deepLink by mutableStateOf<DeepLink?>(null)
    var pendingSearch by mutableStateOf<String?>(null)
    private var pendingLink: DeepLink? = null

    var lockEnabled: Boolean
        get() = Prefs.bool("lockEnabled")
        set(v) = Prefs.set("lockEnabled", v)
    /** Introduction seen on first start */
    var introSeen: Boolean
        get() = Prefs.bool("introSeen") || Prefs.string("accounts") != null
        set(v) = Prefs.set("introSeen", v)

    fun init(context: Context) {
        ctx = context.applicationContext
        network = NetworkMonitor(ctx)
        accounts = Prefs.string("accounts")?.let { runCatching { ApiJson.decodeFromString(ListSerializer(Account.serializer()), it) }.getOrNull() } ?: emptyList()
        val current = Prefs.string("currentAccount")
        (accounts.firstOrNull { it.id == current } ?: accounts.firstOrNull())?.let { open(it) }
        locked = lockEnabled && session != null
    }

    private fun persist() {
        Prefs.set("accounts", ApiJson.encodeToString(ListSerializer(Account.serializer()), accounts))
        Prefs.set("currentAccount", session?.account?.id)
    }

    // ---- links ----

    fun route(link: DeepLink) {
        if (session == null || locked) { pendingLink = link; return }
        if (link is DeepLink.Search) pendingSearch = link.query
        deepLink = link
    }

    fun pickUpPendingLink() {
        val l = pendingLink ?: return
        if (session != null && !locked) { pendingLink = null; route(l) }
    }

    // ---- accounts ----

    fun startDemo() {
        val a = accounts.firstOrNull { it.isDemo } ?: Account(name = "Demo", serverUrl = "demo.paperless.example", username = "demo", isDemo = true)
        if (a !in accounts) accounts = accounts + a
        open(a)
        persist()
    }

    suspend fun addLive(urlString: String, username: String, password: String, token: String?) {
        val url = normalize(urlString)
        var tok = token?.trim().orEmpty()
        if (tok.isEmpty()) tok = LiveApi(url, null).login(username, password)
        LiveApi(url, tok).ping()
        val host = Uri.parse(url).host ?: urlString
        val acc = Account(name = host, serverUrl = url, username = username, isDemo = false)
        SecureStore.set(tok, acc.id)
        accounts = accounts + acc
        open(acc)
        persist()
    }

    fun switchTo(a: Account) { open(a); persist() }

    fun remove(a: Account) {
        accounts = accounts.filter { it.id != a.id }
        SecureStore.remove(a.id)
        if (session?.account?.id == a.id) { session?.close(); session = null }
        Session.directory(ctx, a).deleteRecursively()
        if (session == null) accounts.firstOrNull()?.let { open(it) }
        persist()
    }

    private fun open(a: Account) {
        session?.close()
        session = runCatching { Session(ctx, a, network) }.getOrNull()
        session?.let { s ->
            // First sync of an account: remember the inbox without reporting
            s.sync.scope.launch { s.sync.sync() }
        }
    }

    fun normalize(s: String): String {
        var t = s.trim()
        if (!t.contains("://")) t = "https://$t"
        t = t.trimEnd('/')
        if (Uri.parse(t).host.isNullOrEmpty()) throw ApiError.InvalidUrl()
        return t
    }

    // ---- lock ----

    fun lockIfNeeded() { if (lockEnabled && session != null) locked = true }
    fun unlocked() { locked = false; pickUpPendingLink() }

    /** Inbox state when notifications are switched on (no report for what is already there). */
    fun markInboxKnown() { session?.let { InboxNotifier.markKnown(it.library.inboxDocs, it.account.id) } }
}
