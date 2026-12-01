package com.nekroz.meowsub.ui.editor

import android.net.Uri
import com.nekroz.meowsub.data.audio.WaveformPeaks
import com.nekroz.meowsub.data.files.DocEntry
import com.nekroz.meowsub.data.subtitle.SubtitleLine
import com.nekroz.meowsub.data.subtitle.Track
import com.nekroz.meowsub.data.transcribe.WhisperEngine

/**
 * What to open: an audio file, video file and/or SRT that share [baseName] inside a folder, plus
 * the original from `rawSRT/` that [subtitle] translates, if there is one. Without an audio
 * file, the waveform and playback come from the video's sound.
 */
data class EditorRequest(
    val treeUri: Uri,
    val parentDocumentId: String,
    val baseName: String,
    val audio: DocEntry?,
    val subtitle: DocEntry?,
    val original: DocEntry? = null,
    val video: DocEntry? = null,
) {
    /** The file the waveform and playback are decoded from. */
    val sound: DocEntry? get() = audio ?: video
}

sealed interface AudioStatus {
    data object None : AudioStatus
    data class Loading(val progress: Float) : AudioStatus
    data class Ready(val peaks: WaveformPeaks, val durationMs: Long) : AudioStatus
    data class Failed(val reason: String) : AudioStatus
}

sealed interface VideoStatus {
    data object None : VideoStatus
    data object Loading : VideoStatus
    /** Picture size in pixels, as displayed (rotation applied). */
    data class Ready(val width: Int, val height: Int) : VideoStatus {
        val aspectRatio: Float get() = width.toFloat() / height
    }
    data class Failed(val reason: String) : VideoStatus
}

data class EditorUiState(
    val isOpen: Boolean = false,
    val title: String = "",
    val subtitleName: String? = null,
    /** File name of the `rawSRT/` original; non-null means bilingual editing. */
    val originalName: String? = null,
    /** Which file's text is being edited (always [Track.TRANSLATION] when not bilingual). */
    val track: Track = Track.TRANSLATION,
    val lines: List<SubtitleLine> = emptyList(),
    /** The active line: edited in the line editor and on the waveform. */
    val selectedId: Long? = null,
    /** Lines ticked in multi-select mode (mode is active while non-empty). */
    val checkedIds: Set<Long> = emptySet(),
    val loading: Boolean = false,
    /** `<name>.srt` differs from what is on disk. */
    val dirtyTranslation: Boolean = false,
    /** `rawSRT/<name>.srt` differs from what is on disk. */
    val dirtyOriginal: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val saving: Boolean = false,
    val audio: AudioStatus = AudioStatus.None,
    val video: VideoStatus = VideoStatus.None,
) {
    val selectedIndex: Int get() = lines.indexOfFirst { it.id == selectedId }
    val selected: SubtitleLine? get() = lines.getOrNull(selectedIndex)
    val selectionMode: Boolean get() = checkedIds.isNotEmpty()
    val bilingual: Boolean get() = originalName != null
    val dirty: Boolean get() = dirtyTranslation || dirtyOriginal

    /** Lines that copy/cut/delete act on: the ticked lines, or else the active line. */
    val targetLines: List<SubtitleLine>
        get() = if (selectionMode) lines.filter { it.id in checkedIds } else listOfNotNull(selected)
}

/** Speech-to-text status: the model in memory and the progress of a running transcription. */
data class TranscriptionUi(
    val model: WhisperEngine.State = WhisperEngine.State.Unloaded,
    /** Lines finished so far; [total] is 0 while no transcription runs. */
    val done: Int = 0,
    val total: Int = 0,
    /** The settings dialog is shown (also opened when transcribing without a model file). */
    val settingsOpen: Boolean = false,
) {
    val running: Boolean get() = total > 0
    val loadedModel: String? get() = (model as? WhisperEngine.State.Loaded)?.name
    /** NPU/GPU the loaded model runs on ("" = CPU), null when none is loaded. */
    val loadedAccelerator: String? get() = (model as? WhisperEngine.State.Loaded)?.accelerator
    val loadingModel: String? get() = (model as? WhisperEngine.State.Loading)?.name
}

/** Progress of a running translation, and whether its settings dialog is shown. */
data class TranslationUi(
    /** Lines finished so far; [total] is 0 while no translation runs. */
    val done: Int = 0,
    val total: Int = 0,
    /** The settings dialog is shown (also opened when translating before it is set up). */
    val settingsOpen: Boolean = false,
) {
    val running: Boolean get() = total > 0
}

/** Visible waveform window: left edge time, horizontal scale and vertical amplitude gain. */
data class ViewportState(
    val startMs: Double = 0.0,
    val msPerPx: Double = 10.0,
    val amplitude: Float = 1f,
)

data class PlaybackState(
    val playing: Boolean = false,
    val positionMs: Long = 0,
    /** Where playback starts from; set by tapping the waveform. */
    val cursorMs: Long = 0,
    /** Line being played on its own (double-tap in the list); null for any other playback. */
    val lineId: Long? = null,
)

enum class Marker { Start, End }
