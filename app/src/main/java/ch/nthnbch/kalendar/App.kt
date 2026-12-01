package ch.nthnbch.kalendar

import android.app.Application
import ch.nthnbch.kalendar.data.Alarms
import ch.nthnbch.kalendar.data.Replies
import ch.nthnbch.kalendar.data.Repository
import ch.nthnbch.kalendar.data.Settings
import ch.nthnbch.kalendar.data.SyncWorker
import ch.nthnbch.kalendar.data.Updater

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Settings.applyTheme(this)
        Settings.loadWeek(this)
        Alarms.createChannel(this)
        Replies.createChannel(this)
        Updater.createChannel(this)
        Updater.schedule(this)
        publishShortcuts()
        if (Repository.get(this).account.value != null) SyncWorker.schedule(this)
    }

    /** Long-press on the app icon: add an event, or search. */
    private fun publishShortcuts() {
        fun shortcut(id: String, label: Int, icon: Int, intent: android.content.Intent) =
            androidx.core.content.pm.ShortcutInfoCompat.Builder(this, id)
                .setShortLabel(getString(label))
                .setIcon(androidx.core.graphics.drawable.IconCompat.createWithResource(this, icon))
                .setIntent(intent)
                .build()
        runCatching {
            androidx.core.content.pm.ShortcutManagerCompat.setDynamicShortcuts(
                this,
                listOf(
                    shortcut("new", R.string.shortcut_new, R.drawable.ic_add, ch.nthnbch.kalendar.ui.Links.newQuick(this)),
                    shortcut("search", R.string.shortcut_search, R.drawable.ic_search, ch.nthnbch.kalendar.ui.Links.search(this)),
                ),
            )
        }
    }
}
