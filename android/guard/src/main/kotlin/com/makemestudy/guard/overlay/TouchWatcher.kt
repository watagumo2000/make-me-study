package com.makemestudy.guard.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.content.getSystemService

/**
 * 画面が触られたことだけを知らせる、見えない1ピクセルの窓（寝落ちの確認に使う）。
 *
 * FLAG_WATCH_OUTSIDE_TOUCH をつけた窓には、窓の外が触られたときにも合図（ACTION_OUTSIDE）が届く。
 * ほかのアプリの操作はそのまま通り、触った場所や内容は Android が隠すので、こちらにはわからない。
 * ユーザー補助のイベント（クリックやスクロール）を使う方法もあるが、ゲームや動画アプリでは届かないことが多い。
 */
internal class TouchWatcher(context: Context, private val onTouch: () -> Unit) {
    private val windowManager = checkNotNull(context.getSystemService<WindowManager>())

    // 触られたことを受け取るだけで、押せるものではないので performClick は要らない
    @SuppressLint("ClickableViewAccessibility")
    private val view = View(context).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE || event.actionMasked == MotionEvent.ACTION_DOWN) {
                onTouch()
            }
            false
        }
    }

    fun start() {
        windowManager.addView(view, layoutParams())
    }

    fun stop() {
        if (view.isAttachedToWindow) windowManager.removeView(view)
    }

    private fun layoutParams() = WindowManager.LayoutParams(
        1,
        1,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        title = "make-me-study touch watcher"
    }
}
