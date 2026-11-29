package app.mooncat.launcher

import android.app.Application
import app.mooncat.launcher.data.AppsRepository
import app.mooncat.launcher.data.ContactsSource
import app.mooncat.launcher.data.FileIndex
import app.mooncat.launcher.data.IconLoader
import app.mooncat.launcher.data.IconPacks
import app.mooncat.launcher.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class MoonCatApp : Application() {

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var store: Store
        private set
    lateinit var apps: AppsRepository
        private set
    lateinit var icons: IconLoader
        private set
    lateinit var iconPacks: IconPacks
        private set
    lateinit var contacts: ContactsSource
        private set
    lateinit var files: FileIndex
        private set

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        apps = AppsRepository(this, scope)
        iconPacks = IconPacks(this)
        icons = IconLoader(this, iconPacks)
        contacts = ContactsSource(this)
        files = FileIndex(this, scope)
        if (store.settings.value.searchFiles) files.rebuild(store.fileRoots.value)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND) icons.clear()
    }
}
