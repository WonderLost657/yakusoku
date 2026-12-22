-dontobfuscate

-keep,allowoptimization class eu.kanade.**
-keep,allowoptimization class tachiyomi.**
-keep,allowoptimization class mihon.**

# Keep common dependencies used in extensions
-keep,allowoptimization class androidx.preference.** { public protected *; }
-keep,allowoptimization class android.content.** { *; }
-keep,allowoptimization class uy.kohesive.injekt.** { public protected *; }
-keep,allowoptimization class android.test.base.** { *; }
-keep,allowoptimization class kotlin.** { public protected *; }
-keep,allowoptimization class kotlinx.coroutines.** { public protected *; }
-keep,allowoptimization class kotlinx.serialization.** { public protected *; }
-keep,allowoptimization class okhttp3.** { public protected *; }
-keep,allowoptimization class okio.** { public protected *; }
-keep,allowoptimization class org.jsoup.** { public protected *; }
-keep,allowoptimization class rx.** { public protected *; }
-keep,allowoptimization class app.cash.quickjs.** { public protected *; }
-keep,allowoptimization class uy.kohesive.injekt.** { public protected *; }
-keep,allowoptimization class is.xyz.mpv.** { public protected *; }
-keep,allowoptimization class com.arthenica.** { public protected *; }

# Keep Zstandard runtime used by okhttp-zstd and extensions (OkioZstd was stripped/inlined by R8)
-keep class com.squareup.zstd.** { *; }

# Keep NanoHTTPD exposed by source-api for extensions
-keep class fi.iki.elonen.** { public protected *; }

# From extensions-lib
-keep class eu.kanade.tachiyomi.source.* { public protected *; }
-keep class eu.kanade.tachiyomi.animesource.** { public protected *; }
-keep class eu.kanade.tachiyomi.network.interceptor.RateLimitInterceptorKt { public protected *; }
-keep class eu.kanade.tachiyomi.network.interceptor.SpecificHostRateLimitInterceptorKt { public protected *; }
-keep class eu.kanade.tachiyomi.network.NetworkHelper { public protected *; }
-keep class eu.kanade.tachiyomi.network.OkHttpExtensionsKt { public protected *; }
-keep class eu.kanade.tachiyomi.network.RequestsKt { public protected *; }
-keep class eu.kanade.tachiyomi.network.JavaScriptEngine { public protected *; }
-keep class eu.kanade.tachiyomi.network.HttpException { public protected *; }
-keep class eu.kanade.tachiyomi.network.AndroidCookieJar { public protected *; }
-keep class eu.kanade.tachiyomi.network.ProgressListener { public protected *; }
-keep class eu.kanade.tachiyomi.network.ProgressResponseBody { public protected *; }
-keep class eu.kanade.tachiyomi.network.DohProvidersKt { public protected *; }
-keep class eu.kanade.tachiyomi.util.JsonExtensionsKt { public protected *; }
-keep class eu.kanade.tachiyomi.util.JsoupExtensionsKt { public protected *; }
-keep class eu.kanade.tachiyomi.util.RxExtensionKt { public protected *; }
-keep,allowoptimization class eu.kanade.tachiyomi.AppInfo { public protected *; }
-keep,allowoptimization class eu.kanade.tachiyomi.torrentutils.** { public protected *; }

##---------------Begin: proguard configuration for RxJava 1.x  ----------
-dontwarn sun.misc.**

-keepclassmembers class rx.internal.util.unsafe.*ArrayQueue*Field* {
   long producerIndex;
   long consumerIndex;
}

-keepclassmembers class rx.internal.util.unsafe.BaseLinkedQueueProducerNodeRef {
    rx.internal.util.atomic.LinkedQueueNode producerNode;
}

-keepclassmembers class rx.internal.util.unsafe.BaseLinkedQueueConsumerNodeRef {
    rx.internal.util.atomic.LinkedQueueNode consumerNode;
}

-dontnote rx.internal.util.PlatformDependent
##---------------End: proguard configuration for RxJava 1.x  ----------

##---------------Begin: proguard configuration for okhttp  ----------
-keepclasseswithmembers class okhttp3.MultipartBody$Builder { *; }
##---------------End: proguard configuration for okhttp  ----------

##---------------Begin: proguard configuration for kotlinx.serialization  ----------
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.** # core serialization annotations

# kotlinx-serialization-json specific. Add this if you have java.lang.NoClassDefFoundError kotlinx.serialization.json.JsonObjectSerializer
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class eu.kanade.**$$serializer { *; }
-keepclassmembers class eu.kanade.** {
    *** Companion;
}
-keepclasseswithmembers class eu.kanade.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep YTIE & TasteFusion serialization models used by sync projections and local persistence
-keep,includedescriptorclasses class tachiyomi.domain.ytie.model.**$$serializer { *; }
-keepclassmembers class tachiyomi.domain.ytie.model.** {
    *** Companion;
}
-keepclasseswithmembers class tachiyomi.domain.ytie.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class tachiyomi.domain.tastefusion.model.**$$serializer { *; }
-keepclassmembers class tachiyomi.domain.tastefusion.model.** {
    *** Companion;
}
-keepclasseswithmembers class tachiyomi.domain.tastefusion.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep portable profile codec and DTOs intact under R8
-keep,includedescriptorclasses class eu.kanade.tachiyomi.data.profile.**$$serializer { *; }
-keepclassmembers class eu.kanade.tachiyomi.data.profile.** {
    *** Companion;
}
-keepclasseswithmembers class eu.kanade.tachiyomi.data.profile.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class eu.kanade.tachiyomi.data.profile.YakusokuProfileCodec { *; }
-keep class eu.kanade.tachiyomi.data.profile.ProfileDecryptionException { *; }

# Keep taste worker instantiated reflectively by WorkManager
-keep class eu.kanade.tachiyomi.data.tastefusion.TasteFusionWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

-keep class kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.** {
    <methods>;
}
##---------------End: proguard configuration for kotlinx.serialization  ----------

# XmlUtil
-keep public enum nl.adaptivity.xmlutil.EventType { *; }
