#pragma once
#include <vector>
#include <atomic>
#include <mutex>
#include <string>
#include <cstdint>
#include "../dsp/PadFxProcessor.h"
#include "../dsp/ComboFxProcessor.h"

namespace dcmdj {

class DeckPlayer {
public:
    explicit DeckPlayer(int deckIndex);
    ~DeckPlayer() = default;

    bool loadFile(const char* filePath, int sampleRate);

    void play();
    void pause();
    void seek(int64_t positionMs);
    void setCue(int64_t positionMs);
    void jumpToCue();

    void setPitchPercent(float percent);
    void setTargetBpm(float bpm);
    void syncToBpm(float targetBpm);
    void setFxEnabled(bool enabled);

    // Pad FX
    void setFxType(int fxType);
    void setFxActive(bool active);
    void setFxBpm(float bpm);

    // Combo FX (XY Pad)
    void setComboFxTypeX(int fxType);
    void setComboFxTypeY(int fxType);
    void setComboFxActive(bool active);
    void setComboFxPosition(float x, float y);
    void setComboFxBpm(float bpm);

    // Hot cues (8 slots A-H)
    void setHotCue(int slot, int64_t positionMs);
    void jumpToHotCue(int slot);
    void clearHotCue(int slot);
    int64_t getHotCueMs(int slot) const;

    // Loop
    void setLoopIn(int64_t positionMs);
    void setLoopOut(int64_t positionMs);
    void toggleLoop();
    void setAutoLoop(float beats);  // 0.5, 1, 2, 4, 8
    bool isLooping() const { return mLoopActive.load(); }

    // Called from audio thread
    void render(float* outputBuffer, int32_t numFrames, int32_t sampleRate);

    int64_t getPositionMs() const;
    int64_t getDurationMs() const;
    float   getCurrentBpm() const;
    bool    isLoaded() const { return mIsLoaded.load(); }

private:
    int   mDeckIndex;
    int   mFileSampleRate{44100};

    mutable std::mutex   mPcmMutex;
    std::vector<float>   mPcmData;           // interleaved stereo float
    std::atomic<bool>    mIsLoaded{false};
    std::atomic<int64_t> mReadPosition{0};
    std::atomic<bool>    mIsPlaying{false};
    std::atomic<float>   mPlaybackRate{1.f};
    std::atomic<int64_t> mCuePosition{0};
    std::atomic<bool>    mFxEnabled{false};

    float mOriginalBpm{0.f};
    float mCurrentBpm{0.f};
    float mFractionalPos{0.f};

    // Hot cues: 8 slots, -1 = not set
    static constexpr int HOT_CUE_COUNT = 8;
    std::atomic<int64_t> mHotCues[HOT_CUE_COUNT];  // position in stereo samples

    // Loop
    std::atomic<int64_t> mLoopInSample{-1};
    std::atomic<int64_t> mLoopOutSample{-1};
    std::atomic<bool>    mLoopActive{false};

    // Pad FX processor
    PadFxProcessor mPadFx;

    // Combo FX processor (XY Pad)
    ComboFxProcessor mComboFx;
};

} // namespace dcmdj
