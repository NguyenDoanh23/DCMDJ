# DCMDJ — Android DJ App

Mobile DJ app for Android. Landscape-only, low-latency audio, professional DJ layout.

## Tech Stack

| Layer | Technology |
|-------|-----------|
| UI | Kotlin + Jetpack Compose |
| Audio engine | Oboe / AAudio (C++) |
| DSP / FX | C++17 native |
| DI | Hilt |
| Architecture | MVVM + StateFlow |

## Layout Structure

```
┌─────────────────────────────────────────────────────────────┐
│  TopBar: [LIBRARY]          DCMDJ          [● RECORD]       │
├──────────────────────────┬──────────────────────────────────┤
│  TrackHeader A           │  TrackHeader B                   │
│  title | BPM | key       │  title | BPM | key               │
│  elapsed / remain | sync │  elapsed / remain | sync         │
├──────────────────────────┴──────────────────────────────────┤
│  Mini Waveform A (overview) │ Mini Waveform B (overview)    │
├─────────────────────────────────────────────────────────────┤
│                                                             │
│   ══════ Waveform A (top) ══════════════════════════════    │
│                          │ playhead                         │
│   ══════ Waveform B (bottom, flipped) ══════════════════    │
│                                                             │
│   Features: beat grid, bar markers, cue markers,           │
│   phrase labels, energy colour, zoom, scroll, tap-to-seek  │
├──────────────────┬──────────────────────┬───────────────────┤
│  Deck Controls A │   Mix Controls       │  Deck Controls B  │
│  [CUE] [▶/‖] [SYNC] │ [PHRASE][FILTER] │ [SYNC] [▶/‖] [CUE]│
│                  │ [FX A]  [FX B]       │                   │
│                  │ MAN FILT PHR AUTO    │                   │
├──────────────────┴──────────────────────┴───────────────────┤
│  Bottom Mixer                                               │
│  [Gain A] ══════════ Crossfader ══════════ [Gain B]        │
│  [Master]       [Filter Mix LP ──── HP]    [HPH]           │
└─────────────────────────────────────────────────────────────┘
```

## Project Structure

```
app/src/main/
├── java/com/dcmdj/app/
│   ├── DJApplication.kt          # Hilt app, loads native lib
│   ├── MainActivity.kt           # Single activity, landscape
│   ├── audio/
│   │   ├── AudioEngine.kt        # JNI bridge (Kotlin object)
│   │   └── AudioEngineService.kt # Foreground service
│   ├── domain/model/
│   │   └── DJModels.kt           # Track, DeckState, MixState, etc.
│   ├── ui/
│   │   ├── theme/
│   │   │   ├── Theme.kt          # Dark DJ colour palette
│   │   │   └── Typography.kt     # Monospace DJ typography
│   │   ├── viewmodel/
│   │   │   └── DJViewModel.kt    # All UI state + audio actions
│   │   ├── screen/
│   │   │   └── DJMainScreen.kt   # Root layout composable
│   │   └── components/
│   │       ├── DJTopBar.kt       # Library + Record buttons
│   │       ├── TrackHeader.kt    # Title, BPM, Key, Time, Sync
│   │       ├── MiniWaveform.kt   # Overview waveform strip
│   │       ├── DualWaveformView.kt # Main A/B waveform + playhead
│   │       ├── DeckControls.kt   # CUE / Play-Pause / SYNC
│   │       ├── MixControls.kt    # Phrase, Filter, FX, Transition
│   │       ├── BottomMixer.kt    # Crossfader, gains, master
│   │       └── LibraryPanel.kt   # Slide-up track browser
└── cpp/
    ├── CMakeLists.txt
    ├── jni/
    │   └── AudioEngineJNI.cpp    # JNI entry points
    ├── engine/
    │   ├── AudioEngine.h/.cpp    # Oboe stream + deck/mixer owner
    │   ├── DeckPlayer.h/.cpp     # PCM playback, pitch, BPM sync
    │   └── Mixer.h/.cpp          # Crossfader, gains, filter, WAV rec
    ├── dsp/
    │   ├── FilterEffect.h/.cpp   # Biquad LP/HP/BP filter
    │   ├── PitchShifter.h/.cpp   # Phase-vocoder stub
    │   ├── BpmDetector.h/.cpp    # Autocorrelation BPM detection
    │   └── FxChain.h/.cpp        # HP + echo FX chain
    └── analysis/
        ├── WaveformAnalyzer.h/.cpp  # RMS waveform overview
        └── BeatGridAnalyzer.h/.cpp  # Beat grid from BPM
```

## Requirements

- Android Studio Hedgehog or newer
- NDK 26+
- CMake 3.22+
- Android device API 26+ (AAudio requirement)
- `minSdk 26`, `targetSdk 35`

## Build

1. Open project in Android Studio
2. Let Gradle sync (downloads Oboe via Maven)
3. Build → Run on a physical device (emulator has no low-latency audio)

## TODO / Next Steps

- [ ] Integrate audio decoder (dr_mp3 / dr_wav or MediaCodec)
- [ ] Complete phase-vocoder pitch shifter
- [ ] Beat-accurate phrase sync algorithm
- [ ] Waveform colour by frequency band (FFT per frame)
- [ ] Hot cue pads (8 per deck)
- [ ] Loop in/out controls
- [ ] Headphone monitoring (secondary audio output)
- [ ] Auto-mix algorithm
- [ ] Key detection (Krumhansl–Schmuckler)
