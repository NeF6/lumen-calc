# ML Kit Text Recognition uses manifest metadata + reflection; keep it intact if R8 is re-enabled.
-keep class com.google.mlkit.** { *; }
-keep class com.google.firebase.components.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_bundled_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.android.gms.vision.text.** { *; }
-keepclassmembers class * implements com.google.firebase.components.ComponentRegistrar { *; }
