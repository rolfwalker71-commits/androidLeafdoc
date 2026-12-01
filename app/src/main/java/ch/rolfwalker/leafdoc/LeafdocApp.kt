package ch.rolfwalker.leafdoc

import android.app.Application
import android.content.Context
import ch.rolfwalker.leafdoc.app.AppModel
import ch.rolfwalker.leafdoc.core.AppFormat
import ch.rolfwalker.leafdoc.core.Lang
import ch.rolfwalker.leafdoc.core.Prefs
import ch.rolfwalker.leafdoc.sync.BackgroundSync
import ch.rolfwalker.leafdoc.sync.InboxNotifier
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class LeafdocApp : Application() {
    override fun onCreate() {
        super.onCreate()
        ensureInit(this)
    }

    companion object {
        @Volatile private var initialised = false

        /** Idempotent – widgets and workers may run before any activity. Must run on the main thread. */
        fun ensureInit(ctx: Context) {
            if (initialised) return
            synchronized(this) {
                if (initialised) return
                val app = ctx.applicationContext
                Prefs.init(app)
                Lang.update(app)
                AppFormat.appContext = app
                PDFBoxResourceLoader.init(app)
                InboxNotifier.createChannel(app)
                AppModel.init(app)
                BackgroundSync.schedule(app)
                initialised = true
            }
        }
    }
}
