-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations

# Gson & API models
-keep class com.mda.app.data.model.** { *; }
-keepclassmembers class com.mda.app.data.model.** { *; }
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-dontwarn com.google.gson.**

# Hilt & Dagger
-keep class * extends dagger.hilt.android.internal.managers.** { *; }
-keep class com.mda.app.MdaApplication_HiltComponents** { *; }
-keep class com.mda.app.DaggerMdaApplication_HiltComponents** { *; }
-dontwarn dagger.hilt.**

# Media3 & ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**

# Kotlin Coroutines
-keepclassmembers class kotlinx.coroutines.** { *; }
