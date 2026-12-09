// ScreenProbe.swift — (1.0.5-beta53 iOS, Android 1.0.5-beta4 battery:
// Tunnel.SetScreenOn) tells whether the phone is in use, from inside the
// packet tunnel extension.
//
// An extension has no screen on/off API. The public signal it does have
// is data protection: a file written with NSFileProtectionComplete can
// be read only while the device is unlocked (iOS drops the key ~10 s
// after the lock). So "unlocked" stands for Android's "screen on": with
// the phone locked the core's background resolver probe runs every 2 min
// instead of 30 s, over UDP only. The marker is a 1-byte file in the
// extension's own container; it can only be created while unlocked, so
// until it exists the probe answers "on" (the core's default).

import Foundation

final class ScreenProbe {
    private let url: URL? = FileManager.default
        .urls(for: .cachesDirectory, in: .userDomainMask).first?
        .appendingPathComponent("screen-probe")

    func isScreenOn() -> Bool {
        guard let url = url else { return true }
        if !FileManager.default.fileExists(atPath: url.path) {
            // Creating it needs the device unlocked: success means "on".
            do {
                try Data([1]).write(to: url, options: [.completeFileProtection, .atomic])
                return true
            } catch {
                return true // unknown: keep the core's default
            }
        }
        return (try? Data(contentsOf: url)) != nil
    }
}
