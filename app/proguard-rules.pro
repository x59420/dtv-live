# R8 keep rules for DTV Glass release (isMinifyEnabled + isShrinkResources).
#
# Principle: no blanket "-keep class <library>.**" for large libraries.
# Everything reachable by direct references is retained/renamed consistently
# by R8 itself, and AndroidX / Media3 / Coil / OkHttp / coroutines ship their
# own consumer rules. The rules below cover only what R8 cannot see from the
# code: reflection by name, JNI callbacks, service-loaded classes, generated
# serializers looked up reflectively, and names persisted outside the APK.
# Each section names the actual call site in this codebase that needs it.

# ---------------------------------------------------------------------------
# Attributes
# Signature/InnerClasses/EnclosingMethod: generic signatures read by
# kotlinx.serialization and Ktor's TypeInfo. Annotations: @Serializable /
# @SerialName metadata. SourceFile/LineNumberTable: the crash handler in
# MainActivity logs stack traces to DebugLog, keep them readable (tiny cost).
# ---------------------------------------------------------------------------
-keepattributes Signature, InnerClasses, EnclosingMethod, *Annotation*
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

# ---------------------------------------------------------------------------
# kotlinx.serialization (app classes only)
#
# Call sites that look serializers up reflectively instead of referencing
# them directly:
#   - Ktor ContentNegotiation: DouyuCategoriesApi / DouyuCate2DirectoryApi /
#     DouyuCate3DirectoryApi / DouyuThreeCateApi call client.get(url).body()
#     with an inferred @Serializable return type; Ktor resolves the
#     serializer from the KType, which reflectively reads the Companion
#     field and its serializer(...) method.
#   - Miuix nav: DtvRoute (Main/Search/Theme) is @Serializable NavKey;
#     NavDisplay saved-state handling resolves route serializers the same way.
#   - DouyuStreamUrlResolverAndroid calls X.serializer() directly (already
#     visible to R8, kept here by the same rules).
# The @Serializable keep is scoped to the app's own two packages (~23 small
# data/enum/sealed classes: Douyu responses, Streamer, Platform, DtvRoute),
# so the size cost is negligible while reflective instantiation/lookup of
# those exact classes stays safe.
# ---------------------------------------------------------------------------
-keep @kotlinx.serialization.Serializable class com.dtvg.glass.** { *; }
-keep @kotlinx.serialization.Serializable class dtv.mobile.** { *; }
-keep,includedescriptorclasses class com.dtvg.glass.**$$serializer { *; }
-keep,includedescriptorclasses class dtv.mobile.**$$serializer { *; }
-keepclassmembers class com.dtvg.glass.** { *** Companion; }
-keepclassmembers class dtv.mobile.** { *** Companion; }
-keepclasseswithmembers class com.dtvg.glass.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class dtv.mobile.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontnote kotlinx.serialization.**

# Enum constant names are persisted outside the APK and read back by name:
# Store.kt writes UiModePref/DockPref/ColorModePref/PalettePref/
# ColorSpecPref .name into SharedPreferences and reads them with valueOf();
# Streamer snapshots and category caches key JSON by Platform.name;
# MiuixTheme.kt matches PalettePref.name against miuix
# ThemePaletteStyle.valueOf(...). Keep the constant names of the app's own
# enums (a handful of constants) so a minified build reads data written by
# an unminified one and vice versa.
-keepclassmembers enum com.dtvg.glass.** { <fields>; }
-keepclassmembers enum dtv.mobile.** { <fields>; }

# ---------------------------------------------------------------------------
# Ktor + OkHttp
#
# Both engines are constructed explicitly, so no engine discovery needs
# keeping: HttpClient(OkHttp) in HttpClientFactory.android.kt (all platform
# APIs, with ContentNegotiation + kotlinx-json) and HttpClient(CIO) +
# install(WebSockets) in HuyaDanmakuClientAndroid.kt (Huya danmaku).
# OkHttp is also used directly for the Bilibili/Douyin/Douyu danmaku
# WebSockets. All of that is direct references; no "-keep io.ktor.**".
# Only the optional-dependency warnings and OkHttp's public-suffix resource
# (loaded by resource path, class name referenced from the .gz file name)
# need explicit rules; these mirror OkHttp's own consumer rules.
# ---------------------------------------------------------------------------
-dontwarn org.slf4j.**
-dontwarn io.ktor.**
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase
-adaptresourcefilenames okhttp3/internal/publicsuffix/PublicSuffixDatabase.gz

# ---------------------------------------------------------------------------
# Rhino (Douyu signing)
#
# DouyuJsSignerAndroid evaluates assets/douyu/cryptojs.min.js plus the
# server-supplied homeH5Enc script with optimizationLevel = -1
# (interpreted mode, required on Android). Reflective surfaces inside
# Rhino that R8 cannot see:
#   - ScriptableObject.defineClass(...) scans the Native* host classes for
#     jsConstructor / jsFunction_* / jsGet_* / jsSet_* members by name
#     prefix when initStandardObjects() builds the standard library.
#   - LazilyLoadedCtor loads some standard classes by class-name string.
#     The ones in subpackages are NOT matched by the Native* rule below
#     (a ProGuard * does not cross a package separator), and both are on
#     the Douyu signing path: RegExp is registered as
#     org.mozilla.javascript.regexp.NativeRegExp, Context.getRegExpProxy()
#     loads org.mozilla.javascript.regexp.RegExpImpl by name via
#     Kit.classOrNull(...), and the homeH5Enc script uses regex literals;
#     ArrayBuffer / the typed arrays are registered as
#     org.mozilla.javascript.typedarrays.Native*, and cryptojs.min.js
#     probes typeof ArrayBuffer / Uint8Array at load time. Without these
#     two package keeps R8 renames the classes, the by-name lookups miss,
#     and Douyu signing throws before getH5Play is ever called (this is
#     what broke Douyu playback in the first minified build, 1.1.9).
#   - VMBridge loads org.mozilla.javascript.VMBridge_jdk* by name.
#   - The E4X XML implementation org.mozilla.javascript.xmlimpl.XMLLibImpl
#     is loaded by name if a script touches XML.
# Keeping Native* + the two subpackages + the defineClass machinery
# preserves exactly those names. The rest of Rhino (parser, interpreter,
# AST) is reached by direct references and may be shrunk/renamed; the bytecode
# optimizer (org.mozilla.javascript.optimizer.Codegen, loaded by name only
# when optimizationLevel >= 0) and the tools/shell/debugger packages are
# never used here and are left for R8 to remove.
# ---------------------------------------------------------------------------
-keep class org.mozilla.javascript.Native* { *; }
-keep class org.mozilla.javascript.regexp.** { *; }
-keep class org.mozilla.javascript.typedarrays.** { *; }
-keep class org.mozilla.javascript.VMBridge* { *; }
-keep class org.mozilla.javascript.ScriptableObject { *; }
-keep class org.mozilla.javascript.IdScriptableObject { *; }
-keep class org.mozilla.javascript.FunctionObject { *; }
-keep class org.mozilla.javascript.IdFunctionObject { *; }
-keep class org.mozilla.javascript.BaseFunction { *; }
-keep class org.mozilla.javascript.LazilyLoadedCtor { *; }
-keep class org.mozilla.javascript.JavaAdapter { *; }
-keep class org.mozilla.javascript.xmlimpl.XMLLibImpl { *; }
-dontwarn org.mozilla.javascript.**

# ---------------------------------------------------------------------------
# QuickJS (Douyin WebMsSDK signature)
#
# DouyinWebMsdkSignatureAndroid uses QuickJs.create().evaluate(...) only,
# but app.cash.quickjs is a JNI library: the native side looks up the
# QuickJs class, its native methods, its context field and its
# exception/function interfaces by name. The whole library is a handful of
# classes, so keep it intact; the size is in the native .so, not the dex.
# ---------------------------------------------------------------------------
-keep class app.cash.quickjs.** { *; }
-dontwarn app.cash.quickjs.**

# ---------------------------------------------------------------------------
# Media3 / ExoPlayer
#
# StreamPlayer builds ExoPlayer with DefaultMediaSourceFactory, which
# instantiates the HLS media-source factory reflectively by class name
# (androidx.media3.exoplayer.hls.HlsMediaSource$Factory) when the stream
# URL is an .m3u8 playlist. There is no direct reference to it anywhere in
# the code, so without this rule R8 would shrink/rename it and HLS live
# playback would break at runtime. (DASH/SmoothStreaming/RTSP factories
# are not dependencies of this app and need no rule.)
# PlayerView is referenced directly and from res/layout/
# player_texture_view.xml, which R8 already keeps. Everything else in
# Media3 is covered by its own consumer rules.
# ---------------------------------------------------------------------------
-keep class androidx.media3.exoplayer.hls.HlsMediaSource$Factory { *; }
-dontwarn androidx.media3.**

# ---------------------------------------------------------------------------
# HiddenApiBypass (predictive-back toggle in DtvApplication)
#
# HiddenApiBypass.addHiddenApiExemptions(...) is called directly, but the
# library's internals work through reflection/Unsafe on the Android
# runtime. It is a tiny library; keep it intact rather than guess which
# internal members are reached reflectively.
# ---------------------------------------------------------------------------
-keep class org.lsposed.hiddenapibypass.** { *; }
-dontwarn org.lsposed.hiddenapibypass.**

# ---------------------------------------------------------------------------
# Coroutines Android dispatcher (Dispatchers.Main)
#
# kotlinx-coroutines-android registers AndroidDispatcherFactory /
# AndroidExceptionPreHandler through META-INF/services, which R8 rewrites
# and keeps; these keepnames mirror the library's consumer rules as a
# belt-and-braces measure. No other coroutines keep is needed.
# ---------------------------------------------------------------------------
-keepnames class kotlinx.coroutines.android.AndroidDispatcherFactory
-keepnames class kotlinx.coroutines.android.AndroidExceptionPreHandler
-dontwarn kotlinx.coroutines.**

# ---------------------------------------------------------------------------
# Deliberately no keep rules for:
#   - Coil (coil-compose AsyncImage + Coil.imageLoader prefetch in
#     Store.kt): default components are registered by direct references /
#     service files that R8 rewrites; Coil ships consumer rules.
#   - ZXing: only QRCodeWriter/BarcodeFormat/EncodeHintType are referenced
#     directly (Bilibili login QR code); R8 shakes the other barcode
#     formats, which is intended.
#   - Miuix / Kyant backdrop+shapes / Material3 / Compose: all direct
#     references (glass/blur effects are RuntimeShader AGSL strings, which
#     R8 does not rewrite); the only reflective surface is Miuix nav
#     serialization, covered by the @Serializable rules above. No
#     reflection into Miuix/Kyant exists in this codebase (the only
#     reflective call is DtvApplication -> ApplicationInfo, an Android
#     framework class).
#   - materialkolor scheme classes, lifecycle-process
#     (ProcessLifecycleOwner), activity-compose, core-ktx: direct
#     references / manifest-merged initializer, covered by consumer rules.
# ---------------------------------------------------------------------------
-dontwarn coil.**
