#!/usr/bin/env bash
# Screenshots only: build the debug app for the x86_64 emulator (1.0.7 ships
# ARM only) and show the plain version name ("1.0.8", not "1.0.8-beta10-debug").
set -euo pipefail
g=android/app/build.gradle.kts
sed -i 's/include("arm64-v8a", "armeabi-v7a")/include("x86_64")/' "$g"
sed -i 's#excludes += listOf("lib/x86/\*\*", "lib/x86_64/\*\*")#excludes += listOf("lib/x86/**")#' "$g"
sed -i '/versionNameSuffix = "-debug"/d' "$g"
# Store screenshots show the release version (screenshots branch only).
sed -i 's/^\( *versionName = \)"[^"]*"/\1"1.0.8"/' "$g"
sed -i 's/^APP_ABI := .*/APP_ABI := x86_64/' android/app/src/main/cpp/Application.mk
grep -n 'include("x86_64")' "$g"
grep -n 'listOf("lib/x86/\*\*")' "$g"
! grep -n 'versionNameSuffix' "$g"
grep -n 'versionName = "1.0.8"' "$g"
grep -n '^APP_ABI' android/app/src/main/cpp/Application.mk
