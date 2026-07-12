#include "AudioEngine.h"
#include <android/log.h>

#define LOG_TAG "DCMDJEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace dcmdj {

AudioEngine::AudioEngine() {
    mDeckA = std::make_unique<DeckPlayer>(0);
    mDeckB = std::make_unique<DeckPlayer>(1);
    mMixer = std::make_unique<Mixer>();
}

AudioEngine::~AudioEngine() {
    stop();
}

bool AudioEngine::start() {
    if (!openStream()) return false;
    mIsRunning = true;
    LOGI("AudioEngine started. SR=%d, burst=%d", mSampleRate, mFramesPerBurst);
    return true;
}

void AudioEngine::stop() {
    mIsRunning = false;
    closeStream();
}

bool AudioEngine::openStream() {
    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output);
    builder.setPerformanceMode(oboe::PerformanceMode::LowLatency);
    builder.setSharingMode(oboe::SharingMode::Exclusive);
    builder.setFormat(oboe::AudioFormat::Float);
    builder.setChannelCount(oboe::ChannelCount::Stereo);
    builder.setDataCallback(this);
    builder.setErrorCallback(this);

    oboe::Result result = builder.openStream(mStream);
    if (result != oboe::Result::OK) {
        LOGE("Failed to open stream: %s", oboe::convertToText(result));
        return false;
    }

    mSampleRate     = mStream->getSampleRate();
    mFramesPerBurst = mStream->getFramesPerBurst();
    mStream->setBufferSizeInFrames(mFramesPerBurst * 2);

    result = mStream->requestStart();
    if (result != oboe::Result::OK) {
        LOGE("Failed to start stream: %s", oboe::convertToText(result));
        return false;
    }
    return true;
}

void AudioEngine::closeStream() {
    if (mStream) {
        mStream->requestStop();
        mStream->close();
        mStream.reset();
    }
}

// ── Audio callback (runs on high-priority audio thread) ──────────────────────
oboe::DataCallbackResult AudioEngine::onAudioReady(
    oboe::AudioStream* /*stream*/,
    void* audioData,
    int32_t numFrames)
{
    auto* output = static_cast<float*>(audioData);
    const int totalSamples = numFrames * mChannelCount;

    // Render each deck into its own buffer
    static thread_local std::vector<float> bufA, bufB;
    bufA.resize(totalSamples, 0.f);
    bufB.resize(totalSamples, 0.f);

    mDeckA->render(bufA.data(), numFrames, mSampleRate);
    mDeckB->render(bufB.data(), numFrames, mSampleRate);

    // Mix into output
    mMixer->process(bufA.data(), bufB.data(), output, numFrames, mChannelCount);

    return oboe::DataCallbackResult::Continue;
}

void AudioEngine::onErrorAfterClose(oboe::AudioStream* /*stream*/, oboe::Result error) {
    LOGE("Stream error: %s — restarting", oboe::convertToText(error));
    openStream();
}

// ── Deck control ──────────────────────────────────────────────────────────────
bool AudioEngine::loadTrack(int deckIndex, const char* filePath, int sampleRate) {
    auto* deck = (deckIndex == 0) ? mDeckA.get() : mDeckB.get();
    return deck->loadFile(filePath, sampleRate);
}

void AudioEngine::play(int deckIndex) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->play();
}

void AudioEngine::pause(int deckIndex) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->pause();
}

void AudioEngine::seek(int deckIndex, int64_t positionMs) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->seek(positionMs);
}

void AudioEngine::setCue(int deckIndex, int64_t positionMs) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setCue(positionMs);
}

void AudioEngine::jumpToCue(int deckIndex) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->jumpToCue();
}

void AudioEngine::setPitchPercent(int deckIndex, float pitchPercent) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setPitchPercent(pitchPercent);
}

void AudioEngine::setBpm(int deckIndex, float bpm) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setTargetBpm(bpm);
}

void AudioEngine::syncToBpm(int deckIndex, float targetBpm) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->syncToBpm(targetBpm);
}

int64_t AudioEngine::getPositionMs(int deckIndex) const {
    return ((deckIndex == 0) ? mDeckA : mDeckB)->getPositionMs();
}

int64_t AudioEngine::getDurationMs(int deckIndex) const {
    return ((deckIndex == 0) ? mDeckA : mDeckB)->getDurationMs();
}

float AudioEngine::getCurrentBpm(int deckIndex) const {
    return ((deckIndex == 0) ? mDeckA : mDeckB)->getCurrentBpm();
}

// ── Mixer ─────────────────────────────────────────────────────────────────────
void AudioEngine::setCrossfader(float value) { mMixer->setCrossfader(value); }
void AudioEngine::setGain(int deckIndex, float gain) { mMixer->setGain(deckIndex, gain); }
void AudioEngine::setMasterGain(float gain) { mMixer->setMasterGain(gain); }
void AudioEngine::setFilterMix(float value) { mMixer->setFilterMix(value); }
void AudioEngine::setFilterMixEnabled(bool enabled) { mMixer->setFilterMixEnabled(enabled); }
void AudioEngine::setFilterMixResonance(float q) { mMixer->setFilterMixResonance(q); }
void AudioEngine::setFxEnabled(int deckIndex, bool enabled) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setFxEnabled(enabled);
}
void AudioEngine::setEqBand(int deckIndex, int band, float gain) {
    mMixer->setEqBand(deckIndex, band, gain);
}

// Pad FX
void AudioEngine::setFxType(int deckIndex, int fxType) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setFxType(fxType);
}
void AudioEngine::setFxActive(int deckIndex, bool active) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setFxActive(active);
}
void AudioEngine::setFxBpm(int deckIndex, float bpm) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setFxBpm(bpm);
}

// Combo FX (XY Pad)
void AudioEngine::setComboFxTypeX(int deckIndex, int fxType) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setComboFxTypeX(fxType);
}
void AudioEngine::setComboFxTypeY(int deckIndex, int fxType) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setComboFxTypeY(fxType);
}
void AudioEngine::setComboFxActive(int deckIndex, bool active) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setComboFxActive(active);
}
void AudioEngine::setComboFxPosition(int deckIndex, float x, float y) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setComboFxPosition(x, y);
}
void AudioEngine::setComboFxBpm(int deckIndex, float bpm) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setComboFxBpm(bpm);
}

void AudioEngine::setHotCue(int deckIndex, int slot, int64_t positionMs) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setHotCue(slot, positionMs);
}
void AudioEngine::jumpToHotCue(int deckIndex, int slot) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->jumpToHotCue(slot);
}
void AudioEngine::clearHotCue(int deckIndex, int slot) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->clearHotCue(slot);
}

void AudioEngine::setLoopIn(int deckIndex, int64_t positionMs) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setLoopIn(positionMs);
}
void AudioEngine::setLoopOut(int deckIndex, int64_t positionMs) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setLoopOut(positionMs);
}
void AudioEngine::toggleLoop(int deckIndex) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->toggleLoop();
}
void AudioEngine::setAutoLoop(int deckIndex, float beats) {
    ((deckIndex == 0) ? mDeckA : mDeckB)->setAutoLoop(beats);
}

// ── Recording ─────────────────────────────────────────────────────────────────
bool AudioEngine::startRecording(const char* outputPath) {
    mMixer->startRecording(outputPath);
    return true;
}

void AudioEngine::stopRecording() {
    mMixer->stopRecording();
}

} // namespace dcmdj
