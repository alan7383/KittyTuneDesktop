package com.alananasss.kittytune.ui.player

import com.alananasss.kittytune.audio.beat.LiveSpectrum
import com.alananasss.kittytune.data.local.ReliefLook
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

// How the Relief map hears the music. Ported from ii-p3drovfx (GPL-3.0, github.com/P3DROVFX/ii-p3drovfx,
// apps/music/nowplaying: ReliefHits.js and ReliefMap.qml) with the same constants.

/**
 * What the map answers to: bass hits that are really there, and the few bright hits that stand out (sticks, a rim
 * shot, a clap before the drop). It hears the spectrum as it is ([LiveSpectrum.levels]), 60 frames a second: in
 * [LiveSpectrum.bands] each band is measured against itself, so the faint bottom of a guitar looks as full as a kick.
 */
internal class ReliefHits {
    class Taken(val hits: List<Float>, val growing: Float, val brights: List<Float>)

    private class Bass(var force: Float, var peak: Float) { var age = 0 }
    private class Bright(var jump: Float, var alone: Float) { var age = 0; var shown = false }

    private val lows = ArrayDeque<Float>()
    private val thuds = ArrayDeque<Float>()
    private val highs = ArrayDeque<Float>()
    private var heard = 0
    /** The whole sound, slowly. */
    private var loud = 0f
    /** The strongest of the last half minute or so. */
    private var lowTop = 0f
    private var thudTop = 0f
    private var held = 0
    private var sinceBass = 99
    private var bass: Bass? = null
    /** The lowest the bass got since the last hit. */
    private var lowSince = 9f
    private var bright: Bright? = null
    private var sinceBright = 99
    private var sinceStick = 999
    private var row = 0
    private var hits = mutableListOf<Float>()
    private var growing = 0f
    private var brights = mutableListOf<Float>()

    fun hear(levels: FloatArray) {
        val n = levels.size
        if (n < 8) return
        val low = levels.mean(0, BASS_BANDS)
        val all = levels.mean(0, n)
        // Quick to learn at first: a second into the song it already knows how loud it is.
        heard++
        loud += (all - loud) * max(1f / heard, if (all > loud) 0.02f else 0.004f)
        lowTop = max(low, lowTop * 0.9995f)
        // The body of a kick, 80 to 260 Hz.
        hearBass(low, levels.mean(3, (n * 0.3f).roundToInt()))
        // 2.5 to 9 kHz, and all that is under it.
        val split = (n * 0.72f).roundToInt()
        hearBright(levels.mean(split, (n * 0.94f).roundToInt()), levels.mean(0, split))
    }

    private fun hearBass(low: Float, thud: Float) {
        // A song without bass is measured against the rest of its sound, and stays without hits.
        val full = max(max(lowTop, loud * 1.1f), 0.1f)
        val valley = min(lowSince, lows.minOrNull() ?: low)
        lows.keepLast(4, low)
        sinceBass++
        lowSince = min(lowSince + full * CREEP, low)
        val rise = (low - valley) / full
        val height = low / full
        val share = low / max(loud, 0.05f)
        bass?.let { hit ->
            hit.age++
            val force = forceOf(rise, height, share)
            if (low > hit.peak) {
                hit.peak = low
                if (hit.age <= 8 && force > hit.force) {
                    hit.force = force
                    growing = max(growing, force)
                }
            }
            if (hit.age > 8 || (hit.age > 5 && low < hit.peak * 0.86f)) {
                bass = null
                lowSince = low
            }
            sinceBass = 0
            return
        }
        // Kicks over a bass that has not let go for a while do not raise it: their body tells them.
        held = if (height > HELD) held + 1 else 0
        thudTop = max(thud, thudTop * 0.9995f)
        val knock = thuds.minOrNull()?.let { (thud - it) / max(thudTop, 0.1f) } ?: 0f
        thuds.keepLast(4, thud)
        val over = held > 50 && sinceBass > 8 && knock > THUD
        if ((rise < RISE || height < HEIGHT) && !over) return
        val force = forceOf(max(rise, if (over) knock * 0.6f else 0f), height, share)
        bass = Bass(force, low)
        growing = 0f
        hits += force
    }

    /**
     * 0.08 (a soft pluck of the bass) to 1 (a full 808): how far it rose, how near it is to the strongest bass of
     * the song, and how much of the whole sound it is.
     */
    private fun forceOf(rise: Float, height: Float, share: Float): Float {
        val x = 0.3f * min(1f, rise) + 0.3f * height + 0.4f * min(1f, share / 3.2f)
        val t = ((x - 0.28f) / 0.72f).coerceIn(0f, 1f)
        return 0.08f + 0.92f * t * t * (3f - 2f * t)
    }

    /**
     * Drumsticks: bright, sudden and with nothing under them. Four of them before a drop are 5 to 11 times as loud
     * up there as everything below; cymbals and voices rarely reach 4.
     */
    private fun hearBright(high: Float, body: Float) {
        val before = highs.minOrNull() ?: high
        highs.keepLast(3, high)
        val jump = (high - before) / max(loud, 0.14f)
        val alone = high / max(body, 0.02f)
        sinceBright++
        sinceStick++
        val current = bright
        if (current != null) {
            current.age++
            // Only while it rises: what rings on after a cymbal is alone too.
            if (jump >= current.jump) {
                current.jump = jump
                current.alone = max(current.alone, alone)
            }
        } else if (jump > 0.2f && sinceBright > 3) {
            bright = Bright(jump, alone)
        }
        val hit = bright ?: return
        if (!hit.shown) showStick(hit)
        if (hit.age > 6) {
            bright = null
            sinceBright = 0
        }
    }

    private fun showStick(hit: Bright) {
        val clear = hit.jump > JUMP && hit.alone > ALONE
        // Sticks come in rows, and the same one shows three times lower between two windows of the spectrum: after a
        // clear one, the next three in time count too.
        val next = row > 0 && sinceStick in 15..39 && hit.jump > 0.35f && hit.alone > 1.7f
        if (!clear && !next) return
        hit.shown = true
        if (sinceStick < 12) return
        row = if (clear) 3 else row - 1
        sinceStick = 0
        brights += if (clear) min(1f, 0.5f + hit.jump / 5f) else 0.7f
    }

    /** 0 when the song has no bass to speak of, 1 when it carries the sound. */
    fun depth(): Float {
        val d = min(1f, lowTop / max(loud * 1.1f, 0.1f))
        return d * d
    }

    /** What was heard since the last time: new bass hits, how far the last one has grown, bright hits. */
    fun take(): Taken = Taken(hits, growing, brights).also {
        hits = mutableListOf()
        growing = 0f
        brights = mutableListOf()
    }

    private companion object {
        const val RISE = 0.13f
        const val HEIGHT = 0.3f
        const val CREEP = 0.003f
        const val THUD = 0.28f
        const val HELD = 0.5f
        const val JUMP = 0.8f
        const val ALONE = 4.8f
    }
}

private fun ArrayDeque<Float>.keepLast(before: Int, value: Float) {
    while (size > before) removeFirst()
    addLast(value)
}

private fun FloatArray.mean(from: Int, to: Int): Float {
    if (to <= from) return 0f
    var sum = 0f
    for (i in from until to) sum += this[i]
    return sum / (to - from)
}

/** The bands that count as bass: up to about 130 Hz. */
private const val BASS_BANDS = 6

/** How loud one region of the sound jumps, 0 to 1, against its own running usual and strongest. */
private class RegionHit(private val floor: Float, private val learn: Float, private val forget: Float) {
    private var usual = 0f
    private var strongest = 0.16f
    private var raw = 0f

    fun hear(rise: Float) {
        usual += (rise - usual) * learn
        strongest = max(max(rise, strongest * forget), 0.16f)
        val from = usual * floor
        raw = max(raw, ((rise - from) / max(0.04f, strongest - from)).coerceIn(0f, 1f))
    }

    fun take(): Float = raw.also { raw = 0f }
}

/** Everything the map draws of a [ReliefMotion], at one moment. */
internal class ReliefPose {
    private val v = FloatArray(SIZE)
    val time get() = v[0]
    val hiTime get() = v[1]
    val pulse get() = v[2]
    val beat get() = v[3]
    val drive get() = v[4]
    val bassHold get() = v[5]
    val subPhase get() = v[6]
    val bassFlow get() = v[7]
    val radialFlow get() = v[8]
    val lowMid get() = v[9]
    val mid get() = v[10]
    val high get() = v[11]
    val centroid get() = v[12]
    val lowMidHit get() = v[13]
    val midHit get() = v[14]
    val highHit get() = v[15]
    val flux get() = v[16]
    val spin get() = v[17]
    fun phase(i: Int) = v[PHASES + i]
    fun zone(i: Int) = v[ZONES + i]
    fun swellRadius(i: Int) = v[RADIUS + i]
    fun swellHeight(i: Int) = v[HEIGHT + i]
    fun swellForce(i: Int) = v[FORCE + i]

    fun between(a: FloatArray, b: FloatArray, t: Float) {
        for (i in v.indices) {
            var to = b[i]
            // These go round: from the end of one turn to the start of the next is a small step on.
            if (to < a[i]) {
                if (i == 7) to += 5f else if (i == 6 || i in PHASES until ZONES) to += TAU
            }
            v[i] = a[i] + (to - a[i]) * t
        }
        for (i in 0 until 4) {
            // A new ring took this one's place: it grows where it starts, and does not slide back from the edge.
            if (b[RADIUS + i] >= a[RADIUS + i]) continue
            v[RADIUS + i] = b[RADIUS + i]
            v[FORCE + i] = b[FORCE + i]
            v[HEIGHT + i] = b[HEIGHT + i] * t
        }
    }

    companion object {
        const val PHASES = 18
        const val ZONES = 22
        const val RADIUS = 30
        const val HEIGHT = 34
        const val FORCE = 38
        const val SIZE = 42
    }
}

private const val TAU = (PI * 2).toFloat()

/**
 * Everything of the Relief map that moves with the music. [beat] is each bass hit, up at once and gone before the
 * next, and sends a swell out from the cover as big as the hit; [pulse] is the weight of the bass, slow. The
 * low-mids sway the land, the mids (voices, melody) swirl it, the highs shimmer in the corners, and the few bright
 * hits that stand out turn the four corners. Eight zones of the spectrum bend it each in its own way.
 *
 * [hear] about sixty times a second and [step] about thirty, which all its amounts are tuned to. The display may draw
 * more often than that: [show] gives the map any moment between the last two steps.
 */
internal class ReliefMotion {
    var level = 0f; private set
    var pulse = 0f; private set
    var beat = 0f; private set
    var lowMid = 0f; private set
    var mid = 0f; private set
    var high = 0f; private set
    var centroid = 0f; private set
    var lowMidHit = 0f; private set
    var midHit = 0f; private set
    var highHit = 0f; private set
    var flux = 0f; private set
    /** The pace of the song, 0 to 1: low in a slow ballad, so it stays serene, high in an energetic song. */
    var drive = 0f; private set
    /** A long held sub-bass, as opposed to a kick. */
    var bassHold = 0f; private set
    var subPhase = 0f; private set
    /** How far the lines have gone outwards, 0 to 5 (one line in five is thick, so it starts over unseen). */
    var bassFlow = 0f; private set
    /** How far the land has gone outwards; only ever grows. */
    var radialFlow = 0f; private set
    var time = 4.2f; private set
    var hiTime = 0f; private set
    /** Groove, melody, shimmer and drift. */
    val phases = FloatArray(4)
    val zones = FloatArray(8)
    val swellRadius = FloatArray(4)
    val swellHeight = FloatArray(4)
    val swellForce = FloatArray(4)
    /** How far the corners are turned, in radians. */
    var spin = 0f; private set

    /** The listener's own amounts; see [com.alananasss.kittytune.data.local.ReliefLook]. */
    var look = ReliefLook.DEFAULT

    /** What the map draws: the last step, or wherever [show] put it. */
    val pose = ReliefPose()
    private var before = FloatArray(ReliefPose.SIZE)
    private var after = FloatArray(ReliefPose.SIZE).also(::write)

    /** Puts [pose] between the step before the last (0) and the last one (1). */
    fun show(at: Float) = pose.between(before, after, at.coerceIn(0f, 1f))

    private fun write(to: FloatArray) {
        floatArrayOf(
            time, hiTime, pulse, beat, drive, bassHold, subPhase, bassFlow, radialFlow, lowMid, mid, high, centroid,
            lowMidHit, midHit, highHit, flux, spin,
        ).copyInto(to)
        phases.copyInto(to, ReliefPose.PHASES)
        zones.copyInto(to, ReliefPose.ZONES)
        swellRadius.copyInto(to, ReliefPose.RADIUS)
        swellHeight.copyInto(to, ReliefPose.HEIGHT)
        swellForce.copyInto(to, ReliefPose.FORCE)
    }

    private var spinAim = 0f
    private var holdSeconds = 0f
    private var slot = 3
    private var sinceSwell = 99
    private val hits = ReliefHits()
    private val lowMidJump = RegionHit(1.28f, 0.025f, 0.995f)
    private val midJump = RegionHit(1.30f, 0.025f, 0.995f)
    private val highJump = RegionHit(1.30f, 0.03f, 0.994f)
    private var rawFlux = 0f
    private var rawPunch = 0f
    private var previous: FloatArray? = null
    private var beforePrevious: FloatArray? = null

    /** False once the music has stopped and everything has come to rest: nothing is left to draw. */
    val settling: Boolean
        get() = pulse > REST || beat > REST || bassHold > REST || lowMid > REST || mid > REST || high > REST ||
            lowMidHit > REST || midHit > REST || highHit > REST || swellHeight.any { it > 0f } || spinAim != 0f

    fun hear(levels: FloatArray, bands: FloatArray) {
        hits.hear(levels)
        val n = bands.size
        val before = beforePrevious
        beforePrevious = previous
        previous = bands
        if (before == null || before.size != n) return
        val lowMidEnd = lowMidEnd(n)
        val midEnd = midEnd(n)
        var bassRise = 0f
        var lowMidRise = 0f
        var midRise = 0f
        var highRise = 0f
        for (i in 0 until n) {
            val rise = max(0f, bands[i] - before[i])
            when {
                i < BASS_BANDS -> bassRise += rise
                i < lowMidEnd -> lowMidRise += rise
                i < midEnd -> midRise += rise
                else -> highRise += rise
            }
        }
        val highs = max(1, n - midEnd)
        lowMidJump.hear(lowMidRise / max(1, lowMidEnd - BASS_BANDS))
        midJump.hear(midRise / max(1, midEnd - lowMidEnd))
        highJump.hear(highRise / highs)
        // How percussive it is, not how loud: low in a slow, reverberant song even when its mids are loud.
        rawPunch = max(
            rawPunch,
            0.55f * bassRise / BASS_BANDS + 0.30f * (lowMidRise + midRise) / max(1, midEnd - BASS_BANDS) + 0.15f * highRise / highs,
        )
        rawFlux = max(rawFlux, min(1f, (bassRise + lowMidRise + midRise + highRise) / n * 3.8f))
    }

    /** One drawing of the map, [dt] seconds after the last. [bands] is null when there is nothing to hear. */
    fun step(playing: Boolean, bands: FloatArray?, dt: Float) {
        val gain = look.reaction
        val heard = bands?.takeIf { playing } ?: FloatArray(0)
        val sound = if (gain == 1f) heard else FloatArray(heard.size) { min(1f, heard[it] * gain) }
        val n = sound.size
        val isHeard = n > BASS_BANDS
        val depth = hits.depth()
        // The bands are measured against themselves: without the depth a song with no bass had plenty.
        val sub = if (isHeard) min(1f, sound.mean(0, 4)) * depth else 0f
        val bass = if (isHeard) min(1f, sound.mean(0, BASS_BANDS)) * depth else 0f
        val lowMidNow = if (isHeard) min(1f, sound.mean(BASS_BANDS, lowMidEnd(n))) else 0f
        val midNow = if (isHeard) min(1f, sound.mean(lowMidEnd(n), midEnd(n))) else 0f
        val highNow = if (isHeard) min(1f, sound.mean(midEnd(n), n)) else 0f
        val total = sound.sum()
        var weighted = 0f
        for (i in 0 until n) weighted += sound[i] * i
        val centroidNow = if (total > 0.01f && n > 1) min(1f, weighted / (total * (n - 1))) else 0f
        val all = if (isHeard) min(1f, total / n) else 0f

        val got = hits.take()
        val hit = if (isHeard) min(1f, max(got.growing, got.hits.maxOrNull() ?: 0f) * gain) else 0f
        val lowMidJumped = min(1f, lowMidJump.take() * gain).takeIf { isHeard } ?: 0f
        val midJumped = min(1f, midJump.take() * gain).takeIf { isHeard } ?: 0f
        val highJumped = min(1f, highJump.take() * gain).takeIf { isHeard } ?: 0f
        val fluxNow = min(1f, rawFlux * gain).takeIf { isHeard } ?: 0f
        val punch = rawPunch.takeIf { isHeard } ?: 0f
        rawFlux = 0f
        rawPunch = 0f

        drive = follow(drive, if (isHeard) ((punch - 0.035f) / 0.17f).coerceIn(0f, 1f) else 0f, 0.045f, 0.018f)
        val d = drive
        beat = if (hit > beat) beat + (hit - beat) * 0.75f else beat * 0.82f
        lowMidHit = jump(lowMidHit, lowMidJumped, 0.68f, 0.80f)
        midHit = jump(midHit, midJumped, 0.68f, 0.78f)
        highHit = jump(highHit, highJumped, 0.78f, 0.74f)
        level = follow(level, sqrt(all), 0.35f, 0.07f)
        pulse = follow(pulse, sqrt(bass), 0.35f, 0.07f)
        // Smoother in calm songs, so the mids breathe instead of jittering.
        lowMid = follow(lowMid, lowMidNow.pow(0.88f), 0.14f + 0.18f * d, 0.06f + 0.05f * d)
        mid = follow(mid, midNow.pow(1.08f), 0.14f + 0.20f * d, 0.06f + 0.06f * d)
        high = follow(high, highNow.pow(1.18f), 0.24f + 0.24f * d, 0.09f + 0.08f * d)
        centroid = follow(centroid, centroidNow, 0.12f, 0.06f)
        flux = follow(flux, fluxNow, 0.35f, 0.15f)
        stepZones(sound, playing, d)
        stepSwells(playing, isHeard && gain > 0f && got.hits.isNotEmpty(), hit)
        stepSpin(playing, if (isHeard && gain > 0f) got.brights else emptyList())

        val isHeld = if (playing) max(0f, (sub - 0.28f) / 0.52f) else 0f
        holdSeconds = if (isHeld > 0.06f) min(2.2f, holdSeconds + dt * (0.80f + 1.10f * isHeld)) else max(0f, holdSeconds - dt * 4.2f)
        if (playing) {
            bassHold = follow(bassHold, ((holdSeconds - 0.15f) / 0.45f).coerceIn(0f, 1f) * min(1f, sub * 1.22f), 0.16f, 0.09f)
            flow(dt * look.speed)
        } else {
            rest()
        }
        before = after.also { after = before }
        write(after)
        show(1f)
    }

    /** What carries the land along while the music plays: hardly anything without bass, pouring out with it. */
    private fun flow(dt: Float) {
        val d = drive
        val strong = max(0f, (pulse - 0.38f) / 0.62f)
        subPhase = (subPhase + dt * (0.45f + 1.65f * bassHold + 0.40f * strong)) % TAU
        bassFlow = (bassFlow + dt * (2.4f * bassHold + 2.8f * beat + 0.35f * strong * strong)) % 5f
        radialFlow += dt * (0.015f + 0.92f * bassHold + 1.15f * beat + 0.22f * strong * strong + 0.04f * mid)
        time += dt * 0.08f * (1f + 3f * level + 14f * beat * beat + 1.2f * bassHold)
        hiTime += dt * (0.06f + (0.25f + 1.05f * d) * high + (0.35f + 1.35f * d) * highHit + 0.30f * flux * d)
        phases[0] = (phases[0] + dt * (0.12f + (0.35f + 1.45f * d) * lowMid + (0.3f + 1.2f * d) * lowMidHit + 0.75f * pulse * d)) % TAU
        phases[1] = (phases[1] + dt * (0.14f + (0.32f + 1.55f * d) * mid + (0.3f + 1.3f * d) * midHit + 0.45f * flux * d)) % TAU
        phases[2] = (phases[2] + dt * (0.22f + (0.65f + 3.6f * d) * high + (1.2f + 3.8f * d) * highHit + 0.85f * flux * d)) % TAU
        phases[3] = (phases[3] + dt * (0.05f + 0.25f * centroid * (0.35f + 0.65f * d) + 0.45f * flux * d + 0.16f * mid)) % TAU
    }

    /** The music stopped: everything settles within a second or so. */
    private fun rest() {
        fun Float.fade(by: Float) = (this * by).let { if (it < REST) 0f else it }
        bassHold = bassHold.fade(0.88f)
        pulse = pulse.fade(0.92f)
        lowMid = lowMid.fade(0.90f)
        mid = mid.fade(0.89f)
        high = high.fade(0.86f)
        centroid = centroid.fade(0.90f)
        flux = flux.fade(0.86f)
        drive = drive.fade(0.90f)
        beat = beat.fade(1f)
        lowMidHit = lowMidHit.fade(1f)
        midHit = midHit.fade(1f)
        highHit = highHit.fade(1f)
    }

    private fun stepZones(sound: FloatArray, playing: Boolean, d: Float) {
        val n = sound.size
        for (z in zones.indices) {
            if (!playing) {
                zones[z] = (zones[z] * 0.89f).let { if (it < REST) 0f else it }
                continue
            }
            val now = min(1f, sound.mean(z * n / 8, (z + 1) * n / 8))
            val bend = if (z < 4) 0.88f else if (z < 6) 1.12f else 1.08f
            zones[z] = follow(zones[z], now.pow(bend), 0.14f + 0.18f * d + z * (0.018f + 0.02f * d), 0.05f + 0.04f * d + z * 0.012f)
        }
    }

    /**
     * A soft hit sends a low, thin ring that dies on the way; a hard one a tall and wide one that runs to the edges.
     * Four at once, so quick double kicks do not cancel each other.
     */
    private fun stepSwells(playing: Boolean, fresh: Boolean, hit: Float) {
        for (i in 0 until 4) {
            swellRadius[i] += 0.1f * (0.85f + 0.75f * swellForce[i])
            swellHeight[i] *= if (playing) 0.935f + 0.04f * swellForce[i] else 0.88f
            if (swellHeight[i] < 0.01f) swellHeight[i] = 0f
        }
        sinceSwell++
        val height = 0.2f + 1.1f * hit.pow(1.2f)
        if (fresh && sinceSwell >= 2) {
            sinceSwell = 0
            slot = (slot + 1) % 4
            swellRadius[slot] = 0.72f
            swellHeight[slot] = height
            swellForce[slot] = hit
        } else if (hit > swellForce[slot] && sinceSwell < 6) {
            // Still rising when it was sent.
            swellHeight[slot] = max(swellHeight[slot], height)
            swellForce[slot] = hit
        }
    }

    /**
     * Each stick hit turns the rim of the page around its centre, once one way and once the other. It glides there
     * and stays; left alone it drifts back, too slowly to be seen as a pull.
     */
    private fun stepSpin(playing: Boolean, brights: List<Float>) {
        for (force in brights) spinAim = (if (spinAim > 0f) -1f else 1f) * 0.18f * look.spin * (0.5f + 0.5f * force)
        spin += (spinAim - spin) * 0.24f
        spinAim *= if (playing) 0.985f else 0.9f
        if (abs(spinAim) < 0.002f && abs(spin) < 0.002f) {
            spinAim = 0f
            spin = 0f
        }
    }

    private companion object {
        const val REST = 0.004f

        fun lowMidEnd(n: Int) = (n * 0.41f).roundToInt().coerceIn(min(BASS_BANDS + 1, n), n)
        fun midEnd(n: Int) = (n * 0.69f).roundToInt().coerceIn(min(lowMidEnd(n) + 1, n), n)
        fun follow(from: Float, to: Float, up: Float, down: Float) = from + (to - from) * if (to > from) up else down
        fun jump(from: Float, to: Float, up: Float, decay: Float) = if (to > from) from + (to - from) * up else from * decay
    }
}
