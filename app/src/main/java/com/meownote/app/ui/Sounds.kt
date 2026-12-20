package com.meownote.app.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.meownote.app.R

/** 目印をつける・外すときの効果音。システムの音量に従う（マナーモードでは鳴らない） */
class Sounds(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()
    private val fold = pool.load(context.applicationContext, R.raw.ear_fold, 1)
    private val unfold = pool.load(context.applicationContext, R.raw.ear_unfold, 1)

    fun earFold() = pool.play(fold, 1f, 1f, 1, 0, 1f)
    fun earUnfold() = pool.play(unfold, 1f, 1f, 1, 0, 1f)
    fun release() = pool.release()
}
