package com.diy.homeview

import android.service.dreams.DreamService
import android.view.WindowManager
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * HomeView as Android "Screen saver" (Settings > Display > Screen saver, "while charging"): this is how the phone
 * starts HomeView by itself when it is put on a charger. It shows the same UI as the app
 * ([HomeViewRoot]), starting with the charging hello. Swipe up from the bottom of the face to leave; unplugging ends it.
 *
 * Compose needs a lifecycle, a saved-state registry, a view-model store and a back-press dispatcher on the view tree.
 * An activity provides them; a DreamService does not, so this class is all four. (Without the dispatcher the screens'
 * back handlers crashed the screen saver the moment it started, 2026-12-07.) The lifecycle is STARTED only while dreaming, so
 * Spotify polling, the Buds reader and the calendar watcher stop the moment the screen saver stops.
 */
class HomeViewDream : DreamService(), LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner, OnBackPressedDispatcherOwner {

    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    /** Never sent a back press: the screen saver has no back button (the system's back simply ends it). */
    override val onBackPressedDispatcher = OnBackPressedDispatcher()

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = true
        isFullscreen = true
        isScreenBright = true
        val host = object : HomeViewHost {
            override val isDream = true
            override fun setBrightness(value: Float) {
                val w = window ?: return
                if (w.attributes.screenBrightness != value) w.attributes = w.attributes.apply { screenBrightness = value }
            }
            override fun setKeepScreenOn(on: Boolean) = Unit
            override fun exit() = finish()
        }
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@HomeViewDream)
            setViewTreeSavedStateRegistryOwner(this@HomeViewDream)
            setViewTreeViewModelStoreOwner(this@HomeViewDream)
            setViewTreeOnBackPressedDispatcherOwner(this@HomeViewDream)
            setContent { HomeViewRoot(host) }
        }
        setContentView(view)
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    override fun onDreamingStopped() {
        registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        if (registry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        viewModelStore.clear()
        super.onDetachedFromWindow()
    }
}
