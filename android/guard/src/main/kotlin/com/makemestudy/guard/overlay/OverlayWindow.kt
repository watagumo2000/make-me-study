package com.makemestudy.guard.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.getSystemService
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * 他のアプリの上に重ねて、画面全体を覆う窓（中身は Compose）。
 *
 * ユーザー補助サービスだけが使える TYPE_ACCESSIBILITY_OVERLAY という種類の窓を使うので、
 * 「他のアプリの上に重ねて表示」の権限は要らない。
 */
internal class OverlayWindow(private val context: Context, private val content: @Composable () -> Unit) {
    private val windowManager = checkNotNull(context.getSystemService<WindowManager>())
    private var view: ComposeView? = null
    private var owner: OverlayLifecycleOwner? = null

    fun show() {
        if (view != null) return

        val lifecycleOwner = OverlayLifecycleOwner().also { it.start() }
        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setContent { content() }
        }
        windowManager.addView(composeView, layoutParams())
        view = composeView
        owner = lifecycleOwner
    }

    fun hide() {
        view?.let(windowManager::removeView)
        owner?.destroy()
        view = null
        owner = null
    }

    private fun layoutParams() = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        // フォーカスを取らない：下のアプリが「操作中のアプリ」のままになり、判定がぶれない。
        // 画面全体を覆うので、タッチはすべてこの窓が受け取る
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.OPAQUE,
    ).apply {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }
}
