// NetworkDNS.swift — (1.0.5) the network's own DNS servers for the
// network test (core StartNetworkTest systemCsv, rows marked
// "network DNS"), like Android's TunnelManager.systemDnsServers().
//
// iOS has no public API for the DNS servers of the current network, so
// they are read from the system resolver with libresolv (res_ninit +
// res_getservers, then res_ndestroy; CResolv module, libresolv.tbd
// linked in both targets). While the VPN is up the system resolver
// lists the tunnel's own DNS (10.8.0.1), which is dropped, so the list
// is then empty: the app uses the list remembered for this network
// from the last test run while disconnected (NetworkDnsStore).

import Foundation
import Darwin
import CResolv

public enum NetworkDNS {
    /// At most this many servers are tested, like Android.
    public static let maxServers = 4

    /// The system resolver's DNS servers as "ip:53" / "[ipv6]:53", at
    /// most 4, without the tunnel's own DNS, loopback, link-local or
    /// unspecified addresses. Empty when none is left.
    public static func systemServers() -> [String] {
        // In the SDK __res_9_state is also a function (the global
        // resolver state), so `__res_9_state()` calls it rather than
        // building a struct. The state is allocated through the
        // res_9_state pointer typedef and zeroed, as res_ninit needs.
        let size = MemoryLayout<__res_9_state>.size
        let raw = UnsafeMutableRawPointer.allocate(byteCount: size, alignment: MemoryLayout<__res_9_state>.alignment)
        memset(raw, 0, size)
        let state: res_9_state = raw.bindMemory(to: __res_9_state.self, capacity: 1)
        defer { raw.deallocate() }
        let rc = res_9_ninit(state)
        // Safe after a failed init too: it only closes sockets and
        // frees what init allocated.
        defer { res_9_ndestroy(state) }
        guard rc == 0 else { return [] }
        let capacity = 8
        var servers = [res_9_sockaddr_union](repeating: res_9_sockaddr_union(), count: capacity)
        let found = Int(res_9_getservers(state, &servers, Int32(capacity)))
        guard found > 0 else { return [] }

        var out: [String] = []
        for i in 0..<min(found, capacity) {
            guard let addr = address(of: servers[i]) else { continue }
            if !out.contains(addr) { out.append(addr) }
            if out.count >= maxServers { break }
        }
        return out
    }

    /// One server as "ip:53" / "[ipv6]:53", or nil when it is dropped.
    private static func address(of server: res_9_sockaddr_union) -> String? {
        let u = server
        let family = Int32(u.sin.sin_family)
        if family == AF_INET {
            var a = u.sin.sin_addr
            let b: [UInt8] = withUnsafeBytes(of: &a) { Array($0) }
            guard b.count == 4 else { return nil }
            if b == [10, 8, 0, 1] { return nil }      // the tunnel's own DNS (NEDNSSettings)
            if b[0] == 127 || b[0] == 0 { return nil } // loopback, unspecified
            if b[0] == 169 && b[1] == 254 { return nil } // link-local
            var buf = [CChar](repeating: 0, count: Int(INET_ADDRSTRLEN))
            guard inet_ntop(AF_INET, &a, &buf, socklen_t(buf.count)) != nil else { return nil }
            return String(cString: buf) + ":53"
        }
        if family == AF_INET6 {
            var a = u.sin6.sin6_addr
            let b: [UInt8] = withUnsafeBytes(of: &a) { Array($0) }
            guard b.count == 16 else { return nil }
            if b.allSatisfy({ $0 == 0 }) { return nil }                       // ::
            if b[0..<15].allSatisfy({ $0 == 0 }) && b[15] == 1 { return nil } // ::1
            if b[0] == 0xfe && (b[1] & 0xc0) == 0x80 { return nil }           // fe80::/10
            if b[0] == 0xfd && b[1..<8].allSatisfy({ $0 == 0 }) { return nil } // fd00::/64, the tunnel's own
            var buf = [CChar](repeating: 0, count: Int(INET6_ADDRSTRLEN))
            guard inet_ntop(AF_INET6, &a, &buf, socklen_t(buf.count)) != nil else { return nil }
            return "[" + String(cString: buf) + "]:53"
        }
        return nil
    }
}

/// The network's own DNS servers seen by the last network test run while
/// disconnected, per network, so a test while connected (when the system
/// resolver lists only the tunnel's DNS) can still test them. Keyed with
/// the same keyed-hash network id as NetworkSettingsStore; stores only the
/// addresses (and when, to drop the oldest). At most 16 networks.
public final class NetworkDnsStore {
    public static let shared = NetworkDnsStore()
    public static let maxNetworks = 16
    private static let key = "networkDns"

    private struct Entry: Codable {
        var servers: [String]
        var savedAtMs: Int64
    }

    private let lock = NSLock()

    private func load() -> [String: Entry] {
        guard let data = AppGroup.defaults?.data(forKey: Self.key),
              let map = try? JSONDecoder().decode([String: Entry].self, from: data) else { return [:] }
        return map
    }

    private func save(_ map: [String: Entry]) {
        if let data = try? JSONEncoder().encode(map) {
            AppGroup.defaults?.set(data, forKey: Self.key)
        }
    }

    public func get(networkKey: String?) -> [String] {
        guard let k = networkKey else { return [] }
        lock.lock(); defer { lock.unlock() }
        return load()[k]?.servers ?? []
    }

    public func put(networkKey: String?, servers: [String]) {
        guard let k = networkKey, !servers.isEmpty else { return }
        lock.lock(); defer { lock.unlock() }
        var map = load()
        map[k] = Entry(servers: Array(servers.prefix(NetworkDNS.maxServers)),
                       savedAtMs: Int64(Date().timeIntervalSince1970 * 1000))
        while map.count > Self.maxNetworks,
              let oldest = map.min(by: { $0.value.savedAtMs < $1.value.savedAtMs })?.key {
            map.removeValue(forKey: oldest)
        }
        save(map)
    }

    // (1.0.5-beta53 iOS, Android NetworkSettingsStore.networkDnsOk) The
    // network's own DNS servers a finished network test on that network
    // found carrying the tunnel: the next connect there puts them first
    // (core SetNetworkResolvers preferred). A later test replaces the set.
    private static let okKey = "networkDnsOk"

    public func getOk(networkKey: String?) -> [String] {
        guard let k = networkKey else { return [] }
        lock.lock(); defer { lock.unlock() }
        guard let data = AppGroup.defaults?.data(forKey: Self.okKey),
              let map = try? JSONDecoder().decode([String: Entry].self, from: data) else { return [] }
        return map[k]?.servers ?? []
    }

    public func putOk(networkKey: String?, servers: [String]) {
        guard let k = networkKey else { return }
        lock.lock(); defer { lock.unlock() }
        var map: [String: Entry] = [:]
        if let data = AppGroup.defaults?.data(forKey: Self.okKey),
           let m = try? JSONDecoder().decode([String: Entry].self, from: data) { map = m }
        map[k] = Entry(servers: servers, savedAtMs: Int64(Date().timeIntervalSince1970 * 1000))
        while map.count > Self.maxNetworks,
              let oldest = map.min(by: { $0.value.savedAtMs < $1.value.savedAtMs })?.key {
            map.removeValue(forKey: oldest)
        }
        if let data = try? JSONEncoder().encode(map) {
            AppGroup.defaults?.set(data, forKey: Self.okKey)
        }
    }

    public func remove(networkKey: String?) {
        guard let k = networkKey else { return }
        lock.lock(); defer { lock.unlock() }
        var map = load()
        if map.removeValue(forKey: k) != nil { save(map) }
    }
}
