package com.newnet.android.core.scrobble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrobbleEngineTest {

    private val longTrack = TrackInfo("Everything In Its Right Place", "Radiohead", "Kid A", 250_000L)
    private val shortTrack = TrackInfo("Interlude", "Artist", "", 20_000L)

    @Test
    fun requiredPlayMs_scrobblesAfterFirst30Seconds() {
        val engine = ScrobbleEngine()
        assertEquals(30_000L, engine.requiredPlayMs(0L))
        assertEquals(30_000L, engine.requiredPlayMs(40_000L))
        assertEquals(30_000L, engine.requiredPlayMs(200_000L))
        assertEquals(30_000L, engine.requiredPlayMs(600_000L))
    }

    @Test
    fun shortTracks_neverScrobble() {
        val engine = ScrobbleEngine()
        engine.setConnectedProviders(setOf(ScrobbleProvider.LAST_FM))
        engine.onTrackUpdate(shortTrack, playing = true, positionMs = 0L, nowEpochSec = 1000L, nowElapsedMs = 0L)
        for (i in 1..4) {
            val due = engine.onTick(nowElapsedMs = i * 10_000L, positionMs = i * 5_000L)
            assertTrue(due.isEmpty())
        }
    }

    @Test
    fun emitsCandidatesAt30SecondsOncePerLoopAndTransitionsOutlinedToFilled() {
        val engine = ScrobbleEngine()
        engine.setConnectedProviders(setOf(ScrobbleProvider.LAST_FM, ScrobbleProvider.LISTEN_BRAINZ))

        engine.onTrackUpdate(longTrack, playing = true, positionMs = 0L, nowEpochSec = 1000L, nowElapsedMs = 0L)
        assertEquals(ProviderScrobbleState.PENDING, engine.currentSnapshot()!!.lastFmState)
        assertEquals(ProviderScrobbleState.PENDING, engine.currentSnapshot()!!.listenBrainzState)

        // At 29s: not yet eligible
        assertTrue(engine.onTick(nowElapsedMs = 10_000L, positionMs = 10_000L).isEmpty())
        assertTrue(engine.onTick(nowElapsedMs = 20_000L, positionMs = 20_000L).isEmpty())
        assertTrue(engine.onTick(nowElapsedMs = 29_000L, positionMs = 29_000L).isEmpty())

        // At 30s: both providers emitted immediately
        val emitted = engine.onTick(nowElapsedMs = 30_000L, positionMs = 30_000L)
        assertEquals(2, emitted.size)

        // Mark only Last.fm completed -> Last.fm SCROBBLED (filled), ListenBrainz still PENDING (outlined)
        engine.markScrobbled(longTrack.trackKey, ScrobbleProvider.LAST_FM, loop = 0)
        assertEquals(ProviderScrobbleState.SCROBBLED, engine.currentSnapshot()!!.lastFmState)
        assertEquals(ProviderScrobbleState.PENDING, engine.currentSnapshot()!!.listenBrainzState)

        // No duplicate emission for same loop
        assertTrue(engine.onTick(nowElapsedMs = 40_000L, positionMs = 40_000L).isEmpty())

        // Loop back to beginning -> new loop index, both reset to PENDING
        engine.onTick(nowElapsedMs = 50_000L, positionMs = 1_000L)
        assertEquals(1, engine.currentSnapshot()!!.loopIndex)
        assertEquals(ProviderScrobbleState.PENDING, engine.currentSnapshot()!!.lastFmState)
        assertEquals(ProviderScrobbleState.PENDING, engine.currentSnapshot()!!.listenBrainzState)
    }
}
