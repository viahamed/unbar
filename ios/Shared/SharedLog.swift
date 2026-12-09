// SharedLog.swift — capped log shared by the app and the extension.
//
// Both processes append entries to the shared UserDefaults array
// (SharedKey.logLines). The log is capped at 500 entries (Android
// LogStore.MAX_ENTRIES, 1.0.5-beta53 iOS; was 300) so it can never
// grow without bound. The SOCKS password and the server key are never
// logged.
//
// (1.0.5-beta53 iOS, Android LogStore) Each entry has a level and a
// tag, stored in Android's export format:
//   [yyyy-MM-dd HH:mm:ss.SSS] [LEVEL] [TAG] message
// With Diagnostic logs off (Settings > System & diagnostics, off by
// default) INFO and WARN entries are not recorded at all — only ERROR
// entries are kept, since they are rare and needed to see that
// something failed. Messages are capped at 1024 characters.

import Foundation

public enum LogLevel: String {
    case info = "INFO"
    case warn = "WARN"
    case error = "ERROR"
}

/// One parsed log entry for the Logs screen. Lines written before
/// 1.0.5-beta53 ("[HH:mm:ss] message") parse as INFO with no tag.
public struct LogEntry {
    public var time: String
    public var level: LogLevel
    public var tag: String
    public var message: String
}

public enum SharedLog {
    public static let maxLines = 500
    public static let maxMessageLength = 1024

    private static let queue = DispatchQueue(label: "org.breakthebarriers.unbar.sharedlog")

    public static func append(_ message: String, level: LogLevel = .info, tag: String = "Unbar") {
        // Android LogStore.append: only ERROR while diagnostics are off.
        if level != .error && !SharedFlags.diagnosticLogsOn { return }
        let text = String(message.prefix(maxMessageLength))
        let stamp = SharedLog.timestamp()
        queue.async {
            guard let defaults = AppGroup.defaults else { return }
            var lines = defaults.stringArray(forKey: SharedKey.logLines) ?? []
            lines.append("[\(stamp)] [\(level.rawValue)] [\(tag)] \(text)")
            if lines.count > maxLines {
                lines.removeFirst(lines.count - maxLines)
            }
            defaults.set(lines, forKey: SharedKey.logLines)
        }
    }

    public static func info(_ tag: String, _ message: String) { append(message, level: .info, tag: tag) }
    public static func warn(_ tag: String, _ message: String) { append(message, level: .warn, tag: tag) }
    public static func error(_ tag: String, _ message: String) { append(message, level: .error, tag: tag) }

    public static func read() -> [String] {
        return AppGroup.defaults?.stringArray(forKey: SharedKey.logLines) ?? []
    }

    public static func clear() {
        queue.async {
            AppGroup.defaults?.removeObject(forKey: SharedKey.logLines)
        }
    }

    /// Splits a stored line into time (HH:mm:ss), level, tag, message.
    public static func parse(_ line: String) -> LogEntry {
        // New format: "[date time] [LEVEL] [TAG] message".
        if line.hasPrefix("["), let close = line.firstIndex(of: "]") {
            let stamp = String(line[line.index(after: line.startIndex)..<close])
            var rest = Substring(line[line.index(after: close)...]).drop(while: { $0 == " " })
            var level = LogLevel.info
            var tag = ""
            if rest.hasPrefix("["), let lc = rest.firstIndex(of: "]"),
               let parsed = LogLevel(rawValue: String(rest[rest.index(after: rest.startIndex)..<lc])) {
                level = parsed
                rest = rest[rest.index(after: lc)...].drop(while: { $0 == " " })
                if rest.hasPrefix("["), let tc = rest.firstIndex(of: "]") {
                    tag = String(rest[rest.index(after: rest.startIndex)..<tc])
                    rest = rest[rest.index(after: tc)...].drop(while: { $0 == " " })
                }
            }
            // "yyyy-MM-dd HH:mm:ss.SSS" -> "HH:mm:ss"; legacy is "HH:mm:ss".
            var time = stamp
            if let space = stamp.firstIndex(of: " ") {
                time = String(stamp[stamp.index(after: space)...].prefix(8))
            }
            return LogEntry(time: time, level: level, tag: tag, message: String(rest))
        }
        return LogEntry(time: "", level: .info, tag: "", message: line)
    }

    private static func timestamp() -> String {
        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: "en_US_POSIX")
        formatter.dateFormat = "yyyy-MM-dd HH:mm:ss.SSS"
        return formatter.string(from: Date())
    }
}
