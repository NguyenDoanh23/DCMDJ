#pragma once
#include <oboe/Oboe.h>
#include <memory>
#include <atomic>
#include "DeckPlayer.h"
#include "Mixer.h"

namespace dcmdj {

/**
 * Top-level audio engine.
 * Owns the Oboe stream, two DeckPlayers, and the Mixer.
 * Called from JNI on the main thread; audio callback runs on the audio thread.
 */
class AudioEngine : public oboe::AudioStreamDataCallback,
                    public oboe::AudioStreamErrorCallback {
public:
    AudioEngine();
    ~AudioEngine();

    bool start();
    void stop();

    // Deck control
    bool loadTrack(int deckIndex, const char* filePath, int sampleRate);
    void play(int deckIndex);
    void pause(int deckIndex);
    void seek(int deckIndex, int64_t positionMs);
    void setCue(int deckIndex, int64_t positionMs);
    void jumpToCue(int deckIndex);
    void setPitchPercent(int deckIndex, float pitchPercent);
    void setBpm(int deckIndex, float bpm);
    void syncToBpm(int deckIndex, float targetBpm);

    // Mixer
    void setCrossfader(float value);
    void setGain(int deckIndex, float gain);
    void setMasterGain(float gain);
    void setFilterMix(float value);
    void setFilterMixEnabled(bool enabled);
    void setFilterMixResonance(float q);
    void setFxEnabled(int deckIndex, bool enabled);
    void setEqBand(int deckIndex, int band, float gain);

    // Pad FX
    void setFxType(int deckIndex, int fxType);
    void setFxActive(int deckIndex, bool active);
    void setFxBpm(int deckIndex, float bpm);

    // Combo FX (XY Pad)
    void setComboFxTypeX(int deckIndex, int fxType);
    void setComboFxTypeY(int deckIndex, int fxType);
    void setComboFxActive(int deckIndex, bool active);
    void setComboFxPosition(int deckIndex, float x, float y);
    void setComboFxBpm(int deckIndex, float bpm);

    // Hot cues
    void setHotCue(int deckIndex, int slot, int64_t positionMs);
    void jumpToHotCue(int deckIndex, int slot);
    void clearHotCue(int deckIndex, int slot);

    // Loop
    void setLoopIn(int deckIndex, int64_t positionMs);
    void setLoopOut(int deckIndex, int64_t positionMs);
    void toggleLoop(int deckIndex);
    void setAutoLoop(int deckIndex, float beats);

    // Query
    int64_t getPositionMs(int deckIndex) const;
    int64_t getDurationMs(int deckIndex) const;
    float   getCurrentBpm(int deckIndex) const;

    // Recording
    bool startRecording(const char* outputPath);
    void stopRecording();

    // Oboe callbacks
    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* stream,
        void* audioData,
        int32_t numFrames) override;

    void onErrorAfterClose(
        oboe::AudioStream* stream,
        oboe::Result error) override;

private:
    bool openStream();
    void closeStream();

    std::shared_ptr<oboe::AudioStream> mStream;
    std::unique_ptr<DeckPlayer>        mDeckA;
    std::unique_ptr<DeckPlayer>        mDeckB;
    std::unique_ptr<Mixer>             mMixer;

    std::atomic<bool> mIsRunning{false};
    int32_t           mSampleRate{48000};
    int32_t           mChannelCount{2};
    int32_t           mFramesPerBurst{256};
};

} // namespace dcmdj
