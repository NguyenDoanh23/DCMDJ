#include <jni.h>
#include <memory>
#include "engine/AudioEngine.h"

// Singleton engine instance
static std::unique_ptr<dcmdj::AudioEngine> gEngine;

extern "C" {

// ── Lifecycle ─────────────────────────────────────────────────────────────────
JNIEXPORT jboolean JNICALL
Java_com_dcmdj_app_audio_AudioEngine_create(JNIEnv*, jobject) {
    gEngine = std::make_unique<dcmdj::AudioEngine>();
    return gEngine->start() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_destroy(JNIEnv*, jobject) {
    if (gEngine) {
        gEngine->stop();
        gEngine.reset();
    }
}

// ── Deck control ──────────────────────────────────────────────────────────────
JNIEXPORT jboolean JNICALL
Java_com_dcmdj_app_audio_AudioEngine_loadTrack(
    JNIEnv* env, jobject, jint deckIndex, jstring filePath, jint sampleRate)
{
    if (!gEngine) return JNI_FALSE;
    const char* path = env->GetStringUTFChars(filePath, nullptr);
    bool ok = gEngine->loadTrack(deckIndex, path, sampleRate);
    env->ReleaseStringUTFChars(filePath, path);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_play(JNIEnv*, jobject, jint deckIndex) {
    if (gEngine) gEngine->play(deckIndex);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_pause(JNIEnv*, jobject, jint deckIndex) {
    if (gEngine) gEngine->pause(deckIndex);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_seek(JNIEnv*, jobject, jint deckIndex, jlong positionMs) {
    if (gEngine) gEngine->seek(deckIndex, positionMs);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setCue(JNIEnv*, jobject, jint deckIndex, jlong positionMs) {
    if (gEngine) gEngine->setCue(deckIndex, positionMs);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_jumpToCue(JNIEnv*, jobject, jint deckIndex) {
    if (gEngine) gEngine->jumpToCue(deckIndex);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setPitchPercent(
    JNIEnv*, jobject, jint deckIndex, jfloat pitchPercent)
{
    if (gEngine) gEngine->setPitchPercent(deckIndex, pitchPercent);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setBpm(JNIEnv*, jobject, jint deckIndex, jfloat bpm) {
    if (gEngine) gEngine->setBpm(deckIndex, bpm);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_syncToBpm(
    JNIEnv*, jobject, jint deckIndex, jfloat targetBpm)
{
    if (gEngine) gEngine->syncToBpm(deckIndex, targetBpm);
}

// ── Mixer ─────────────────────────────────────────────────────────────────────
JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setCrossfader(JNIEnv*, jobject, jfloat value) {
    if (gEngine) gEngine->setCrossfader(value);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setGain(JNIEnv*, jobject, jint deckIndex, jfloat gain) {
    if (gEngine) gEngine->setGain(deckIndex, gain);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setMasterGain(JNIEnv*, jobject, jfloat gain) {
    if (gEngine) gEngine->setMasterGain(gain);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setFilterMix(JNIEnv*, jobject, jfloat value) {
    if (gEngine) gEngine->setFilterMix(value);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setFilterMixEnabled(JNIEnv*, jobject, jboolean enabled) {
    if (gEngine) gEngine->setFilterMixEnabled(enabled == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setFilterMixResonance(JNIEnv*, jobject, jfloat q) {
    if (gEngine) gEngine->setFilterMixResonance(q);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setEqBand(
    JNIEnv*, jobject, jint deckIndex, jint band, jfloat gain) {
    if (gEngine) gEngine->setEqBand(deckIndex, band, gain);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setHotCue(
    JNIEnv*, jobject, jint deckIndex, jint slot, jlong positionMs) {
    if (gEngine) gEngine->setHotCue(deckIndex, slot, positionMs);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_jumpToHotCue(
    JNIEnv*, jobject, jint deckIndex, jint slot) {
    if (gEngine) gEngine->jumpToHotCue(deckIndex, slot);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_clearHotCue(
    JNIEnv*, jobject, jint deckIndex, jint slot) {
    if (gEngine) gEngine->clearHotCue(deckIndex, slot);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setLoopIn(
    JNIEnv*, jobject, jint deckIndex, jlong positionMs) {
    if (gEngine) gEngine->setLoopIn(deckIndex, positionMs);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setLoopOut(
    JNIEnv*, jobject, jint deckIndex, jlong positionMs) {
    if (gEngine) gEngine->setLoopOut(deckIndex, positionMs);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_toggleLoop(
    JNIEnv*, jobject, jint deckIndex) {
    if (gEngine) gEngine->toggleLoop(deckIndex);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setAutoLoop(
    JNIEnv*, jobject, jint deckIndex, jfloat beats) {
    if (gEngine) gEngine->setAutoLoop(deckIndex, beats);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setFxEnabled(
    JNIEnv*, jobject, jint deckIndex, jboolean enabled)
{
    if (gEngine) gEngine->setFxEnabled(deckIndex, enabled == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setFxType(
    JNIEnv*, jobject, jint deckIndex, jint fxType)
{
    if (gEngine) gEngine->setFxType(deckIndex, fxType);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setFxActive(
    JNIEnv*, jobject, jint deckIndex, jboolean active)
{
    if (gEngine) gEngine->setFxActive(deckIndex, active == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setFxBpm(
    JNIEnv*, jobject, jint deckIndex, jfloat bpm)
{
    if (gEngine) gEngine->setFxBpm(deckIndex, bpm);
}

// ── Combo FX (XY Pad) ────────────────────────────────────────────────────────
JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setComboFxTypeX(
    JNIEnv*, jobject, jint deckIndex, jint fxType)
{
    if (gEngine) gEngine->setComboFxTypeX(deckIndex, fxType);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setComboFxTypeY(
    JNIEnv*, jobject, jint deckIndex, jint fxType)
{
    if (gEngine) gEngine->setComboFxTypeY(deckIndex, fxType);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setComboFxActive(
    JNIEnv*, jobject, jint deckIndex, jboolean active)
{
    if (gEngine) gEngine->setComboFxActive(deckIndex, active == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setComboFxPosition(
    JNIEnv*, jobject, jint deckIndex, jfloat x, jfloat y)
{
    if (gEngine) gEngine->setComboFxPosition(deckIndex, x, y);
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_setComboFxBpm(
    JNIEnv*, jobject, jint deckIndex, jfloat bpm)
{
    if (gEngine) gEngine->setComboFxBpm(deckIndex, bpm);
}

// ── Query ─────────────────────────────────────────────────────────────────────
JNIEXPORT jlong JNICALL
Java_com_dcmdj_app_audio_AudioEngine_getPositionMs(JNIEnv*, jobject, jint deckIndex) {
    return gEngine ? gEngine->getPositionMs(deckIndex) : 0LL;
}

JNIEXPORT jlong JNICALL
Java_com_dcmdj_app_audio_AudioEngine_getDurationMs(JNIEnv*, jobject, jint deckIndex) {
    return gEngine ? gEngine->getDurationMs(deckIndex) : 0LL;
}

JNIEXPORT jfloat JNICALL
Java_com_dcmdj_app_audio_AudioEngine_getCurrentBpm(JNIEnv*, jobject, jint deckIndex) {
    return gEngine ? gEngine->getCurrentBpm(deckIndex) : 0.f;
}

// ── Recording ─────────────────────────────────────────────────────────────────
JNIEXPORT jboolean JNICALL
Java_com_dcmdj_app_audio_AudioEngine_startRecording(
    JNIEnv* env, jobject, jstring outputPath)
{
    if (!gEngine) return JNI_FALSE;
    const char* path = env->GetStringUTFChars(outputPath, nullptr);
    bool ok = gEngine->startRecording(path);
    env->ReleaseStringUTFChars(outputPath, path);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_dcmdj_app_audio_AudioEngine_stopRecording(JNIEnv*, jobject) {
    if (gEngine) gEngine->stopRecording();
}

} // extern "C"
