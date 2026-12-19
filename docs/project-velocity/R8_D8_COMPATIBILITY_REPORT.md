# Metadata issue #0084 remains open

The debug dexBuilder and widget transforms reported “Unexpected error during rewriting of Kotlin metadata” and “Should never be called” in com.android.tools.r8.kotlin with R8_8.9.32. Affected classes include MangaWidgetManager and generated map collectors, AnimeWidgetManager and eu.kanade.tachiyomi.velocity.VelocityJni. V5 also showed generated SQLDelight queries. Counts vary with incremental inputs.

The project uses AGP 8.9.1 and Kotlin 2.4.0. The [Android compatibility table](https://developer.android.com/build/kotlin-support) lists R8 9.1.29 for Kotlin 2.4 and distinguishes bundled from overridden versions. This build's parser is older. Evidence points to metadata compatibility, not a missing JNI symbol. Keep VelocityJni @Keep. Keep rules cannot upgrade a metadata reader.

Test a compatible plugin/compiler pair in isolation with clean D8 and R8 builds. Compare warnings, mapping, kept signatures, Kotlin reflection, serializers, Injekt, SQLDelight, Firebase restoration, trusted extension constructors, reader, MPV and JNI on the shrunk binary. Runtime impact remains unknown. No suppression, broad keep rule or toolchain change.

At 2b3f3c326 the command `./gradlew --offline --max-workers=2 --no-parallel -PvelocityNative=true :app:processBenchmarkGoogleServices :app:assembleBenchmark` stopped before shrinking with “No matching client found for package name 'xyz.jmir.tachiyomi.mi.benchmark'” (#0128). Supply an authorized isolated benchmark client locally. The production and dev client identities cannot certify this variant. No synthetic credentials, skipped services task or authentication bypass.
