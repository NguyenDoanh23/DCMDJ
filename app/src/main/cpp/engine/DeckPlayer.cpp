// All C++ STL includes first to avoid extern "C" linkage conflicts
#include <cmath>
#include <cstring>
#include <string>
#include <algorithm>
#include <thread>
#include <mutex>

#include "DeckPlayer.h"
#include "../codec/AudioDecoder.h"
#include <android/log.h>

#define LOG_TAG "DeckPlayer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace dcmdj {

DeckPlayer::DeckPlayer(int deckIndex) : mDeckIndex(deckIndex) {
    for (int i = 0; i < HOT_CUE_COUNT; ++i) mHotCues[i] = -1;
    mPadFx.setup(48000);   // default sample rate, updated on loadFile
    mComboFx.setup(48000);
}

bool DeckPlayer::loadFile(const char* filePath, int sampleRate) {
    // Empty path = unload
    if (!filePath || filePath[0] == '\0') {
        std::lock_guard<std::mutex> lock(mPcmMutex);
        mPcmData.clear();
        mReadPosition  = 0;
        mFractionalPos = 0.f;
        mIsPlaying     = false;
        mIsLoaded      = false;
        LOGI("Deck %d: unloaded", mDeckIndex);
        return true;
    }

    LOGI("Deck %d: loading %s", mDeckIndex, filePath);

    // Decode audio file using dr_libs
    auto result = AudioDecoder::decode(filePath, sampleRate);

    if (!result.ok) {
        LOGE("Deck %d: decode FAILED for %s — %s",
             mDeckIndex, filePath, result.error.c_str());
        // Do NOT use silent buffer — keep previous track or empty
        mIsLoaded = false;
        return false;
    }

    if (result.pcmStereo.empty()) {
        LOGE("Deck %d: decode returned empty PCM for %s", mDeckIndex, filePath);
        mIsLoaded = false;
        return false;
    }

    // Swap PCM data safely
    {
        std::lock_guard<std::mutex> lock(mPcmMutex);
        mFileSampleRate = result.sampleRate;
        mPcmData        = std::move(result.pcmStereo);
        mReadPosition   = 0;
        mFractionalPos  = 0.f;
        mIsPlaying      = false;
        mIsLoaded       = true;
    }

    // Re-init PadFx with actual sample rate
    mPadFx.setup(result.sampleRate);
    mComboFx.setup(result.sampleRate);

    LOGI("Deck %d: LOADED %s — %lld ms, %d Hz, %zu stereo samples",
         mDeckIndex, filePath,
         (long long)result.durationMs, result.sampleRate, mPcmData.size());
    return true;
}

void DeckPlayer::play() {
    if (!mIsLoaded) {
        LOGE("Deck %d: play() called but no track loaded", mDeckIndex);
        return;
    }
    LOGI("Deck %d: play", mDeckIndex);
    mIsPlaying = true;
}

void DeckPlayer::pause() {
    LOGI("Deck %d: pause", mDeckIndex);
    mIsPlaying = false;
}

void DeckPlayer::seek(int64_t positionMs) {
    std::lock_guard<std::mutex> lock(mPcmMutex);
    if (mPcmData.empty()) return;
    int64_t samplePos = (positionMs * mFileSampleRate / 1000LL) * 2;
    samplePos = std::max(int64_t{0},
        std::min(samplePos, static_cast<int64_t>(mPcmData.size()) - 2));
    mReadPosition  = samplePos;
    mFractionalPos = 0.f;
}

void DeckPlayer::setCue(int64_t positionMs) {
    mCuePosition = (positionMs * mFileSampleRate / 1000LL) * 2;
}

void DeckPlayer::jumpToCue() {
    mReadPosition  = mCuePosition.load();
    mFractionalPos = 0.f;
}

void DeckPlayer::setPitchPercent(float percent) {
    mPlaybackRate = 1.f + (percent / 100.f);
    if (mOriginalBpm > 0.f) {
        mCurrentBpm = mOriginalBpm * mPlaybackRate.load();
    }
}

void DeckPlayer::setTargetBpm(float bpm) {
    mOriginalBpm = bpm;
    mCurrentBpm  = bpm;
}

void DeckPlayer::syncToBpm(float targetBpm) {
    if (mOriginalBpm <= 0.f) return;
    mPlaybackRate = targetBpm / mOriginalBpm;
    mCurrentBpm   = targetBpm;
}

void DeckPlayer::setFxEnabled(bool enabled) { mFxEnabled = enabled; }

void DeckPlayer::setFxType(int fxType) {
    mPadFx.setType(static_cast<PadFxType>(fxType));
}

void DeckPlayer::setFxActive(bool active) {
    mPadFx.setActive(active);
}

void DeckPlayer::setFxBpm(float bpm) {
    mPadFx.setBpm(bpm);
}

// ── Hot Cues ──────────────────────────────────────────────────────────────────
void DeckPlayer::setHotCue(int slot, int64_t positionMs) {
    if (slot < 0 || slot >= HOT_CUE_COUNT) return;
    mHotCues[slot] = (positionMs * mFileSampleRate / 1000LL) * 2;
    LOGI("Deck %d: hot cue %d set at %lld ms", mDeckIndex, slot, (long long)positionMs);
}

void DeckPlayer::jumpToHotCue(int slot) {
    if (slot < 0 || slot >= HOT_CUE_COUNT) return;
    int64_t pos = mHotCues[slot].load();
    if (pos >= 0) {
        mReadPosition  = pos;
        mFractionalPos = 0.f;
        mIsPlaying     = true;
        LOGI("Deck %d: jump to hot cue %d", mDeckIndex, slot);
    }
}

void DeckPlayer::clearHotCue(int slot) {
    if (slot < 0 || slot >= HOT_CUE_COUNT) return;
    mHotCues[slot] = -1;
}

int64_t DeckPlayer::getHotCueMs(int slot) const {
    if (slot < 0 || slot >= HOT_CUE_COUNT) return -1;
    int64_t pos = mHotCues[slot].load();
    if (pos < 0 || mFileSampleRate == 0) return -1;
    return (pos / 2) * 1000LL / mFileSampleRate;
}

// ── Loop ──────────────────────────────────────────────────────────────────────
void DeckPlayer::setLoopIn(int64_t positionMs) {
    mLoopInSample = (positionMs * mFileSampleRate / 1000LL) * 2;
    LOGI("Deck %d: loop in at %lld ms", mDeckIndex, (long long)positionMs);
}

void DeckPlayer::setLoopOut(int64_t positionMs) {
    mLoopOutSample = (positionMs * mFileSampleRate / 1000LL) * 2;
    mLoopActive = true;
    LOGI("Deck %d: loop out at %lld ms, loop active", mDeckIndex, (long long)positionMs);
}

void DeckPlayer::toggleLoop() {
    mLoopActive = !mLoopActive.load();
    LOGI("Deck %d: loop %s", mDeckIndex, mLoopActive.load() ? "ON" : "OFF");
}

void DeckPlayer::setAutoLoop(float beats) {
    if (mCurrentBpm <= 0.f || mFileSampleRate == 0) return;
    float beatMs = 60000.f / mCurrentBpm;
    float loopMs = beats * beatMs;
    int64_t pos = mReadPosition.load();
    mLoopInSample  = pos;
    mLoopOutSample = pos + static_cast<int64_t>(loopMs * mFileSampleRate / 1000.f) * 2;
    mLoopActive    = true;
    LOGI("Deck %d: auto loop %.1f beats (%.0f ms)", mDeckIndex, beats, loopMs);
}

// ── Audio thread render ───────────────────────────────────────────────────────
void DeckPlayer::render(float* outputBuffer, int32_t numFrames, int32_t /*sampleRate*/) {
    if (!mIsPlaying) {
        std::memset(outputBuffer, 0, numFrames * 2 * sizeof(float));
        return;
    }

    // Try-lock: if main thread is swapping PCM data, output silence this burst
    std::unique_lock<std::mutex> lock(mPcmMutex, std::try_to_lock);
    if (!lock.owns_lock() || mPcmData.empty()) {
        std::memset(outputBuffer, 0, numFrames * 2 * sizeof(float));
        return;
    }

    const float   rate         = mPlaybackRate.load();
    const int64_t totalSamples = static_cast<int64_t>(mPcmData.size());
    int64_t       pos          = mReadPosition.load();

    for (int frame = 0; frame < numFrames; ++frame) {
        int64_t idx0 = (pos / 2) * 2;
        int64_t idx1 = idx0 + 2;

        if (idx0 >= totalSamples - 2) {
            std::memset(outputBuffer + frame * 2, 0,
                        (numFrames - frame) * 2 * sizeof(float));
            mIsPlaying = false;
            LOGI("Deck %d: end of track", mDeckIndex);
            break;
        }

        float t = mFractionalPos;
        outputBuffer[frame * 2]     = mPcmData[idx0]     + t * (mPcmData[idx1]     - mPcmData[idx0]);
        outputBuffer[frame * 2 + 1] = mPcmData[idx0 + 1] + t * (mPcmData[idx1 + 1] - mPcmData[idx0 + 1]);

        mFractionalPos += rate;
        int64_t advance = static_cast<int64_t>(mFractionalPos);
        mFractionalPos -= static_cast<float>(advance);
        pos += advance * 2;

        // Loop: jump back to loop in when reaching loop out
        if (mLoopActive.load()) {
            int64_t loopOut = mLoopOutSample.load();
            int64_t loopIn  = mLoopInSample.load();
            if (loopOut > loopIn && pos >= loopOut) {
                pos = loopIn;
            }
        }
    }

    mReadPosition = pos;

    // Apply Pad FX after rendering raw PCM
    mPadFx.process(outputBuffer, numFrames);

    // Apply Combo FX (XY Pad) after Pad FX
    mComboFx.process(outputBuffer, numFrames);
}

int64_t DeckPlayer::getPositionMs() const {
    if (mFileSampleRate == 0) return 0;
    return (mReadPosition.load() / 2) * 1000LL / mFileSampleRate;
}

int64_t DeckPlayer::getDurationMs() const {
    if (mFileSampleRate == 0 || mPcmData.empty()) return 0;
    return (static_cast<int64_t>(mPcmData.size()) / 2) * 1000LL / mFileSampleRate;
}

float DeckPlayer::getCurrentBpm() const { return mCurrentBpm; }

// ── Combo FX (XY Pad) ────────────────────────────────────────────────────────
void DeckPlayer::setComboFxTypeX(int fxType) {
    mComboFx.setTypeX(static_cast<ComboFxType>(fxType));
}

void DeckPlayer::setComboFxTypeY(int fxType) {
    mComboFx.setTypeY(static_cast<ComboFxType>(fxType));
}

void DeckPlayer::setComboFxActive(bool active) {
    mComboFx.setActive(active);
}

void DeckPlayer::setComboFxPosition(float x, float y) {
    mComboFx.setPosition(x, y);
}

void DeckPlayer::setComboFxBpm(float bpm) {
    mComboFx.setBpm(bpm);
}

} // namespace dcmdj
