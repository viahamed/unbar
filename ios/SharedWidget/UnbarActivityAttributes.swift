// UnbarActivityAttributes.swift — (1.0.5-beta53 iOS) the Live Activity
// that stands in for Android's connected notification (iOS has no
// persistent notification). Compiled into the app (which starts,
// updates and ends it) and the widget extension (which draws it).
//
// Content as on Android (UnbarVpnService.buildNotification): the title
// is the connected server's display name (the name the user gave it,
// never its IP or zone; the app name when it has none); the line under
// it is "↑ up   ↓ down" while "Speeds in Live Activity" is on, else the
// status text. Every text arrives already localized in the app's own
// language (the widget cannot read the in-app language choice).

import Foundation
#if canImport(ActivityKit)
import ActivityKit

@available(iOS 16.1, *)
public struct UnbarActivityAttributes: ActivityAttributes {
    public struct ContentState: Codable, Hashable {
        /// Server display name, or "Unbar".
        public var title: String
        /// "↑ 1.2 KB/s   ↓ 8.0 KB/s", or the status text.
        public var line: String
        /// The Disconnect button's label (iOS 17+ button).
        public var disconnectLabel: String
        /// Right-to-left layout (Persian).
        public var rtl: Bool

        public init(title: String, line: String, disconnectLabel: String, rtl: Bool) {
            self.title = title
            self.line = line
            self.disconnectLabel = disconnectLabel
            self.rtl = rtl
        }
    }

    public init() {}
}
#endif
