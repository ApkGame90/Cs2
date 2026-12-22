package com.example.game.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.game.weapons.WeaponSoundProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural 3D positional FPS audio engine generating crisp, distinct weapon acoustics,
 * headshot dinks, bomb beeps, reloads, footsteps, and explosions with zero missing audio assets.
 */
class AudioEngine {
    private val sampleRate = 22050
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val clips = mutableMapOf<String, ShortArray>()

    @Volatile
    var masterVolume: Float = 0.85f
    @Volatile
    var sfxVolume: Float = 0.9f

    init {
        scope.launch {
            prebuildClips()
        }
    }

    private fun prebuildClips() {
        clips["pistol_light"] = synthShot(0.14f, 180f, 90f, 0.55f, 0.7f)
        clips["pistol_silenced"] = synthShot(0.09f, 240f, 140f, 0.22f, 0.28f)
        clips["pistol_heavy"] = synthShot(0.28f, 140f, 46f, 0.92f, 1.0f)
        clips["smg_fast"] = synthShot(0.09f, 220f, 110f, 0.45f, 0.55f)
        clips["smg_silenced"] = synthShot(0.07f, 260f, 160f, 0.18f, 0.22f)
        clips["rifle_ak"] = synthShot(0.19f, 155f, 54f, 0.85f, 0.88f)
        clips["rifle_m4"] = synthShot(0.16f, 195f, 74f, 0.70f, 0.75f)
        clips["rifle_silenced"] = synthShot(0.11f, 220f, 110f, 0.28f, 0.34f)
        clips["sniper_awp"] = synthShot(0.48f, 98f, 28f, 1.0f, 1.0f)
        clips["sniper_light"] = synthShot(0.26f, 130f, 44f, 0.82f, 0.85f)
        clips["shotgun"] = synthShot(0.32f, 108f, 34f, 0.98f, 0.95f)
        clips["mg_heavy"] = synthShot(0.18f, 140f, 52f, 0.88f, 0.88f)
        clips["taser"] = synthBeep(0.18f, 1400f, 0.6f, buzz = true)
        clips["knife"] = synthNoiseBurst(0.11f, 0.45f)
        clips["reload"] = synthReload()
        clips["footstep"] = synthNoiseBurst(0.055f, 0.22f, lowpass = true)
        clips["hitmarker"] = synthBeep(0.045f, 1280f, 0.55f)
        clips["headshot"] = synthBeep(0.12f, 2150f, 0.78f, chime = true)
        clips["bomb_beep"] = synthBeep(0.09f, 2900f, 0.65f)
        clips["bomb_plant"] = synthBeep(0.24f, 920f, 0.62f)
        clips["bomb_defuse"] = synthBeep(0.35f, 1520f, 0.65f, chime = true)
        clips["explosion"] = synthShot(0.85f, 68f, 18f, 1.0f, 1.0f)
        clips["grenade_throw"] = synthNoiseBurst(0.12f, 0.30f)
        clips["buy"] = synthBeep(0.08f, 880f, 0.38f, chime = true)
    }

    fun playWeaponShot(profile: WeaponSoundProfile, distance: Float = 0f, pan: Float = 0f) {
        val key = when (profile) {
            WeaponSoundProfile.PISTOL_LIGHT -> "pistol_light"
            WeaponSoundProfile.PISTOL_SILENCED -> "pistol_silenced"
            WeaponSoundProfile.PISTOL_HEAVY -> "pistol_heavy"
            WeaponSoundProfile.SMG_FAST -> "smg_fast"
            WeaponSoundProfile.SMG_SILENCED -> "smg_silenced"
            WeaponSoundProfile.RIFLE_AK -> "rifle_ak"
            WeaponSoundProfile.RIFLE_M4 -> "rifle_m4"
            WeaponSoundProfile.RIFLE_SILENCED -> "rifle_silenced"
            WeaponSoundProfile.SNIPER_AWP -> "sniper_awp"
            WeaponSoundProfile.SNIPER_LIGHT -> "sniper_light"
            WeaponSoundProfile.SHOTGUN_PUMP, WeaponSoundProfile.SHOTGUN_AUTO -> "shotgun"
            WeaponSoundProfile.MG_HEAVY -> "mg_heavy"
            WeaponSoundProfile.TASER -> "taser"
            WeaponSoundProfile.KNIFE_SLASH -> "knife"
            WeaponSoundProfile.GRENADE_THROW -> "grenade_throw"
            WeaponSoundProfile.C4_BEEP -> "bomb_beep"
        }
        val atten = (1f / (1f + distance * 0.06f)).coerceIn(0f, 1f)
        if (atten > 0.04f) play(key, atten, pan)
    }

    fun playEvent(key: String, distance: Float = 0f, pan: Float = 0f, volumeMult: Float = 1f) {
        val atten = (1f / (1f + distance * 0.055f)).coerceIn(0f, 1f) * volumeMult
        if (atten > 0.03f) play(key, atten, pan)
    }

    private fun play(key: String, gain: Float, pan: Float) {
        val vol = (masterVolume * sfxVolume * gain).coerceIn(0f, 1f)
        if (vol < 0.02f) return
        val pcm = clips[key] ?: return

        scope.launch {
            runCatching {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                val clampedPan = pan.coerceIn(-1f, 1f)
                val left = vol * ((1f - clampedPan) * 0.5f + 0.5f).coerceIn(0f, 1f)
                val right = vol * ((1f + clampedPan) * 0.5f + 0.5f).coerceIn(0f, 1f)
                track.setStereoVolume(left, right)
                track.play()
                val durMs = (pcm.size * 1000L / sampleRate) + 40L
                kotlinx.coroutines.delay(durMs)
                track.stop()
                track.release()
            }
        }
    }

    private fun synthShot(dur: Float, fStart: Float, fEnd: Float, noiseAmt: Float, punch: Float): ShortArray {
        val n = (dur * sampleRate).toInt()
        val out = ShortArray(n)
        val rng = Random(fStart.toInt())
        var phase = 0.0
        var lastNoise = 0f
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val env = exp(-t * (6.2f / (dur + 0.08f))).toFloat()
            val freq = fStart + (fEnd - fStart) * (t * 0.8f)
            phase += 2.0 * PI * freq / sampleRate
            val body = sin(phase).toFloat() * punch * exp(-t * 9.5f).toFloat()
            val rawNoise = (rng.nextFloat() * 2f - 1f)
            lastNoise = lastNoise * 0.35f + rawNoise * 0.65f
            val crack = if (t < 0.04f) rawNoise * 0.9f else lastNoise * noiseAmt
            val sample = (body * 0.65f + crack * 0.85f) * env
            out[i] = (sample.coerceIn(-1f, 1f) * 28000f).toInt().toShort()
        }
        return out
    }

    private fun synthBeep(dur: Float, freq: Float, amp: Float, chime: Boolean = false, buzz: Boolean = false): ShortArray {
        val n = (dur * sampleRate).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val env = if (t < 0.05f) t / 0.05f else exp(-(t - 0.05f) * if (chime) 5.5f else 2.6f).toFloat()
            val w1 = sin(2.0 * PI * freq * i / sampleRate).toFloat()
            val w2 = if (chime) sin(2.0 * PI * freq * 1.5 * i / sampleRate).toFloat() * 0.45f else 0f
            val w3 = if (buzz) (if (w1 > 0f) 0.5f else -0.5f) else 0f
            val s = (w1 + w2 + w3) * amp * env
            out[i] = (s.coerceIn(-1f, 1f) * 24000f).toInt().toShort()
        }
        return out
    }

    private fun synthNoiseBurst(dur: Float, amp: Float, lowpass: Boolean = false): ShortArray {
        val n = (dur * sampleRate).toInt()
        val out = ShortArray(n)
        val rng = Random(17)
        var prev = 0f
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val env = sin(t * PI.toFloat())
            var v = rng.nextFloat() * 2f - 1f
            if (lowpass) {
                prev = prev * 0.82f + v * 0.18f
                v = prev
            }
            out[i] = (v * env * amp * 26000f).toInt().toShort()
        }
        return out
    }

    private fun synthReload(): ShortArray {
        val n = (0.28f * sampleRate).toInt()
        val out = ShortArray(n)
        val rng = Random(91)
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val click1 = if (t in 0.05f..0.12f) exp(-(t - 0.05f) * 45f).toFloat() else 0f
            val click2 = if (t in 0.62f..0.74f) exp(-(t - 0.62f) * 40f).toFloat() else 0f
            val s = (rng.nextFloat() * 2f - 1f) * (click1 + click2) * 0.7f
            out[i] = (s.coerceIn(-1f, 1f) * 22000f).toInt().toShort()
        }
        return out
    }
}
