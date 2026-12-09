// Server.swift — a user-added Soar server.
//
// Unbar ships with NO pre-configured server. The user adds their own
// (name, zone, server public key). The key is a public key, not a secret,
// but it is still only stored on device and in the VPN configuration.

import Foundation
import CryptoKit

public struct Server: Identifiable, Codable, Equatable {
    public var id: UUID
    public var name: String
    /// Delegated zone, e.g. "tunnel.example.com".
    public var zone: String
    /// Base64 of the 32-byte Ed25519 server public key.
    public var serverKeyB64: String
    /// Last measured round-trip time in milliseconds, if tested.
    public var lastLatencyMs: Int?
    /// Last test result: nil = never tested, "" = ok, otherwise an error.
    public var lastTestError: String?
    /// The subscription this server came from, if any (nil = added
    /// manually). The UI shows a "Subscription" badge for these.
    public var subscriptionId: UUID?
    /// (Android ServerEntity.lastLatencyProbe) What lastLatencyMs is:
    /// "204" = the real generate_204 ping through the tunnel, "dial" =
    /// only the time to open a stream (shown with "(dial)" so it is
    /// never mistaken for a real round trip). nil = older save / none.
    public var lastLatencyProbe: String?
    /// (Android ServerEntity.lastTestedAtMs) Unix ms of the last test or
    /// live latency save; nil = never. Feeds the failover policy and the
    /// connect-time "worth auto-testing" check.
    public var lastTestedAtMs: Int64?
    /// (Android ServerEntity.lastServerIp, 1.0.5 item 2) Last-known IP
    /// of this server, as resolved by the Go core through the tunnel
    /// (IP-echo, Stats "serverIP"). The home card shows it while the
    /// live value is still blank at connect; a live value always wins.
    /// nil = never resolved yet. Saved by Codable like the other
    /// last-* fields; older saves decode it as nil.
    public var lastServerIp: String?

    public static let probePing = "204"
    public static let probeDial = "dial"

    /// (Android lastHealthy == false) The last test failed: the card
    /// shows "Unreachable".
    public var lastTestFailed: Bool {
        lastLatencyMs == nil && !(lastTestError ?? "").isEmpty
    }

    public init(id: UUID = UUID(), name: String, zone: String,
                serverKeyB64: String, lastLatencyMs: Int? = nil,
                lastTestError: String? = nil, subscriptionId: UUID? = nil,
                lastLatencyProbe: String? = nil) {
        self.id = id
        self.name = name
        self.zone = zone
        self.serverKeyB64 = serverKeyB64
        self.lastLatencyMs = lastLatencyMs
        self.lastTestError = lastTestError
        self.subscriptionId = subscriptionId
        self.lastLatencyProbe = lastLatencyProbe
    }

    /// True when the zone looks plausible and the key decodes to 32 bytes.
    public var isValid: Bool {
        let zoneOk = !zone.trimmingCharacters(in: .whitespaces).isEmpty
            && zone.contains(".")
        guard let data = Data(base64Encoded: serverKeyB64.trimmingCharacters(in: .whitespaces)) else {
            return false
        }
        return zoneOk && data.count == 32
    }

    /// Short SHA-256 fingerprint of the 32-byte server public key
    /// (first 16 hex chars), shown in the `unbar://` import
    /// confirmation dialog so the user can check the key before
    /// adding the server. "" when the key does not decode.
    public var keyFingerprint: String {
        guard let data = Data(base64Encoded: serverKeyB64.trimmingCharacters(in: .whitespaces)) else {
            return ""
        }
        let digest = SHA256.hash(data: data)
        return digest.prefix(8).map { String(format: "%02x", $0) }.joined()
    }
}
