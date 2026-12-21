#!/usr/bin/env bash
# Screenshots only: tiny placeholder apps (no code, label only) so the
# per-app routing list shows familiar names on the clean emulator image.
set -euo pipefail
BT="$ANDROID_HOME/build-tools/$(ls "$ANDROID_HOME/build-tools" | sort -V | tail -1)"
JAR="$ANDROID_HOME/platforms/$(ls "$ANDROID_HOME/platforms" | sort -V | tail -1)/android.jar"
mkdir -p stubs && cd stubs
keytool -genkeypair -keystore stub.jks -storepass android -keypass android -alias s \
  -keyalg RSA -keysize 2048 -dname CN=stub -validity 1000 >/dev/null 2>&1
while IFS=: read -r pkg label; do
  mkdir -p "$pkg"
  cat > "$pkg/AndroidManifest.xml" <<M
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="$pkg"
  android:versionCode="1" android:versionName="1">
  <application android:label="$label" android:hasCode="false" />
</manifest>
M
  "$BT/aapt2" link --manifest "$pkg/AndroidManifest.xml" -I "$JAR" \
    --min-sdk-version 21 --target-sdk-version 34 -o "$pkg/u.apk"
  "$BT/zipalign" -f 4 "$pkg/u.apk" "$pkg/a.apk"
  "$BT/apksigner" sign --ks stub.jks --ks-pass pass:android --out "$pkg.apk" "$pkg/a.apk"
done <<L
org.telegram.messenger:Telegram
com.instagram.android:Instagram
com.whatsapp:WhatsApp
com.android.chrome:Chrome
com.google.android.youtube:YouTube
com.spotify.music:Spotify
org.mozilla.firefox:Firefox
com.twitter.android:X
L
ls -la *.apk
