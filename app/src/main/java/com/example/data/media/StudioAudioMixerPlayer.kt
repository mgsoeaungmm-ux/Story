package com.example.data.media

import android.media.MediaPlayer
import com.example.data.local.entity.AudioTrackEntity
import com.example.data.local.entity.SceneAudioEntity
import com.example.data.local.entity.SceneSoundEffectEntity
import com.example.domain.timeline.AssembledTimeline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class MixerPlaybackState(
    val isPlaying: Boolean = false,
    val activeLabel: String = "",
    val activeItemId: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val error: String? = null
)

class StudioAudioMixerPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var monitorJob: Job? = null

    private var narrationPlayer: MediaPlayer? = null
    private var bgmPlayer: MediaPlayer? = null
    private val sfxPlayers = mutableListOf<MediaPlayer>()

    private val _state = MutableStateFlow(MixerPlaybackState())
    val state: StateFlow<MixerPlaybackState> = _state.asStateFlow()

    fun playSingleClip(
        itemId: String,
        label: String,
        filePath: String,
        volume: Float = 1.0f,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 0L,
        fadeInMs: Long = 0L,
        fadeOutMs: Long = 0L
    ) {
        stop()
        val file = File(filePath)
        if (!file.exists()) {
            _state.value = MixerPlaybackState(error = "Audio file not found on device.")
            return
        }
        runCatching {
            val player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                if (trimStartMs > 0L && trimStartMs < duration) {
                    seekTo(trimStartMs.toInt())
                }
                setVolume(volume.coerceIn(0f, 1f), volume.coerceIn(0f, 1f))
                setOnCompletionListener {
                    stop()
                }
                start()
            }
            narrationPlayer = player
            val effectiveEnd = if (trimEndMs > trimStartMs) {
                trimEndMs.coerceAtMost(player.duration.toLong())
            } else {
                player.duration.toLong()
            }
            val effectiveDur = (effectiveEnd - trimStartMs).coerceAtLeast(1L)
            _state.value = MixerPlaybackState(
                isPlaying = true,
                activeLabel = label,
                activeItemId = itemId,
                positionMs = 0L,
                durationMs = effectiveDur
            )
            monitorSingleClip(player, trimStartMs, effectiveEnd, volume, fadeInMs, fadeOutMs)
        }.onFailure { err ->
            stop()
            _state.value = MixerPlaybackState(error = err.message ?: "Playback error.")
        }
    }

    fun playMixedScene(
        sceneTitle: String,
        sceneDurationMs: Long,
        narration: SceneAudioEntity?,
        bgmTrack: AudioTrackEntity?,
        sfxList: List<SceneSoundEffectEntity>
    ) {
        stop()
        val targetDurationMs = maxOf(
            sceneDurationMs,
            narration?.actualDurationMs ?: 0L,
            1000L
        )
        runCatching {
            if (narration != null && File(narration.localAudioPath).exists()) {
                narrationPlayer = MediaPlayer().apply {
                    setDataSource(narration.localAudioPath)
                    prepare()
                    val v = narration.volume.coerceIn(0f, 1f)
                    setVolume(v, v)
                    start()
                }
            }
            if (bgmTrack != null && bgmTrack.isEnabled && File(bgmTrack.localAudioPath).exists()) {
                bgmPlayer = MediaPlayer().apply {
                    setDataSource(bgmTrack.localAudioPath)
                    prepare()
                    if (bgmTrack.trimStartMs > 0L && bgmTrack.trimStartMs < duration) {
                        seekTo(bgmTrack.trimStartMs.toInt())
                    }
                    isLooping = true
                    val startVol = if (bgmTrack.fadeInMs > 0L) 0.01f else bgmTrack.volume
                    setVolume(startVol, startVol)
                    start()
                }
            }

            _state.value = MixerPlaybackState(
                isPlaying = true,
                activeLabel = "Mix: $sceneTitle",
                activeItemId = narration?.sceneId ?: "mix",
                positionMs = 0L,
                durationMs = targetDurationMs
            )

            monitorMixedPlayback(
                totalDurationMs = targetDurationMs,
                bgmTrack = bgmTrack,
                hasNarration = narrationPlayer != null,
                sfxList = sfxList.filter { it.isEnabled && File(it.localAudioPath).exists() }
            )
        }.onFailure { err ->
            stop()
            _state.value = MixerPlaybackState(error = err.message ?: "Mixed playback failed.")
        }
    }

    private fun monitorSingleClip(
        player: MediaPlayer,
        trimStartMs: Long,
        trimEndMs: Long,
        baseVolume: Float,
        fadeInMs: Long,
        fadeOutMs: Long
    ) {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            while (isActive && player.isPlaying) {
                val pos = player.currentPosition.toLong()
                if (pos >= trimEndMs) {
                    stop()
                    break
                }
                val elapsed = (pos - trimStartMs).coerceAtLeast(0L)
                val remaining = (trimEndMs - pos).coerceAtLeast(0L)
                val fadeInFactor = if (fadeInMs > 0L && elapsed < fadeInMs) {
                    elapsed.toFloat() / fadeInMs.toFloat()
                } else 1f
                val fadeOutFactor = if (fadeOutMs > 0L && remaining < fadeOutMs) {
                    remaining.toFloat() / fadeOutMs.toFloat()
                } else 1f
                val vol = (baseVolume * minOf(fadeInFactor, fadeOutFactor)).coerceIn(0f, 1f)
                runCatching { player.setVolume(vol, vol) }

                _state.value = _state.value.copy(
                    positionMs = elapsed,
                    durationMs = (trimEndMs - trimStartMs).coerceAtLeast(1L)
                )
                delay(50L)
            }
        }
    }

    private fun monitorMixedPlayback(
        totalDurationMs: Long,
        bgmTrack: AudioTrackEntity?,
        hasNarration: Boolean,
        sfxList: List<SceneSoundEffectEntity>
    ) {
        monitorJob?.cancel()
        val triggeredSfxIds = mutableSetOf<String>()
        val startWallMs = System.currentTimeMillis()

        monitorJob = scope.launch {
            while (isActive) {
                val elapsed = System.currentTimeMillis() - startWallMs
                if (elapsed >= totalDurationMs) {
                    stop()
                    break
                }

                // Duck BGM gently while narration is active and apply fade in / fade out envelope
                val bgm = bgmPlayer
                if (bgm != null && bgmTrack != null) {
                    val base = bgmTrack.volume.coerceIn(0f, 1f)
                    val duckFactor = if (hasNarration && narrationPlayer?.isPlaying == true) 0.55f else 1.0f
                    val fadeIn = if (bgmTrack.fadeInMs > 0L && elapsed < bgmTrack.fadeInMs) {
                        elapsed.toFloat() / bgmTrack.fadeInMs.toFloat()
                    } else 1f
                    val remaining = (totalDurationMs - elapsed).coerceAtLeast(0L)
                    val fadeOut = if (bgmTrack.fadeOutMs > 0L && remaining < bgmTrack.fadeOutMs) {
                        remaining.toFloat() / bgmTrack.fadeOutMs.toFloat()
                    } else 1f
                    val vol = (base * duckFactor * minOf(fadeIn, fadeOut)).coerceIn(0f, 1f)
                    runCatching { bgm.setVolume(vol, vol) }
                }

                // Trigger SFX at their exact offset in scene
                sfxList.forEach { sfx ->
                    if (sfx.id !in triggeredSfxIds && elapsed >= sfx.offsetInSceneMs) {
                        triggeredSfxIds.add(sfx.id)
                        runCatching {
                            val sfxPlayer = MediaPlayer().apply {
                                setDataSource(sfx.localAudioPath)
                                prepare()
                                if (sfx.trimStartMs > 0L && sfx.trimStartMs < duration) {
                                    seekTo(sfx.trimStartMs.toInt())
                                }
                                val sv = sfx.volume.coerceIn(0f, 1f)
                                setVolume(sv, sv)
                                setOnCompletionListener { mp -> runCatching { mp.release() } }
                                start()
                            }
                            sfxPlayers.add(sfxPlayer)
                        }
                    }
                }

                _state.value = _state.value.copy(positionMs = elapsed)
                delay(50L)
            }
        }
    }

    fun playTimelinePreview(timeline: AssembledTimeline, startAtMs: Long = 0L) {
        stop()
        val totalDurationMs = timeline.totalDurationMs.coerceAtLeast(1000L)
        val clampedStart = startAtMs.coerceIn(0L, totalDurationMs - 100L)
        val activeBgm = timeline.bgmTracks.firstOrNull { it.isEnabled && File(it.localAudioPath).exists() }

        runCatching {
            if (activeBgm != null) {
                bgmPlayer = MediaPlayer().apply {
                    setDataSource(activeBgm.localAudioPath)
                    prepare()
                    if (activeBgm.trimStartMs > 0L && activeBgm.trimStartMs < duration) {
                        seekTo(activeBgm.trimStartMs.toInt())
                    }
                    isLooping = true
                    setVolume(activeBgm.volume.coerceIn(0f, 1f), activeBgm.volume.coerceIn(0f, 1f))
                    start()
                }
            }

            _state.value = MixerPlaybackState(
                isPlaying = true,
                activeLabel = "Timeline Preview",
                activeItemId = timeline.projectId,
                positionMs = clampedStart,
                durationMs = totalDurationMs
            )

            val triggeredNarSceneIds = mutableSetOf<String>()
            val triggeredSfxIds = mutableSetOf<String>()
            val wallStart = System.currentTimeMillis() - clampedStart

            monitorJob?.cancel()
            monitorJob = scope.launch {
                while (isActive) {
                    val elapsed = System.currentTimeMillis() - wallStart
                    if (elapsed >= totalDurationMs) {
                        stop()
                        break
                    }

                    // Trigger scene narrations at their exact timeline start
                    timeline.segments.forEach { seg ->
                        val nar = seg.narration
                        if (nar != null && seg.scene.id !in triggeredNarSceneIds && File(nar.localAudioPath).exists()) {
                            val triggerMs = seg.startTimeMs + 120L
                            val narEnd = triggerMs + nar.actualDurationMs
                            if (elapsed in triggerMs until narEnd) {
                                triggeredNarSceneIds.add(seg.scene.id)
                                runCatching {
                                    narrationPlayer?.release()
                                    narrationPlayer = MediaPlayer().apply {
                                        setDataSource(nar.localAudioPath)
                                        prepare()
                                        val seekPos = (elapsed - triggerMs).toInt().coerceIn(0, duration)
                                        if (seekPos > 200) seekTo(seekPos)
                                        val nv = nar.volume.coerceIn(0f, 1f)
                                        setVolume(nv, nv)
                                        start()
                                    }
                                }
                            }
                        }
                        seg.sfxList.forEach { sfx ->
                            val sfxTrigger = seg.startTimeMs + sfx.offsetInSceneMs
                            if (sfx.isEnabled && sfx.id !in triggeredSfxIds && elapsed >= sfxTrigger && elapsed < sfxTrigger + 400L && File(sfx.localAudioPath).exists()) {
                                triggeredSfxIds.add(sfx.id)
                                runCatching {
                                    val mp = MediaPlayer().apply {
                                        setDataSource(sfx.localAudioPath)
                                        prepare()
                                        val sv = sfx.volume.coerceIn(0f, 1f)
                                        setVolume(sv, sv)
                                        setOnCompletionListener { it.release() }
                                        start()
                                    }
                                    sfxPlayers.add(mp)
                                }
                            }
                        }
                    }

                    // BGM fade & auto-ducking
                    val bgm = bgmPlayer
                    if (bgm != null && activeBgm != null) {
                        val isNarActive = runCatching { narrationPlayer?.isPlaying == true }.getOrDefault(false)
                        val duck = if (isNarActive) 0.55f else 1.0f
                        val fadeIn = if (activeBgm.fadeInMs > 0L && elapsed < activeBgm.fadeInMs) {
                            elapsed.toFloat() / activeBgm.fadeInMs.toFloat()
                        } else 1f
                        val rem = (totalDurationMs - elapsed).coerceAtLeast(0L)
                        val fadeOut = if (activeBgm.fadeOutMs > 0L && rem < activeBgm.fadeOutMs) {
                            rem.toFloat() / activeBgm.fadeOutMs.toFloat()
                        } else 1f
                        val vol = (activeBgm.volume * duck * minOf(fadeIn, fadeOut)).coerceIn(0f, 1f)
                        runCatching { bgm.setVolume(vol, vol) }
                    }

                    _state.value = _state.value.copy(positionMs = elapsed)
                    delay(40L)
                }
            }
        }.onFailure { err ->
            stop()
            _state.value = MixerPlaybackState(error = err.message ?: "Timeline preview failed.")
        }
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
        runCatching {
            narrationPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        }
        narrationPlayer = null
        runCatching {
            bgmPlayer?.apply {
                if (isPlaying) stop()
                release()
            }
        }
        bgmPlayer = null
        sfxPlayers.forEach { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        sfxPlayers.clear()
        _state.value = MixerPlaybackState(isPlaying = false)
    }
}
