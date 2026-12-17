#!/usr/bin/env bash
# Run after :app:compileDebugUnitTestKotlin. Never include test classes in the host APK.
set -eu
tools="$ANDROID_HOME/build-tools/35.0.1"
android="$ANDROID_HOME/platforms/android-36/android.jar"
out="$PWD/app/build/outputs/manga-m2/fixture"
mkdir -p "$out/apk"
"$tools/d8" --min-api 26 --lib "$android" --output "$out" app/build/tmp/kotlin-classes/debugUnitTest/org/yakusoku/fixture/manga/*.class
cd "$out"
for code in 1 2 3 4; do
    version="1.5.$code"
    entry=".Catalogue"
    case "$code" in
        3) version="1.6.3"; entry=".MemoCatalogue" ;;
        4) version="1.7.4" ;;
    esac
    cat > AndroidManifest.xml <<XML
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="org.yakusoku.fixture.manga" android:versionCode="$code" android:versionName="$version">
    <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35" />
    <uses-feature android:name="tachiyomi.extension" android:required="false" />
    <application android:label="Tachiyomi: Controlled catalogue" android:allowBackup="false">
        <meta-data android:name="tachiyomi.extension.class" android:value="$entry" />
        <meta-data android:name="tachiyomi.extension.nsfw" android:value="0" />
    </application>
</manifest>
XML
    "$tools/aapt" package -f -M AndroidManifest.xml -I "$android" -F unsigned.apk
    "$tools/aapt" add unsigned.apk classes.dex
    "$tools/zipalign" -f 4 unsigned.apk aligned.apk
    "$tools/apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --out "apk/fixture-$code.apk" aligned.apk
    "$tools/apksigner" verify --print-certs "apk/fixture-$code.apk"
    cat > "index-$code.json" <<JSON
[{"name":"Tachiyomi: Controlled catalogue","pkg":"org.yakusoku.fixture.manga","apk":"fixture-$code.apk","lang":"en","code":$code,"version":"$version","nsfw":0,"sources":[{"id":77992001503001,"lang":"en","name":"Controlled catalogue","baseUrl":"https://fixture.invalid"}]}]
JSON
done
fingerprint=$("$tools/apksigner" verify --print-certs apk/fixture-2.apk | awk '/certificate SHA-256 digest/ {print $NF}')
cat >repo.json <<JSON
{"meta":{"name":"Controlled test repository","shortName":"Fixture","website":"https://fixture.invalid","signingKeyFingerprint":"$fingerprint"}}
JSON
cp index-1.json index.min.json
