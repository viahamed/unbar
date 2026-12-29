# Third-party components

Unbar's own code is licensed under the GNU General Public License v3.0
(GPL-3.0, see `LICENSE`). The components below are vendored into this repository
under their own licenses. The full license text for each one is kept
alongside its source — see the paths listed below.

## Soar — DNS-tunnel client library

- Location: `third_party/soar/`
- Source: https://github.com/getlantern/soar
- License: Apache License 2.0 (`third_party/soar/LICENSE`)

## Psiphon — tunnel-core client library

- Location: Go module dependency
  `github.com/Psiphon-Labs/psiphon-tunnel-core` (see `core/go.mod`),
  plus the vendored patched DTLS fork it pins at
  `third_party/psiphon-dtls/`
- Source: https://github.com/Psiphon-Labs/psiphon-tunnel-core
- License: GNU General Public License v3.0 (GPL-3.0)

## hev-socks5-tunnel — TUN-to-SOCKS5 bridge

- Location: `android/app/src/main/cpp/hev-socks5-tunnel-src/`
- License: MIT, Copyright (c) 2022 hev
  (`android/app/src/main/cpp/hev-socks5-tunnel-src/LICENSE`)

### Bundled with hev-socks5-tunnel

- **hev-task-system** — MIT, Copyright (c) 2022 hev
  (`android/app/src/main/cpp/hev-socks5-tunnel-src/third-part/hev-task-system/LICENSE`)
- **lwIP** — BSD-style license, Copyright (c) 2001, 2002 Swedish Institute
  of Computer Science
  (`android/app/src/main/cpp/hev-socks5-tunnel-src/third-part/lwip/LICENSE`)
- **libyaml** — MIT, Copyright (c) 2022 hev
  (`android/app/src/main/cpp/hev-socks5-tunnel-src/third-part/yaml/LICENSE`)

## Fonts — Vazirmatn and Inter

- Location: `android/app/src/main/res/font/` (embedded in the app)
- Vazirmatn (Persian UI) — SIL Open Font License 1.1
  (`third_party/vazirmatn/OFL.txt`)
- Inter (English UI) — SIL Open Font License 1.1
  (`third_party/inter/OFL.txt`)

## Iran geo bypass data

- Not bundled (1.0.5): the app downloads the lists into its private storage
  once after the first connect, and again only when the user taps
  "Update geo files" (`core/geofiles.go`)
- Source: https://github.com/FDeghy/Iran-v2ray-rules (release branch,
  `clash/ipcidr/ir.txt` and `ir.txt`)
- License: GNU General Public License v3.0

## Bundled range data (Soar)

- Location: `third_party/soar/data/`
- License: MIT, Copyright (c) 2026 Kevin Haji
  (full notice in `third_party/soar/data/THIRD_PARTY.md`)
