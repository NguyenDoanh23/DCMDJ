package com.dcmdj.app.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dcmdj.app.ui.components.*
import com.dcmdj.app.domain.model.Track
import com.dcmdj.app.ui.theme.DJBackground
import com.dcmdj.app.ui.viewmodel.DJViewModel

/**
 * Root DJ layout — landscape.
 *
 * ┌──────────────────────────────────────────────────────────────┐
 * │  TopBar                                                      │
 * ├──────────────────────────────────────────────────────────────┤
 * │  TrackHeader A  [⊞ MIXER]  │  [⊞ MIXER]  TrackHeader B      │
 * ├──────────────────────────────────────────────────────────────┤
 * │  Mini Waveform A  │  Mini Waveform B                         │
 * ├──────────────────────────────────────────────────────────────┤
 * │  ┌─ Section Overlay A (slide down, TOP of waveform) ───────┐ │
 * │  │  MIXER ✓ │ HOT CUE │ AUTO LOOP │ MANUAL LOOP           │ │
 * │  │  COMBO FX│ PAD FX  │ SAMPLER   │ Panel Close ⊗         │ │
 * │  └───────────────────────────────────────────────────────── ┘ │
 * │                                                              │
 * │  Main Waveform (BPM + waveform A/B)                         │
 * │                                                              │
 * │  ┌─ Section Overlay B (slide up, BOTTOM of waveform) ──────┐ │
 * │  │  MIXER ✓ │ HOT CUE │ AUTO LOOP │ MANUAL LOOP           │ │
 * │  │  COMBO FX│ PAD FX  │ SAMPLER   │ Panel Close ⊗         │ │
 * │  └───────────────────────────────────────────────────────── ┘ │
 * ├──────────────────────────────────────────────────────────────┤
 * │  Bottom Controls + Crossfader                                │
 * └──────────────────────────────────────────────────────────────┘
 */
@Composable
fun DJMainScreen(
    viewModel: DJViewModel = hiltViewModel()
) {
    val deckA       by viewModel.deckA.collectAsStateWithLifecycle()
    val deckB       by viewModel.deckB.collectAsStateWithLifecycle()
    val mix         by viewModel.mix.collectAsStateWithLifecycle()
    val library     by viewModel.library.collectAsStateWithLifecycle()
    val record      by viewModel.record.collectAsStateWithLifecycle()
    val showLibrary by viewModel.showLibrary.collectAsStateWithLifecycle()
    val waveformCacheA by viewModel.waveformCacheA.collectAsStateWithLifecycle()
    val waveformCacheB by viewModel.waveformCacheB.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()

    // ── Section overlay state ─────────────────────────────────────────────────
    var sectionAOpen    by remember { mutableStateOf(false) }
    var sectionBOpen    by remember { mutableStateOf(false) }
    var activeSectionA  by remember { mutableStateOf("MIXER") }
    var activeSectionB  by remember { mutableStateOf("MIXER") }

    // ── Waveform view mode ────────────────────────────────────────────────────
    var waveViewVertical by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DJBackground)
            .systemBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {

            // ── 1. Top Bar ────────────────────────────────────────────────────
            WeDJTopBar(
                isRecording = record.isRecording,
                onLibrary   = viewModel::toggleLibrary,
                onRecord    = viewModel::toggleRecording,
                onWaveView  = { waveViewVertical = !waveViewVertical },
                modifier    = Modifier.fillMaxWidth().height(36.dp)
            )

            // ── 2. Track Headers ──────────────────────────────────────────────
            Row(modifier = Modifier.fillMaxWidth()) {
                WeDJTrackHeaderA(
                    deckState       = deckA,
                    activeSection   = activeSectionA,
                    sectionOpen     = sectionAOpen,
                    onToggleSection = {
                        sectionAOpen = !sectionAOpen
                    },
                    modifier = Modifier.weight(1f)
                )
                WeDJTrackHeaderB(
                    deckState       = deckB,
                    activeSection   = activeSectionB,
                    sectionOpen     = sectionBOpen,
                    onToggleSection = {
                        sectionBOpen = !sectionBOpen
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // ── 3. Mini Waveforms ─────────────────────────────────────────────
            WeDJMiniWaveformRow(
                deckA           = deckA,
                deckB           = deckB,
                waveformCacheA  = waveformCacheA,
                waveformCacheB  = waveformCacheB,
                onSeekA         = viewModel::seekA,
                onSeekB         = viewModel::seekB,
                modifier        = Modifier.fillMaxWidth().height(48.dp)
            )

            // ── 4. Waveform area + Section overlays ───────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (waveViewVertical) {
                    // ── Vertical mode: panel overlay đè lên waveform (bao gồm BPM column)
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Waveform luôn chiếm toàn bộ — không bị ép nhỏ
                        WeDJMainWaveformArea(
                            deckA      = deckA,
                            deckB      = deckB,
                            onSeekA    = viewModel::seekA,
                            onSeekB    = viewModel::seekB,
                            onZoomA    = viewModel::setZoomA,
                            onZoomB    = viewModel::setZoomB,
                            onPitchA   = viewModel::setPitchA,
                            onPitchB   = viewModel::setPitchB,
                            onResetPitchA = viewModel::resetPitchA,
                            onResetPitchB = viewModel::resetPitchB,
                            isVertical = true,
                            waveformCacheA = waveformCacheA,
                            waveformCacheB = waveformCacheB,
                            modifier   = Modifier.fillMaxSize()
                        )

                        // Panel A (trái) — overlay đè lên BPM column trái + waveform
                        if (sectionAOpen) {
                            VerticalSectionContentPanel(
                                activeSection  = activeSectionA,
                                deckIndex      = 0,
                                onEqBand       = viewModel::setEqBand,
                                onChannelFader = viewModel::setChannelFader,
                                onHotCue       = viewModel::hotCueAction,
                                onClearHotCue  = viewModel::clearHotCue,
                                hotCueSlots    = deckA.hotCuePoints.map { it.id }.toSet(),
                                onPadFxPress   = viewModel::padFxPress,
                                onPadFxRelease = viewModel::padFxRelease,
                                onComboFxTouchDown = viewModel::comboFxTouchDown,
                                onComboFxTouchMove = viewModel::comboFxTouchMove,
                                onComboFxTouchUp   = viewModel::comboFxTouchUp,
                                onComboFxTypeX     = viewModel::setComboFxTypeX,
                                onComboFxTypeY     = viewModel::setComboFxTypeY,
                                onClose        = { sectionAOpen = false },
                                onSelectSection = { activeSectionA = it },
                                mixerChFader   = mix.chFaderA,
                                mixerLow       = mix.eqLowA,
                                mixerMid       = mix.eqMidA,
                                mixerHi        = mix.eqHiA,
                                modifier       = Modifier
                                    .fillMaxWidth(0.42f)
                                    .fillMaxHeight()
                                    .align(Alignment.CenterStart)
                            )
                        }

                        // Panel B (phải) — overlay đè lên BPM column phải + waveform
                        if (sectionBOpen) {
                            VerticalSectionContentPanel(
                                activeSection  = activeSectionB,
                                deckIndex      = 1,
                                onEqBand       = viewModel::setEqBand,
                                onChannelFader = viewModel::setChannelFader,
                                onHotCue       = viewModel::hotCueAction,
                                onClearHotCue  = viewModel::clearHotCue,
                                hotCueSlots    = deckB.hotCuePoints.map { it.id }.toSet(),
                                onPadFxPress   = viewModel::padFxPress,
                                onPadFxRelease = viewModel::padFxRelease,
                                onComboFxTouchDown = viewModel::comboFxTouchDown,
                                onComboFxTouchMove = viewModel::comboFxTouchMove,
                                onComboFxTouchUp   = viewModel::comboFxTouchUp,
                                onComboFxTypeX     = viewModel::setComboFxTypeX,
                                onComboFxTypeY     = viewModel::setComboFxTypeY,
                                onClose        = { sectionBOpen = false },
                                onSelectSection = { activeSectionB = it },
                                mixerChFader   = mix.chFaderB,
                                mixerLow       = mix.eqLowB,
                                mixerMid       = mix.eqMidB,
                                mixerHi        = mix.eqHiB,
                                modifier       = Modifier
                                    .fillMaxWidth(0.42f)
                                    .fillMaxHeight()
                                    .align(Alignment.CenterEnd)
                            )
                        }
                    }
                } else {
                    // ── Horizontal mode ────────────────────────────────────────
                    WeDJMainWaveformArea(
                        deckA      = deckA,
                        deckB      = deckB,
                        onSeekA    = viewModel::seekA,
                        onSeekB    = viewModel::seekB,
                        onZoomA    = viewModel::setZoomA,
                        onZoomB    = viewModel::setZoomB,
                        onPitchA   = viewModel::setPitchA,
                        onPitchB   = viewModel::setPitchB,
                        onResetPitchA = viewModel::resetPitchA,
                        onResetPitchB = viewModel::resetPitchB,
                        isVertical = false,
                        waveformCacheA = waveformCacheA,
                        waveformCacheB = waveformCacheB,
                        modifier   = Modifier.fillMaxSize()
                    )

                    // Section Overlay A — slide down từ TOP (chỉ horizontal mode)
                    SectionOverlayA(
                        visible       = sectionAOpen,
                        activeSection = activeSectionA,
                        onSelect      = { activeSectionA = it },
                        onClose       = { sectionAOpen = false },
                        deckIndex     = 0,
                        onEqBand      = viewModel::setEqBand,
                        onChannelFader = viewModel::setChannelFader,
                        onHotCue      = viewModel::hotCueAction,
                        onClearHotCue = viewModel::clearHotCue,
                        hotCueSlots   = deckA.hotCuePoints.map { it.id }.toSet(),
                        onPadFxActive = viewModel::setPadFxActive,
                        onPadFxPress  = viewModel::padFxPress,
                        onPadFxRelease = viewModel::padFxRelease,
                        onComboFxTouchDown = viewModel::comboFxTouchDown,
                        onComboFxTouchMove = viewModel::comboFxTouchMove,
                        onComboFxTouchUp   = viewModel::comboFxTouchUp,
                        onComboFxTypeX     = viewModel::setComboFxTypeX,
                        onComboFxTypeY     = viewModel::setComboFxTypeY,
                        mixerChFader  = mix.chFaderA,
                        mixerLow      = mix.eqLowA,
                        mixerMid      = mix.eqMidA,
                        mixerHi       = mix.eqHiA,
                        modifier      = Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                    )

                    SectionOverlayB(
                        visible       = sectionBOpen,
                        activeSection = activeSectionB,
                        onSelect      = { activeSectionB = it },
                        onClose       = { sectionBOpen = false },
                        deckIndex     = 1,
                        onEqBand      = viewModel::setEqBand,
                        onChannelFader = viewModel::setChannelFader,
                        onHotCue      = viewModel::hotCueAction,
                        onClearHotCue = viewModel::clearHotCue,
                        hotCueSlots   = deckB.hotCuePoints.map { it.id }.toSet(),
                        onPadFxActive = viewModel::setPadFxActive,
                        onPadFxPress  = viewModel::padFxPress,
                        onPadFxRelease = viewModel::padFxRelease,
                        onComboFxTouchDown = viewModel::comboFxTouchDown,
                        onComboFxTouchMove = viewModel::comboFxTouchMove,
                        onComboFxTouchUp   = viewModel::comboFxTouchUp,
                        onComboFxTypeX     = viewModel::setComboFxTypeX,
                        onComboFxTypeY     = viewModel::setComboFxTypeY,
                        mixerChFader  = mix.chFaderB,
                        mixerLow      = mix.eqLowB,
                        mixerMid      = mix.eqMidB,
                        mixerHi       = mix.eqHiB,
                        modifier      = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                    )
                }
            }

            // ── 5. Bottom Controls + Crossfader ──────────────────────────────
            WeDJBottomControls(
                deckA         = deckA,
                deckB         = deckB,
                mix           = mix,
                onCueA        = viewModel::cueA,
                onPlayPauseA  = viewModel::playPauseA,
                onSyncA       = viewModel::syncA,
                onCueHoldStartA = viewModel::cueHoldStartA,
                onCueHoldEndA   = viewModel::cueHoldEndA,
                onCueB        = viewModel::cueB,
                onPlayPauseB  = viewModel::playPauseB,
                onSyncB       = viewModel::syncB,
                onCueHoldStartB = viewModel::cueHoldStartB,
                onCueHoldEndB   = viewModel::cueHoldEndB,
                onFilterMix   = viewModel::toggleFilterMix,
                onFilterValue = viewModel::setCrossfader,
                modifier      = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
            )
        }

        // ── Library overlay ───────────────────────────────────────────────────
        AnimatedVisibility(
            visible  = showLibrary,
            enter    = slideInVertically { it },
            exit     = slideOutVertically { it },
            modifier = Modifier.fillMaxSize()
        ) {
            LibraryPanel(
                libraryState = library,
                onSearch     = viewModel::searchLibrary,
                onLoadToA    = { viewModel.loadTrackToDeckA(it); viewModel.toggleLibrary() },
                onLoadToB    = { viewModel.loadTrackToDeckB(it); viewModel.toggleLibrary() },
                onDismiss    = viewModel::toggleLibrary,
                onAddTracks  = viewModel::addTracksFromUris,
                onRemoveTrack = viewModel::removeTrack,
                recordings   = recordings,
                onDeleteRecording = viewModel::deleteRecording,
                onSaveRecording = viewModel::saveRecordingToDownloads,
                onLoadRecordingToA = { rec ->
                    val track = Track(
                        id = rec.id, title = rec.fileName, artist = "Recording",
                        bpm = 0f, key = "--", durationMs = rec.durationMs, filePath = rec.filePath
                    )
                    viewModel.loadTrackToDeckA(track)
                    viewModel.toggleLibrary()
                }
            )
        }
    }
}
