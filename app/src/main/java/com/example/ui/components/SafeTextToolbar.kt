package com.example.ui.components

import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus

/**
 * Provides a window-scoped [TextToolbar] that prevents duplicate or detached
 * [ActionMode.finish] calls from triggering Android's
 * `DecorView: Destroying unexpected ActionMode instance of TYPE_FLOATING` error.
 */
@Composable
fun ProvideSafeTextToolbar(content: @Composable () -> Unit) {
    val view = LocalView.current
    val safeTextToolbar = remember(view) { SafeAndroidTextToolbar(view) }

    DisposableEffect(view, safeTextToolbar) {
        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                safeTextToolbar.onWindowDetached()
            }
        }
        view.addOnAttachStateChangeListener(attachListener)
        onDispose {
            view.removeOnAttachStateChangeListener(attachListener)
            safeTextToolbar.hide()
        }
    }

    CompositionLocalProvider(LocalTextToolbar provides safeTextToolbar) {
        content()
    }
}

private class SafeAndroidTextToolbar(
    private val view: View
) : TextToolbar {

    companion object {
        private const val MENU_ID_COPY = 0
        private const val MENU_ID_PASTE = 1
        private const val MENU_ID_CUT = 2
        private const val MENU_ID_SELECT_ALL = 3
    }

    private var actionMode: ActionMode? = null
    private var contentRect: Rect = Rect.Zero
    private var onCopyRequested: (() -> Unit)? = null
    private var onPasteRequested: (() -> Unit)? = null
    private var onCutRequested: (() -> Unit)? = null
    private var onSelectAllRequested: (() -> Unit)? = null

    override var status: TextToolbarStatus = TextToolbarStatus.Hidden
        private set

    private val actionModeCallback = object : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
            populateMenu(menu)
            return true
        }

        override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
            populateMenu(menu)
            return true
        }

        override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
            val action = when (item.itemId) {
                MENU_ID_COPY -> onCopyRequested
                MENU_ID_PASTE -> onPasteRequested
                MENU_ID_CUT -> onCutRequested
                MENU_ID_SELECT_ALL -> onSelectAllRequested
                else -> return false
            }
            action?.invoke()
            // Only finish if the invoked action (e.g. hide()) did not already tear down this mode.
            if (actionMode === mode) {
                actionMode = null
                status = TextToolbarStatus.Hidden
                mode.finish()
            }
            return true
        }

        override fun onDestroyActionMode(mode: ActionMode) {
            if (actionMode === mode) {
                actionMode = null
                status = TextToolbarStatus.Hidden
            }
        }

        override fun onGetContentRect(mode: ActionMode, view: View?, outRect: android.graphics.Rect) {
            outRect.set(
                contentRect.left.toInt(),
                contentRect.top.toInt(),
                contentRect.right.toInt(),
                contentRect.bottom.toInt()
            )
        }
    }

    private fun populateMenu(menu: Menu) {
        menu.clear()
        onCopyRequested?.let {
            menu.add(Menu.NONE, MENU_ID_COPY, 0, android.R.string.copy)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        onPasteRequested?.let {
            menu.add(Menu.NONE, MENU_ID_PASTE, 1, android.R.string.paste)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        onCutRequested?.let {
            menu.add(Menu.NONE, MENU_ID_CUT, 2, android.R.string.cut)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        onSelectAllRequested?.let {
            menu.add(Menu.NONE, MENU_ID_SELECT_ALL, 3, android.R.string.selectAll)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
    }

    override fun showMenu(
        rect: Rect,
        onCopyRequested: (() -> Unit)?,
        onPasteRequested: (() -> Unit)?,
        onCutRequested: (() -> Unit)?,
        onSelectAllRequested: (() -> Unit)?
    ) {
        this.contentRect = rect
        this.onCopyRequested = onCopyRequested
        this.onPasteRequested = onPasteRequested
        this.onCutRequested = onCutRequested
        this.onSelectAllRequested = onSelectAllRequested

        if (!view.isAttachedToWindow) {
            onWindowDetached()
            return
        }

        val currentMode = actionMode
        if (currentMode == null) {
            status = TextToolbarStatus.Shown
            val startedMode = view.startActionMode(actionModeCallback, ActionMode.TYPE_FLOATING)
            actionMode = startedMode
            if (startedMode == null) {
                status = TextToolbarStatus.Hidden
            }
        } else {
            status = TextToolbarStatus.Shown
            currentMode.invalidate()
        }
    }

    override fun hide() {
        status = TextToolbarStatus.Hidden
        val modeToFinish = actionMode
        actionMode = null
        if (modeToFinish != null && view.isAttachedToWindow) {
            modeToFinish.finish()
        }
    }

    fun onWindowDetached() {
        status = TextToolbarStatus.Hidden
        actionMode = null
    }
}
