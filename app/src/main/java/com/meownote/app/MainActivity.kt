package com.meownote.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import com.meownote.app.pin.ACTION_OPEN_NOTE
import com.meownote.app.pin.EXTRA_NOTE_ID
import com.meownote.app.ui.MainViewModel
import com.meownote.app.ui.MeowApp
import com.meownote.app.ui.MeowTheme
import com.meownote.app.widget.ACTION_NEW_NOTE

/** 起動アニメ（耳ぴょこ）の長さ。これより早く画面ができても、アニメが終わるまで起動画面を出しておく */
private const val SPLASH_ANIMATION_MS = 1100L

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            // ステータスバー・ナビゲーションバーのアイコン色を、端末ではなくアプリのテーマに合わせる
            val dark = when (vm.settings.theme) {
                "1" -> false
                "2" -> true
                else -> isSystemInDarkTheme()
            }
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            MeowTheme(vm.settings.theme, vm.settings.dynamicColor) {
                MeowApp(vm)
            }
        }
        if (savedInstanceState == null) {
            holdSplashUntilAnimationEnds()
            handleIntent(intent)
        }

        // 起動画面はふわっと消す
        splashScreen.setOnExitAnimationListener { splashView ->
            splashView.animate()
                .alpha(0f)
                .setDuration(220)
                .withEndAction { splashView.remove() }
                .start()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** 通知・ホーム画面のショートカット・ウィジェットからメモを開く、ほかのアプリからの「共有」を新しいメモにする */
    private fun handleIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_OPEN_NOTE -> {
                val id = intent.getLongExtra(EXTRA_NOTE_ID, -1)
                if (id >= 0) vm.openNoteById(id)
            }
            ACTION_NEW_NOTE -> vm.startNewNote()
            Intent.ACTION_SEND -> {
                val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
                // 件名があり本文に含まれていなければ 1 行目にする（ページのタイトルと URL など）
                val body = if (subject.isNotBlank() && !text.contains(subject)) "$subject\n$text".trim() else text
                if (body.isNotBlank()) vm.receiveSharedText(body)
            }
        }
    }

    /** 最初の描画を待たせることで、起動画面のアニメを最後まで見せる（コールドスタートのときだけ効く） */
    private fun holdSplashUntilAnimationEnds() {
        val readyAt = Process.getStartUptimeMillis() + SPLASH_ANIMATION_MS
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (SystemClock.uptimeMillis() < readyAt) {
                    content.postInvalidateDelayed(16)
                    return false
                }
                content.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
    }
}
