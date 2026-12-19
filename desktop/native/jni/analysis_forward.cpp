// Forwards the desktop facade's JNI symbols to Android's analyser bridge.
//
// There is one analyser implementation: `app/src/main/cpp`. Its JNI entry
// points encode Android's package, so these three wrappers give the desktop's
// `com.music.bitchord.playback.smart.TrackFeatures` the names the JVM asks a
// loaded library for. The signatures are identical, so nothing is translated.

#include <jni.h>

extern "C" {
jstring Java_moe_rukamori_archivetune_playback_smart_TrackFeatures_nativeAnalyze(
    JNIEnv* env, jclass clazz, jfloatArray samples, jdouble sample_rate, jdouble duration);
jdouble Java_moe_rukamori_archivetune_playback_smart_TrackFeatures_nativeSampleRate(
    JNIEnv* env, jclass clazz);
jfloatArray Java_moe_rukamori_archivetune_playback_smart_TrackFeatures_nativeResample(
    JNIEnv* env, jclass clazz, jfloatArray samples, jdouble input_rate, jdouble output_rate);

JNIEXPORT jstring JNICALL
Java_com_music_bitchord_playback_smart_TrackFeatures_nativeAnalyze(
    JNIEnv* env, jclass clazz, jfloatArray samples, jdouble sample_rate, jdouble duration) {
  return Java_moe_rukamori_archivetune_playback_smart_TrackFeatures_nativeAnalyze(
      env, clazz, samples, sample_rate, duration);
}

JNIEXPORT jdouble JNICALL
Java_com_music_bitchord_playback_smart_TrackFeatures_nativeSampleRate(JNIEnv* env, jclass clazz) {
  return Java_moe_rukamori_archivetune_playback_smart_TrackFeatures_nativeSampleRate(env, clazz);
}

JNIEXPORT jfloatArray JNICALL
Java_com_music_bitchord_playback_smart_TrackFeatures_nativeResample(
    JNIEnv* env, jclass clazz, jfloatArray samples, jdouble input_rate, jdouble output_rate) {
  return Java_moe_rukamori_archivetune_playback_smart_TrackFeatures_nativeResample(
      env, clazz, samples, input_rate, output_rate);
}
}
