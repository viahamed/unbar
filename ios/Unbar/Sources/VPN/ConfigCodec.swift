// ConfigCodec.swift — config import/export.
//
// A config is a small JSON object (version, name, zone, server public
// key, resolver mode, resolvers, country) encoded as URL-safe base64 in
// an `unbar://<code>` link — Android's format (1.0.5-beta53 iOS), so
// links and QR codes work across platforms. The link can be copied or
// shown as a QR code. The local SOCKS username and password are NEVER
// included in an export, and importing never touches them.
//
// Import accepts a pasted link, raw JSON, a raw code, or a scanned QR
// payload (the QR content is the same link), in every format either app
// ever wrote.

import Foundation

/// The shared config, exactly Android's ExportedUnbarConfig (1.0.5-beta53
/// iOS): `unbar://<base64url(JSON)>` with v, name, zone, pubkey,
/// resolverMode, resolvers (a list) and country, so a link or QR code
/// made on either platform imports on the other.
public struct ExportedConfig: Codable {
    public var v: Int
    public var name: String
    public var zone: String
    public var pubkey: String
    public var resolverMode: String
    public var resolvers: [String]
    public var country: String

    public init(name: String, zone: String, pubkey: String,
                resolverMode: String = "DISCOVERY", resolvers: [String], country: String = "IR") {
        self.v = 1
        self.name = name
        self.zone = zone
        self.pubkey = pubkey
        self.resolverMode = resolverMode
        self.resolvers = resolvers
        self.country = country
    }

    private enum CodingKeys: String, CodingKey {
        case v, name, zone, pubkey, key, resolverMode, resolvers, country
    }

    // Tolerant like Android's ignoreUnknownKeys decode; also reads the
    // pre-1.0.5-beta53 iOS shape ("key", resolvers as one string).
    public init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        v = try c.decodeIfPresent(Int.self, forKey: .v) ?? 1
        name = try c.decodeIfPresent(String.self, forKey: .name) ?? ""
        zone = try c.decodeIfPresent(String.self, forKey: .zone) ?? ""
        pubkey = try c.decodeIfPresent(String.self, forKey: .pubkey)
            ?? c.decodeIfPresent(String.self, forKey: .key) ?? ""
        resolverMode = try c.decodeIfPresent(String.self, forKey: .resolverMode) ?? "DISCOVERY"
        if let list = try? c.decodeIfPresent([String].self, forKey: .resolvers) {
            resolvers = list
        } else if let csv = try? c.decodeIfPresent(String.self, forKey: .resolvers) {
            // The old iOS link carried resolvers only for Custom mode.
            resolvers = resolverMode.lowercased() == "custom"
                ? csv.split(separator: ",").map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
                : []
        } else {
            resolvers = []
        }
        country = try c.decodeIfPresent(String.self, forKey: .country) ?? "IR"
    }

    public func encode(to encoder: Encoder) throws {
        var c = encoder.container(keyedBy: CodingKeys.self)
        try c.encode(v, forKey: .v)
        try c.encode(name, forKey: .name)
        try c.encode(zone, forKey: .zone)
        try c.encode(pubkey, forKey: .pubkey)
        try c.encode(resolverMode, forKey: .resolverMode)
        try c.encode(resolvers, forKey: .resolvers)
        try c.encode(country, forKey: .country)
    }
}

/// A parsed config awaiting the user's confirmation (Android
/// PendingConfigImport): the server, and the resolvers the link
/// carries (empty = the resolver settings stay untouched).
public struct ImportedConfig {
    public var server: Server
    public var resolvers: [String]
    public var country: String
}

public enum ConfigCodec {
    public static let scheme = "unbar"

    /// Build the shareable link for a server (Android exportServerUri):
    /// the user's own resolvers in Custom / Import mode, none in
    /// Built-in. Never includes the SOCKS username or password.
    public static func exportLink(for server: Server, settings: AppSettings) -> String? {
        let resolvers = settings.resolverMode == .builtIn ? [] : settings.userResolvers
        let exported = ExportedConfig(
            name: server.name.trimmingCharacters(in: .whitespaces),
            zone: server.zone.trimmingCharacters(in: .whitespaces),
            pubkey: server.serverKeyB64.trimmingCharacters(in: .whitespaces),
            resolvers: resolvers.map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty })
        guard let data = try? JSONEncoder().encode(exported) else { return nil }
        return "\(scheme)://\(base64URL(data))"
    }

    /// Parse a pasted link, a raw code, JSON or a QR payload into a
    /// Server (nil when it is not a valid Unbar config).
    public static func importServer(from text: String) -> Server? {
        return importConfig(from: text)?.server
    }

    /// Android ConfigShareCodec.importFromString, plus the old iOS
    /// forms: unbar://<code> (current), unbar://import?data=<code>,
    /// unbar://<zone>?pubkey=... (legacy params), unbar://add?c=<code>
    /// and https://...#c=<code> (old iOS), raw JSON, or a raw code.
    public static func importConfig(from text: String) -> ImportedConfig? {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }
        var parsed: ExportedConfig?
        if trimmed.lowercased().hasPrefix("\(scheme)://") {
            let comps = URLComponents(string: trimmed)
            let items = comps?.queryItems ?? []
            func q(_ n: String) -> String? { items.first(where: { $0.name == n })?.value }
            if let data = q("data") ?? q("c"), !data.isEmpty {
                parsed = decodeCode(data)
            } else {
                let afterScheme = String(trimmed.dropFirst(scheme.count + 3))
                let code = afterScheme.split(separator: "?", maxSplits: 1, omittingEmptySubsequences: false)
                    .first.map(String.init)?.trimmingCharacters(in: .whitespaces) ?? ""
                if let config = decodeCode(code) {
                    parsed = config
                } else {
                    // Legacy param-style link: unbar://<zone>?pubkey=...
                    let host = comps?.host
                    guard let zone = q("zone") ?? (host == "import" ? nil : host),
                          let key = q("pubkey") ?? q("key") else { return nil }
                    let name = (q("name") ?? "").isEmpty ? zone : q("name")!
                    let resolvers = (q("resolvers") ?? "").split(separator: ",")
                        .map { $0.trimmingCharacters(in: .whitespaces) }.filter { !$0.isEmpty }
                    parsed = ExportedConfig(name: name, zone: zone, pubkey: key,
                                            resolverMode: q("resolverMode") ?? "DISCOVERY",
                                            resolvers: resolvers, country: q("country") ?? "IR")
                }
            }
        } else if trimmed.hasPrefix("{") {
            parsed = trimmed.data(using: .utf8).flatMap { try? JSONDecoder().decode(ExportedConfig.self, from: $0) }
        } else if trimmed.lowercased().hasPrefix("http") {
            // Old iOS: https://...#c=<code>.
            guard let fragment = trimmed.split(separator: "#").last, fragment.hasPrefix("c=") else { return nil }
            parsed = decodeCode(String(fragment.dropFirst(2)))
        } else {
            parsed = decodeCode(trimmed)
        }
        guard let cfg = parsed,
              !cfg.zone.trimmingCharacters(in: .whitespaces).isEmpty,
              !cfg.pubkey.trimmingCharacters(in: .whitespaces).isEmpty else { return nil }
        let zone = cfg.zone.trimmingCharacters(in: .whitespaces)
        let name = cfg.name.trimmingCharacters(in: .whitespaces)
        let server = Server(name: name.isEmpty ? zone : name, zone: zone,
                            serverKeyB64: cfg.pubkey.trimmingCharacters(in: .whitespaces))
        guard server.isValid else { return nil }
        return ImportedConfig(server: server, resolvers: cfg.resolvers,
                              country: cfg.country.isEmpty ? "IR" : cfg.country)
    }

    private static func decodeCode(_ code: String) -> ExportedConfig? {
        guard !code.isEmpty, let data = Data(base64URL: code),
              let text = String(data: data, encoding: .utf8),
              text.trimmingCharacters(in: .whitespacesAndNewlines).hasPrefix("{") else { return nil }
        return try? JSONDecoder().decode(ExportedConfig.self, from: data)
    }

    // MARK: - URL-safe base64 (no padding, no + or /)

    private static func base64URL(_ data: Data) -> String {
        return data.base64EncodedString()
            .replacingOccurrences(of: "+", with: "-")
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "=", with: "")
    }
}

private extension Data {
    init?(base64URL string: String) {
        var base64 = string
            .replacingOccurrences(of: "-", with: "+")
            .replacingOccurrences(of: "_", with: "/")
        let padding = base64.count % 4
        if padding > 0 {
            base64 += String(repeating: "=", count: 4 - padding)
        }
        self.init(base64Encoded: base64)
    }
}
