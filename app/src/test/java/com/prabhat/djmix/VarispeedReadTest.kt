package com.prabhat.djmix

import com.prabhat.djmix.audio.Deck
import com.prabhat.djmix.audio.PcmTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.nio.ShortBuffer
import kotlin.random.Random

/**
 * The deck reads its track through a window that is filled in bulk. Whatever the window does, every output sample must
 * be exactly the 4-point Catmull-Rom interpolation of the PCM at the read head. Everything here compares bit for bit
 * (delta 0), on noise, so one wrong frame index fails.
 */
class VarispeedReadTest {
    private fun noise(rate: Int, frames: Int, seed: Int) =
        Random(seed).let { r -> PcmTrack(rate, ShortBuffer.wrap(ShortArray(frames * 2) { r.nextInt(-30000, 30000).toShort() })) }

    /** Renders [frames] in mixer-sized blocks (at least one call); [each] runs before every block, like jog events would. */
    private fun render(d: Deck, frames: Int, each: () -> Unit = {}): FloatArray {
        val out = FloatArray(frames * 2)
        val block = FloatArray(512 * 2)
        var done = 0
        do {
            val n = minOf(512, frames - done)
            block.fill(0f)
            each()
            d.render(block, n, 48000)
            System.arraycopy(block, 0, out, done * 2, n * 2)
            done += n
        } while (done < frames)
        return out
    }

    /** One output sample at read head [p]. [sample] is frame i, channel ch as the deck mixes it; [lim] the last frame there is to read. */
    private fun interp(p: Double, ch: Int, lim: Int, sample: (Int, Int) -> Float): Float {
        val i = p.toInt(); val fr = (p - i).toFloat()
        fun at(k: Int) = sample(minOf(maxOf(k, 0), lim), ch)
        val y0 = at(i - 1); val y1 = at(i); val y2 = at(i + 1); val y3 = at(i + 2)
        val v = if (fr == 0f) y1 else y1 + 0.5f * fr * (y2 - y0 + fr * (2 * y0 - 5 * y1 + 4 * y2 - y3 + fr * (3 * (y1 - y2) + y3 - y0)))
        return v / 32768f
    }

    private fun plain(t: PcmTrack) = { i: Int, c: Int -> t.pcm[i * 2 + c].toFloat() }

    @Test fun forwardAtAFractionalRateToTheEnd() {
        val t = noise(44100, 30_000, 1)
        val d = Deck().apply { load(t); tempo = 1.0375; playing = true }
        val out = render(d, 40_000)
        val rate = 1.0375 * (44100.0 / 48000)
        var p = 0.0; var f = 0
        while (p < t.frames - 1) {
            for (ch in 0..1) assertEquals("frame $f", interp(p, ch, t.frames - 1, plain(t)), out[f * 2 + ch], 0f)
            p += rate; f++
        }
        assertFalse(d.playing)
        for (k in f * 2 until out.size) assertEquals(0f, out[k], 0f)
    }

    @Test fun jumpsAnywhereReadTheRightFrames() {
        val t = noise(48000, 20_000, 2)
        val d = Deck().apply { load(t); playing = true }
        val r = Random(3)
        repeat(300) { n ->
            val at = when (n) { 0 -> 0; 1 -> t.frames - 70; else -> r.nextInt(0, t.frames - 70) }
            d.jump(at.toDouble())
            val out = render(d, 64)
            for (f in 0 until 64) for (ch in 0..1) assertEquals("jump $n to $at, frame $f", t.pcm[(at + f) * 2 + ch] / 32768f, out[f * 2 + ch], 0f)
        }
    }

    /** Backwards across several windows from mid-track, and backwards into the first frames of the track. */
    @Test fun scratchingBackwardsReadsTheSameSamples() {
        val t = noise(48000, 40_000, 4)
        for ((start, frames) in listOf(30_000 to 6_000, 1_500 to 1_200)) {
            val d = Deck().apply { load(t) }
            d.jump(start.toDouble()); render(d, 0)
            d.scratchStart()
            val out = render(d, frames) { d.scratch(-2.5) }
            var p = start.toDouble(); var cur = 0.0
            for (f in 0 until frames) {
                cur += (-2.5 - cur) * 0.001 // the deck's one-pole rate ramp
                for (ch in 0..1) assertEquals("from $start, frame $f", interp(p, ch, t.frames - 1, plain(t)), out[f * 2 + ch], 0f)
                p += cur
            }
            assertEquals(true, p > 0 && p < start - frames / 2) // it really travelled backwards and stayed inside the track
        }
    }

    @Test fun stemsMixAtTheCurrentGainsAndHoldAtTheShorterStem() {
        val t = noise(48000, 12_000, 5); val vox = noise(48000, 11_990, 6); val inst = noise(48000, 11_995, 7)
        val d = Deck().apply { load(t); loadStems(vox, inst); vocGain = 0.25f; tempo = 1.01; playing = true }
        var gv = 0.25f; var gi = 1f
        val mixed = { i: Int, c: Int -> vox.pcm[i * 2 + c] * gv + inst.pcm[i * 2 + c] * gi }
        var p = 0.0; var block = 0
        while (d.playing) {
            if (block == 5) { d.vocGain = 1f; d.instGain = 0.5f; gv = 1f; gi = 0.5f } // a knob move counts from the next block
            val out = render(d, 512)
            for (f in 0 until 512) {
                if (p >= t.frames - 1) break
                for (ch in 0..1) assertEquals("block $block frame $f", interp(p, ch, 11_989, mixed), out[f * 2 + ch], 0f)
                p += 1.01
            }
            block++
        }
        assertEquals(true, block > 20) // it ran to the end of the track
    }
}
