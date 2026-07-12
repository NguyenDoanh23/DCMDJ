# Keep JNI bridge
-keep class com.dcmdj.app.audio.AudioEngine { *; }

# Keep Hilt generated classes
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }

# Keep Compose
-keep class androidx.compose.** { *; }
