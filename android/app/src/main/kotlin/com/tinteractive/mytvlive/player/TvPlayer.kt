// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import com.tinteractive.mytvlive.data.Http

/**
 * Live playback with ExoPlayer, made to keep going: hardware decoders, a generous buffer, and when a stream stops it
 * reconnects quietly (the last picture stays) — first the same source a few times, then the channel's next version.
 * A picture that stands still while the sound goes on ([PictureWatch]) counts as a stream that stopped. A version that
 * keeps stopping for a moment makes way for the next one ([VersionWatch]).
 * Tunneled playback stays off: on the Philips it made streams restart about every 40 s in another player (28-11).
 */
// The extractor and buffer settings are marked unstable in Media3; they are the usual ones for live TV.
@OptIn(UnstableApi::class)
class TvPlayer(context: Context, private val onState: (State) -> Unit, private val onVideoSize: (Float) -> Unit) {
    /** SWITCHING: the version playing stuttered too often, the next one starts. */
    enum class State { CONNECTING, PLAYING, RECONNECTING, SWITCHING, FAILED }

    /**
     * A sound or subtitle track of the stream: [language] (ISO code, "" unknown), [channels] (sound: 2 stereo, 6 = 5.1),
     * and whether it is the one in use.
     */
    data class Track(val type: Int, val group: Int, val index: Int, val language: String, val label: String, val channels: Int, val selected: Boolean)

    /** The stream's sound and subtitle tracks, whenever they change. */
    var onTracks: (audio: List<Track>, text: List<Track>) -> Unit = { _, _ -> }

    /** Subtitles to show now (text or pictures, as the stream has them). */
    var onCues: (List<Cue>) -> Unit = {}

    private val main = Handler(Looper.getMainLooper())
    private val http = DefaultHttpDataSource.Factory()
        .setUserAgent(Http.userAgent)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(CONNECT_TIMEOUT_MS)
        .setReadTimeoutMs(READ_TIMEOUT_MS)
    private val extractors = DefaultExtractorsFactory()
        // Live MPEG-TS often starts between key frames: start on the first usable frame instead of waiting.
        .setTsExtractorFlags(DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES)

    val exo: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(http, extractors))
        .setRenderersFactory(DefaultRenderersFactory(context).setEnableDecoderFallback(true))
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(MIN_BUFFER_MS, MAX_BUFFER_MS, START_BUFFER_MS, RESTART_BUFFER_MS)
                .build(),
        )
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        .build()
        .apply { playWhenReady = true }

    private var sources: List<String> = emptyList()
    /** Playing a programme from the archive: its end is the end, not a reason to reconnect. */
    private var archive = false

    /** The archive programme came to its end. */
    var onArchiveEnd: () -> Unit = {}

    /** Which of the versions asked for plays now, and which ones turned out worse than it. */
    var onVersion: (Int) -> Unit = {}
    var onWorse: (List<Int>) -> Unit = {}
    private var versions = VersionWatch(0)
    /** Until then loading is what the viewer asked for (another sound track), not a stutter. */
    private var calmUntil = 0L
    private var index = 0
    /** The version the attempts count from: the last one that played. */
    private var base = 0
    private var attempts = 0
    private var hadPicture = false
    private var tunneled = false
    /** When the channel was asked for, to log how long starting takes (connect, buffer, first picture). */
    private var askedAt = 0L

    init {
        exo.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_READY -> {
                        if (!hadPicture) Log.i(TAG, "stream ready after ${SystemClock.elapsedRealtime() - askedAt} ms (version ${index + 1})")
                        attempts = 0; base = index; hadPicture = true
                        versions.plays(SystemClock.elapsedRealtime())
                        onVersion(index)
                        onState(State.PLAYING)
                    }
                    // Loading after it played: a stutter. In the archive, or after choosing a sound track, it is the viewer.
                    Player.STATE_BUFFERING -> {
                        val now = SystemClock.elapsedRealtime()
                        if (!archive && now > calmUntil) versions.hitch(index, now)?.let(::switchTo)
                    }
                    // A live stream "ends" when the server closes the connection: just connect again.
                    Player.STATE_ENDED -> if (archive) onArchiveEnd() else retry("ended")
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) = retry(error.errorCodeName)

            override fun onRenderedFirstFrame() {
                Log.i(TAG, "first picture after ${SystemClock.elapsedRealtime() - askedAt} ms")
            }

            override fun onTracksChanged(tracks: Tracks) {
                onTracks(tracksOf(tracks, C.TRACK_TYPE_AUDIO), tracksOf(tracks, C.TRACK_TYPE_TEXT))
                // Which kinds of sound and subtitles the stream has (formats and languages only).
                val kinds = tracks.groups.filter { it.type == C.TRACK_TYPE_AUDIO || it.type == C.TRACK_TYPE_TEXT }.flatMap { g ->
                    (0 until g.length).map { i ->
                        val f = g.getTrackFormat(i)
                        val marks = (if (g.isTrackSelected(i)) "*" else "") + (if (g.isTrackSupported(i)) "" else "!")
                        "${f.sampleMimeType}/${f.language}$marks"
                    }
                }
                Log.i(TAG, "tracks: ${kinds.joinToString(" ")}")
            }

            override fun onCues(cueGroup: CueGroup) {
                // TvPlayer's own callback (a plain onCues here would be the listener's old do-nothing method).
                this@TvPlayer.onCues(cueGroup.cues)
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0 && size.height > 0) onVideoSize(size.width * size.pixelWidthHeightRatio / size.height)
            }
        })
    }

    /** Plays a programme from the archive: pausing and seeking work; reconnecting keeps the position. */
    fun playArchive(url: String) {
        play(listOf(url))
        archive = true
    }

    /** Plays a channel: its versions' addresses, in the order to try them. */
    fun play(urls: List<String>) {
        main.removeCallbacksAndMessages(null)
        archive = false
        if (urls != sources) clearChoices()
        sources = urls
        index = 0
        base = 0
        attempts = 0
        versions = VersionWatch(urls.size)
        hadPicture = false
        askedAt = SystemClock.elapsedRealtime()
        onState(State.CONNECTING)
        start()
    }

    private fun start() {
        val url = sources.getOrNull(index) ?: return
        // From the archive, a reconnect continues where it was.
        val at = if (archive && hadPicture) exo.currentPosition else 0L
        exo.setMediaItem(MediaItem.fromUri(url), at)
        exo.prepare()
        exo.play()
        main.removeCallbacks(pictureCheck)
        main.postDelayed(pictureCheck, PictureWatch.CHECK_MS)
    }

    private val picture = PictureWatch()
    private val pictureCheck = object : Runnable {
        override fun run() {
            // Tunnelled, the TV shows the pictures itself and the count says little.
            val playing = exo.isPlaying && !tunneled && exo.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO)
            val frames = exo.videoDecoderCounters?.renderedOutputBufferCount ?: 0
            if (picture.stopped(frames, playing, SystemClock.elapsedRealtime())) {
                exo.stop()   // also lets go of the decoder: a hanging one would be used again
                retry("picture stands still")
            } else {
                versions.worse(index, SystemClock.elapsedRealtime()).takeIf { it.isNotEmpty() }?.let {
                    Log.i(TAG, "version ${index + 1} plays well, ${it.size} did not")
                    onWorse(it)
                }
                main.postDelayed(this, PictureWatch.CHECK_MS)
            }
        }
    }

    /** The version playing stuttered too often: [next] instead. */
    private fun switchTo(next: Int) {
        Log.i(TAG, "version ${index + 1} of ${sources.size} stutters: to version ${next + 1}")
        index = next
        base = next
        attempts = 0
        onState(State.SWITCHING)
        // Not from within the player's own report of the stop.
        main.removeCallbacksAndMessages(null)
        main.post(::start)
    }

    /**
     * After the n-th failure in a row: the same version again, every [RETRIES_PER_VERSION] failures the next version;
     * after a round through all of them (and a bit) a pause, then from the start again.
     */
    private fun retry(why: String) {
        if (sources.isEmpty()) return
        main.removeCallbacksAndMessages(null)
        if (!archive) versions.hitch(index, SystemClock.elapsedRealtime())?.let { return switchTo(it) }
        attempts++
        if (attempts > sources.size * RETRIES_PER_VERSION + EXTRA_TRIES) {
            Log.i(TAG, "stream: no version plays ($why), trying again in ${GIVE_UP_PAUSE_MS / 1000} s")
            onState(State.FAILED)
            versions.nothingPlays()
            main.postDelayed({ attempts = 0; base = 0; index = 0; start() }, GIVE_UP_PAUSE_MS)
            return
        }
        val next = (base + attempts / RETRIES_PER_VERSION) % sources.size
        // A version that never gave a picture is worse than one that does; one that did may just have lost the connection.
        if (next != index && !hadPicture) versions.dead(index)
        index = next
        Log.i(TAG, "stream stopped ($why): version ${index + 1} of ${sources.size}, attempt $attempts")
        onState(if (hadPicture) State.RECONNECTING else State.CONNECTING)
        main.postDelayed(::start, RETRY_DELAY_MS * minOf(attempts, MAX_DELAY_STEPS))
    }

    private fun tracksOf(tracks: Tracks, type: Int): List<Track> =
        tracks.groups.withIndex().filter { it.value.type == type }.flatMap { (g, group) ->
            (0 until group.length).filter { group.isTrackSupported(it) }.map { i ->
                val f = group.getTrackFormat(i)
                Track(type, g, i, f.language.orEmpty().takeIf { it != "und" }.orEmpty(), f.label.orEmpty(), f.channelCount, group.isTrackSelected(i))
            }
        }

    /** Plays [t] (a sound or subtitle track) from now on, also after reconnecting. */
    fun select(t: Track) {
        val group = exo.currentTracks.groups.getOrNull(t.group)?.mediaTrackGroup ?: return
        calm()
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(t.type, false)
            .setOverrideForType(TrackSelectionOverride(group, t.index))
            .build()
    }

    /**
     * The viewer's lasting preferences: sound in [audio] when a channel has it; subtitles in [subtitles] when a
     * channel sends them, or none ("" = off). Applied to every channel from now on.
     */
    fun preferences(audio: String?, subtitles: String) {
        calm()
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setPreferredAudioLanguage(audio)
            .setPreferredTextLanguage(subtitles.ifEmpty { null })
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subtitles.isEmpty())
            .build()
    }

    /** Tunnelled playback on or off (video and sound decoded in one path; some TVs judder without, some with). */
    fun tunneling(on: Boolean) {
        tunneled = on
        calm()
        val selector = exo.trackSelector as? androidx.media3.exoplayer.trackselection.DefaultTrackSelector ?: return
        selector.parameters = selector.buildUponParameters().setTunnelingEnabled(on).build()
    }

    /** No subtitles. */
    fun subtitlesOff() {
        calm()
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
    }

    private fun calm() { calmUntil = SystemClock.elapsedRealtime() + CALM_MS }

    /** A new channel: its own tracks again (a choice for one channel does not apply to the next). */
    private fun clearChoices() {
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_AUDIO).clearOverridesOfType(C.TRACK_TYPE_TEXT).build()
    }

    fun pause() { main.removeCallbacksAndMessages(null); versions.paused(); exo.stop() }

    fun resume() { if (sources.isNotEmpty()) { attempts = 0; start() } }

    fun release() { main.removeCallbacksAndMessages(null); exo.release() }

    private companion object {
        const val TAG = "MyTVLive"
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 15_000
        const val MIN_BUFFER_MS = 20_000
        const val MAX_BUFFER_MS = 60_000
        const val START_BUFFER_MS = 1_500
        const val RESTART_BUFFER_MS = 3_000
        const val CALM_MS = 5_000L
        const val RETRIES_PER_VERSION = 2
        const val EXTRA_TRIES = 2
        const val MAX_DELAY_STEPS = 4
        const val RETRY_DELAY_MS = 600L
        const val GIVE_UP_PAUSE_MS = 10_000L
    }
}
