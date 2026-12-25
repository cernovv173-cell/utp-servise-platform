package ru.utp.webuchet

import android.app.Application
import androidx.lifecycle.ProcessLifecycleOwner
import ru.utp.webuchet.data.AppLockController
import ru.utp.webuchet.data.LocalDatabase

class WebUchetApplication : Application() {
    lateinit var appLock: AppLockController
        private set

    @Volatile
    private var cachedDatabase: LocalDatabase? = null

    fun localDatabase(): LocalDatabase = synchronized(this) {
        cachedDatabase ?: LocalDatabase(applicationContext).also { cachedDatabase = it }
    }

    override fun onCreate() {
        super.onCreate()
        appLock = AppLockController(this)
        // ProcessLifecycleOwner ignores configuration changes but notices when the whole app is backgrounded.
        ProcessLifecycleOwner.get().lifecycle.addObserver(appLock)
    }
}
