# SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
# SPDX-License-Identifier: Apache-2.0

# R8 keep rules of the release build. Compose, kotlinx.serialization, Retrofit, OkHttp,
# MapLibre and WorkManager ship their own consumer rules; the rules below only cover what the app itself
# reaches by reflection or generic signatures. The CI job uploads mapping.txt as an artifact, so a stack
# trace from the phone can be read (retrace).

# Generic signatures (Retrofit reads Response<ResponseBody> and suspend continuations), annotations
# (Retrofit's @GET/@Query, kotlinx.serialization) and inner-class data.
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*, AnnotationDefault

# Retrofit builds GarminApi with a Proxy: the interface and its annotated methods must stay.
-keep,allowobfuscation interface io.github.saltboard.data.network.GarminApi
-keepclassmembers,allowobfuscation interface io.github.saltboard.data.network.GarminApi {
    @retrofit2.http.* <methods>;
}

# The app's @Serializable classes (API models, navigation routes, stored JSON such as the activity
# index and parsed FIT runs). Navigation looks route serializers up from a KClass at runtime, so the
# classes keep their names, members, companions and generated serializers. Models are small; the size
# this costs is negligible next to the libraries.
-keep @kotlinx.serialization.Serializable class io.github.saltboard.** { *; }
-keep class io.github.saltboard.**$$serializer { *; }
-keepclassmembers class io.github.saltboard.** {
    *** Companion;
}

# Readable stack traces from the phone (file and line numbers; class names via mapping.txt).
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
