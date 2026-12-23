package com.tahaddi.aloqool.service

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.tahaddi.aloqool.R
import com.tahaddi.aloqool.data.local.SessionStore

class SoundEffectsManager(context: Context, private val session: SessionStore) {
    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val winId = soundPool.load(context, R.raw.sfx_win, 1)
    private val loseId = soundPool.load(context, R.raw.sfx_lose, 1)
    private val correctId = soundPool.load(context, R.raw.sfx_correct, 1)
    private val wrongId = soundPool.load(context, R.raw.sfx_wrong, 1)
    private val joinId = soundPool.load(context, R.raw.sfx_join, 1)
    private val tickId = soundPool.load(context, R.raw.sfx_tick, 1)

    fun playWin() = play(winId)
    fun playLose() = play(loseId)
    fun playCorrect() = play(correctId)
    fun playWrong() = play(wrongId)
    fun playJoin() = play(joinId)
    fun playTick() = play(tickId)

    private fun play(id: Int) {
        if (!session.soundEnabled) return
        soundPool.play(id, 0.85f, 0.85f, 1, 0, 1.0f)
    }

    fun release() {
        soundPool.release()
    }
}
