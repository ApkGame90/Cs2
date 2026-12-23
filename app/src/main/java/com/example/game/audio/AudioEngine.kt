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
        clips["rifle_ak"] = synthAkShot()
        clips["rifle_m4"] = synthM4Shot()
        clips["rifle_silenced"] = synthShot(0.11f, 220f, 110f, 0.28f, 0.34f)
        clips["sniper_awp"] = synthAwpShot()
        clips["sniper_light"] = synthShot(0.26f, 130f, 44f, 0.82f, 0.85f)
        clips["shotgun"] = synthShot(0.32f, 108f, 34f, 0.98f, 0.95f)
        clips["mg_heavy"] = synthShot(0.18f, 140f, 52f, 0.88f, 0.88f)
        clips["taser"] = synthBeep(0.18f, 1400f, 0.6f, buzz = true)
        clips["knife"] = synthNoiseBurst(0.11f, 0.45f)
        clips["reload"] = synthReload()
        clips["reload_ak"] = synthRifleReload(heavy = true, boltDelay = 0.70f, duration = 1.05f)
        clips["reload_m4"] = synthRifleReload(heavy = false, boltDelay = 0.76f, duration = 1.0f)
        clips["reload_awp"] = synthAwpReload()
        clips["draw_ak"] = synthMetalSlide(0.22f, 920f, 0.48f)
        clips["draw_m4"] = synthMetalSlide(0.18f, 1450f, 0.38f)
        clips["draw_awp"] = synthMetalSlide(0.28f, 680f, 0.56f)
        clips["awp_bolt"] = synthAwpBoltCycle()
        clips["inspect"] = synthMetalSlide(0.10f, 1850f, 0.20f)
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

    private fun synthAkShot(): ShortArray {
        val dur = 0.24f
        val n = (dur * sampleRate).toInt()
        val out = ShortArray(n)
        val rng = Random(762)
        var phase = 0.0
        var last = 0f
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val env = exp(-t * 14f).toFloat()
            val freq = 165f - t * 112f
            phase += 2.0 * PI * freq / sampleRate
            // Heavy 7.62 low-mid bark + supersonic crack + bolt clack at t=0.16
            val thump = sin(phase).toFloat() * exp(-t * 11f).toFloat() * 0.85f
            val raw = rng.nextFloat() * 2f - 1f
            last = last * 0.28f + raw * 0.72f
            val crack = if (t < 0.06f) raw * 0.95f else last * 0.82f
            val bolt = if (t in 0.14f..0.21f) {
                sin(2.0 * PI * 1480.0 * i / sampleRate).toFloat() * exp(-(t - 0.14f) * 70f).toFloat() * 0.32f
            } else 0f
            val echo = if (t > 0.38f) last * exp(-(t - 0.38f) * 4.5f).toFloat() * 0.24f else 0f
            val s = (thump * 0.72f + crack * 0.78f) * env + bolt + echo
            out[i] = (s.coerceIn(-1f, 1f) * 29000f).toInt().toShort()
        }
        return out
    }

    private fun synthM4Shot(): ShortArray {
        val dur = 0.20f
        val n = (dur * sampleRate).toInt()
        val out = ShortArray(n)
        val rng = Random(556)
        var phase = 0.0
        var last = 0f
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val env = exp(-t * 16f).toFloat()
            val freq = 220f - t * 135f
            phase += 2.0 * PI * freq / sampleRate
            // Crisp 5.56 punch + high-frequency buffer spring twang
            val thump = sin(phase).toFloat() * exp(-t * 13f).toFloat() * 0.68f
            val raw = rng.nextFloat() * 2f - 1f
            last = last * 0.18f + raw * 0.82f
            val snap = if (t < 0.05f) raw * 1.0f else last * 0.72f
            val ring = sin(2.0 * PI * 2180.0 * i / sampleRate).toFloat() * exp(-t * 28f).toFloat() * 0.10f
            val tail = if (t > 0.30f) last * exp(-(t - 0.30f) * 5.2f).toFloat() * 0.18f else 0f
            val s = (thump * 0.62f + snap * 0.80f) * env + ring + tail
            out[i] = (s.coerceIn(-1f, 1f) * 27500f).toInt().toShort()
        }
        return out
    }

    private fun synthAwpShot(): ShortArray {
        val dur = 0.72f
        val n = (dur * sampleRate).toInt()
        val out = ShortArray(n)
        val rng = Random(338)
        var phase = 0.0
        var subPhase = 0.0
        var last = 0f
        for (i in 0 until n) {
            val t = i.toFloat() / n
            // Iconic .338 Lapua chest-thump cannon + rolling desert canyon echo
            val env = exp(-t * 5.8f).toFloat()
            val freq = 108f - t * 76f
            phase += 2.0 * PI * freq.coerceAtLeast(24f) / sampleRate
            subPhase += 2.0 * PI * 42.0 / sampleRate
            val punch = sin(phase).toFloat() * exp(-t * 8.5f).toFloat() * 0.95f
            val sub = sin(subPhase).toFloat() * exp(-t * 6.5f).toFloat() * 0.55f
            val raw = rng.nextFloat() * 2f - 1f
            last = last * 0.42f + raw * 0.58f
            val crack = if (t < 0.025f) raw * 1.1f else last * 0.92f
            val echo = if (t > 0.22f) last * exp(-(t - 0.22f) * 3.1f).toFloat() * 0.34f else 0f
            val s = (punch + sub + crack * 0.88f) * env + echo
            out[i] = (s.coerceIn(-1f, 1f) * 30500f).toInt().toShort()
        }
        return out
    }

    private fun synthRifleReload(heavy: Boolean, boltDelay: Float, duration: Float): ShortArray {
        val n = (duration * sampleRate).toInt()
        val out = ShortArray(n)
        val rng = Random(if (heavy) 47 else 44)
        val tone1 = if (heavy) 720.0 else 1080.0
        val tone2 = if (heavy) 980.0 else 1420.0
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val noise = rng.nextFloat() * 2f - 1f
            var s = 0f
            // Mag out click
            if (t in 0.08f..0.16f) {
                val e = exp(-(t - 0.08f) * 42f).toFloat()
                s += (noise * 0.55f + sin(2.0 * PI * tone1 * i / sampleRate).toFloat() * 0.45f) * e * 0.65f
            }
            // Mag rock-in / slap
            if (t in 0.42f..0.52f) {
                val e = exp(-(t - 0.42f) * 36f).toFloat()
                s += (noise * 0.48f + sin(2.0 * PI * tone2 * i / sampleRate).toFloat() * 0.52f) * e * 0.78f
            }
            // Charging handle rack back + forward snap
            if (t in boltDelay..(boltDelay + 0.14f)) {
                val bt = t - boltDelay
                val e1 = exp(-bt * 40f).toFloat()
                val e2 = if (bt > 0.07f) exp(-(bt - 0.07f) * 48f).toFloat() else 0f
                s += (noise * 0.50f + sin(2.0 * PI * (tone2 * 1.15) * i / sampleRate).toFloat() * 0.45f) * (e1 + e2 * 0.9f) * 0.72f
            }
            out[i] = (s.coerceIn(-1f, 1f) * 24000f).toInt().toShort()
        }
        return out
    }

    private fun synthAwpReload(): ShortArray {
        val n = (1.35f * sampleRate).toInt()
        val out = ShortArray(n)
        val rng = Random(339)
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val noise = rng.nextFloat() * 2f - 1f
            var s = 0f
            // Heavy box mag release & pull
            if (t in 0.08f..0.18f) {
                val e = exp(-(t - 0.08f) * 32f).toFloat()
                s += (noise * 0.55f + sin(2.0 * PI * 540.0 * i / sampleRate).toFloat() * 0.45f) * e * 0.75f
            }
            // New mag seat thud
            if (t in 0.46f..0.56f) {
                val e = exp(-(t - 0.46f) * 28f).toFloat()
                s += (noise * 0.5f + sin(2.0 * PI * 680.0 * i / sampleRate).toFloat() * 0.55f) * e * 0.85f
            }
            // Bolt pull back & push lock
            if (t in 0.72f..0.95f) {
                val bt = t - 0.72f
                val e1 = exp(-bt * 35f).toFloat()
                val e2 = if (bt > 0.11f) exp(-(bt - 0.11f) * 38f).toFloat() else 0f
                s += (noise * 0.52f + sin(2.0 * PI * 1180.0 * i / sampleRate).toFloat() * 0.48f) * (e1 + e2) * 0.68f
            }
            out[i] = (s.coerceIn(-1f, 1f) * 25000f).toInt().toShort()
        }
        return out
    }

    private fun synthAwpBoltCycle(): ShortArray {
        val n = (0.58f * sampleRate).toInt()
        val out = ShortArray(n)
        val rng = Random(340)
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val noise = rng.nextFloat() * 2f - 1f
            var s = 0f
            // Lift handle
            if (t in 0.02f..0.14f) {
                s += (noise * 0.42f + sin(2.0 * PI * 1240.0 * i / sampleRate).toFloat() * 0.55f) * exp(-(t - 0.02f) * 38f).toFloat() * 0.62f
            }
            // Pull bolt back (shell eject clink)
            if (t in 0.20f..0.38f) {
                s += (noise * 0.58f + sin(2.0 * PI * 920.0 * i / sampleRate).toFloat() * 0.40f) * exp(-(t - 0.20f) * 28f).toFloat() * 0.70f
            }
            // Push forward & lock down
            if (t in 0.55f..0.76f) {
                s += (noise * 0.48f + sin(2.0 * PI * 1580.0 * i / sampleRate).toFloat() * 0.50f) * exp(-(t - 0.55f) * 30f).toFloat() * 0.72f
            }
            out[i] = (s.coerceIn(-1f, 1f) * 24000f).toInt().toShort()
        }
        return out
    }

    private fun synthMetalSlide(dur: Float, freq: Float, amp: Float): ShortArray {
        val n = (dur * sampleRate).toInt()
        val out = ShortArray(n)
        val rng = Random(freq.toInt())
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val env = sin(t * PI.toFloat()) * exp(-t * 2.2f).toFloat()
            val noise = rng.nextFloat() * 2f - 1f
            val click = sin(2.0 * PI * freq * (1.0 - t * 0.25) * i / sampleRate).toFloat() * 0.42f
            val s = (noise * 0.58f + click) * env * amp
            out[i] = (s.coerceIn(-1f, 1f) * 22000f).toInt().toShort()
        }
        return out
    }
}
