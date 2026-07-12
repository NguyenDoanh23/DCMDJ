package com.dcmdj.app.audio

/**
 * JNI bridge to the native Oboe/AAudio engine (dcmdj_engine.so).
 * All functions are implemented in cpp/engine/AudioEngine.cpp
 */
object AudioEngine {

    // ── Lifecycle ─────────────────────────────────────────────────────────────
    external fun create(): Boolean
    external fun destroy()

    // ── Deck control ─────────────────────────────────────────────────────────
    /** Load a decoded PCM file into deck (0=A, 1=B). Returns true on success. */
    external fun loadTrack(deckIndex: Int, filePath: String, sampleRate: Int): Boolean

    external fun play(deckIndex: Int)
    external fun pause(deckIndex: Int)
    external fun seek(deckIndex: Int, positionMs: Long)
    external fun setCue(deckIndex: Int, positionMs: Long)
    external fun jumpToCue(deckIndex: Int)

    // ── Pitch / BPM ──────────────────────────────────────────────────────────
    external fun setPitchPercent(deckIndex: Int, pitchPercent: Float)
    external fun setBpm(deckIndex: Int, bpm: Float)
    external fun syncToBpm(deckIndex: Int, targetBpm: Float)

    // ── Mixer ─────────────────────────────────────────────────────────────────
    external fun setCrossfader(value: Float)   // 0.0 – 1.0
    external fun setGain(deckIndex: Int, gain: Float)
    external fun setMasterGain(gain: Float)

    // ── DSP / FX ─────────────────────────────────────────────────────────────
    external fun setFilterMix(value: Float)    // 0=LP, 0.5=flat, 1=HP
    external fun setFilterMixEnabled(enabled: Boolean)  // toggle filter mix mode on crossfader
    external fun setFilterMixResonance(q: Float)        // resonance 0.5–4.0
    external fun setFxEnabled(deckIndex: Int, enabled: Boolean)

    /** Set EQ band gain. band: 0=low, 1=mid, 2=high. gain: 0.0–1.5 */
    external fun setEqBand(deckIndex: Int, band: Int, gain: Float)

    // ── Pad FX ────────────────────────────────────────────────────────────────
    /** Set FX type. type: 0=NONE, 1=SWEEP, 2=FLANGER, 3=ECHO, 4=TRANS */
    external fun setFxType(deckIndex: Int, fxType: Int)

    /** Activate/deactivate FX (press=true, release=false) */
    external fun setFxActive(deckIndex: Int, active: Boolean)

    /** Set BPM for beat-synced FX (echo, trans) */
    external fun setFxBpm(deckIndex: Int, bpm: Float)

    // ── Combo FX (XY Pad) ─────────────────────────────────────────────────────
    /** Set effect type for X axis. type: 0=FILTER, 1=ECHO, 2=FLANGER, 3=REVERB, 4=NOISE, 5=SPIRAL */
    external fun setComboFxTypeX(deckIndex: Int, fxType: Int)

    /** Set effect type for Y axis */
    external fun setComboFxTypeY(deckIndex: Int, fxType: Int)

    /** Activate/deactivate Combo FX (touch down / touch up) */
    external fun setComboFxActive(deckIndex: Int, active: Boolean)

    /** Update XY position (normalized 0.0–1.0, center = 0.5) */
    external fun setComboFxPosition(deckIndex: Int, x: Float, y: Float)

    /** Set BPM for beat-synced Combo FX effects */
    external fun setComboFxBpm(deckIndex: Int, bpm: Float)

    // ── Hot Cues ──────────────────────────────────────────────────────────────
    external fun setHotCue(deckIndex: Int, slot: Int, positionMs: Long)
    external fun jumpToHotCue(deckIndex: Int, slot: Int)
    external fun clearHotCue(deckIndex: Int, slot: Int)

    // ── Loop ──────────────────────────────────────────────────────────────────
    external fun setLoopIn(deckIndex: Int, positionMs: Long)
    external fun setLoopOut(deckIndex: Int, positionMs: Long)
    external fun toggleLoop(deckIndex: Int)
    external fun setAutoLoop(deckIndex: Int, beats: Float)

    // ── Position query (called from audio thread via callback) ────────────────
    external fun getPositionMs(deckIndex: Int): Long
    external fun getDurationMs(deckIndex: Int): Long
    external fun getCurrentBpm(deckIndex: Int): Float

    // ── Recording ─────────────────────────────────────────────────────────────
    external fun startRecording(outputPath: String): Boolean
    external fun stopRecording()
}
