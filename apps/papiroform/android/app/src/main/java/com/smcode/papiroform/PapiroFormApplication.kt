package com.smcode.papiroform

import android.app.Application
import android.content.ComponentCallbacks2
import com.smcode.papiroform.engine.Engine
import com.smcode.papiroform.ui.AppAppearance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

class PapiroFormApplication : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The engine, loaded once per process on a background thread and shared by the activities. */
    val engine: Deferred<Result<Engine>> by lazy { scope.async { runCatching { Engine.open() } } }

    override fun onCreate() {
        super.onCreate()
        // theme + app language before any activity inflates
        AppAppearance.applyStored(getSharedPreferences(AppAppearance.PREFS, MODE_PRIVATE))
        initText(this)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN && engine.isCompleted) {
            engine.getCompleted().getOrNull()?.trimMemory()
        }
    }
}
