// UnbarWidget.swift — (1.0.5-beta53 iOS) the home-screen widget and the
// Live Activity, ported from Android widget/UnbarWidget.kt (Model A slim
// bar) and the connected notification.
//
// Widget, like Android's: the Unbar wordmark, " - " and the server's
// display name, and one pill button: orange "Connect" while
// disconnected, blue "Disconnect" while connected or busy. Tapping the
// widget body opens the app. The button toggles the tunnel in place on
// iOS 17+ (ToggleVPNIntent, run in the app process); on iOS 14-16 it is
// a link (unbar://toggle) that opens the app and toggles there. With no
// server the button only opens the app (Android does the same).
// Colours: Android widget_bg / widget_body (light #FFFFFF / #172338,
// dark #18212E / #E3EAF3), button #1A5BAA / #F7853A, white text.
//
// State comes from the App Group (WidgetState), written by the app and
// the tunnel extension; the timeline never polls, it is reloaded on
// every change (Android: updatePeriodMillis = 0, the app pushes).

import WidgetKit
import SwiftUI
#if canImport(ActivityKit)
import ActivityKit
#endif
#if canImport(AppIntents)
import AppIntents
#endif

private let unbarBlue = Color(red: 0x1A / 255, green: 0x5B / 255, blue: 0xAA / 255)
private let unbarOrange = Color(red: 0xF7 / 255, green: 0x85 / 255, blue: 0x3A / 255)

struct UnbarEntry: TimelineEntry {
    let date: Date
    let status: String
    let serverName: String
    let connectLabel: String
    let disconnectLabel: String
    let rtl: Bool
    /// (1.0.5, F1) The display state (DisplayStatus raw value), written
    /// by the app / extension into the App Group.
    let displayStatus: String

    var isConnected: Bool { status == "connected" }
    var isBusy: Bool { status == "connecting" || status == "disconnecting" }

    /// (1.0.5, F1) The pill state: the stored display status when it
    /// agrees with the widget status; "authenticating" when the tunnel
    /// is connected but the stored display status is still
    /// "disconnected" (the app was suspended when the tunnel came up
    /// and the stored value predates the display-status key — a fresh
    /// connection is never authenticated yet, so "authenticating" is
    /// the honest reading, not "disconnected").
    var effectiveDisplayStatus: String {
        switch status {
        case "connected":
            switch displayStatus {
            case "authenticating", "protected", "notAnswering",
                 "reconnecting", "blocked", "proxyReady":
                return displayStatus
            default:
                return "authenticating"
            }
        case "connecting":
            return "connecting"
        default:
            return "disconnected"
        }
    }

    /// Localizable.strings key for the pill label, in the widget's own
    /// strings (system locale, like the widget description).
    var pillLabelKey: String {
        switch effectiveDisplayStatus {
        case "authenticating": return "status.pill.authenticating"
        case "protected": return "status.pill.protected"
        case "notAnswering": return "status.pill.not_answering"
        case "reconnecting": return "status.pill.reconnecting"
        case "blocked": return "status.pill.blocked"
        case "proxyReady": return "status.pill.proxy_ready"
        case "connecting": return "status.pill.connecting"
        default: return "status.pill.disconnected"
        }
    }

    static func current() -> UnbarEntry {
        return UnbarEntry(date: Date(), status: WidgetState.status, serverName: WidgetState.serverName,
                          connectLabel: WidgetState.connectLabel, disconnectLabel: WidgetState.disconnectLabel,
                          rtl: WidgetState.rtl, displayStatus: WidgetState.displayStatus)
    }
}

struct UnbarProvider: TimelineProvider {
    func placeholder(in context: Context) -> UnbarEntry {
        return UnbarEntry(date: Date(), status: "disconnected", serverName: "", connectLabel: "Connect",
                          disconnectLabel: "Disconnect", rtl: false, displayStatus: "disconnected")
    }

    func getSnapshot(in context: Context, completion: @escaping (UnbarEntry) -> Void) {
        completion(UnbarEntry.current())
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<UnbarEntry>) -> Void) {
        // Never polls: the app and the extension reload it on change.
        completion(Timeline(entries: [UnbarEntry.current()], policy: .never))
    }
}

/// (1.0.5, F1) Status pill, same label and tone as the home card.
/// 11pt in the widget (the bar is slimmer than the card), 2x8 padding.
private struct StatusPill: View {
    let entry: UnbarEntry
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let colors = pillColors(for: entry.effectiveDisplayStatus, isDark: colorScheme == .dark)
        Text(LocalizedStringKey(entry.pillLabelKey))
            .font(.system(size: 11, weight: .semibold))
            .foregroundColor(colors.text)
            .lineLimit(1)
            .padding(.horizontal, 8)
            .padding(.vertical, 2)
            .background(Capsule().fill(colors.bg))
    }
}

/// Pill colours, same values as the home card (light/dark).
/// Protected: light bg #E2ECF9 / text #1A5BAA; dark bg #1E3352 / text #6E9FDB.
/// Grey: light bg #E9F0F8 / text #5B6B82; dark bg #202B3A / text #8FA0B6.
/// Attention: light bg #FFEEDF / text #F7853A; dark bg #3B2716 / text #F7954A.
private func pillColors(for displayStatus: String, isDark: Bool) -> (bg: Color, text: Color) {
    switch displayStatus {
    case "protected":
        return isDark
            ? (Color(red: 0x1E / 255, green: 0x33 / 255, blue: 0x52 / 255),
               Color(red: 0x6E / 255, green: 0x9F / 255, blue: 0xDB / 255))
            : (Color(red: 0xE2 / 255, green: 0xEC / 255, blue: 0xF9 / 255),
               Color(red: 0x1A / 255, green: 0x5B / 255, blue: 0xAA / 255))
    case "notAnswering", "reconnecting", "blocked", "proxyReady":
        return isDark
            ? (Color(red: 0x3B / 255, green: 0x27 / 255, blue: 0x16 / 255),
               Color(red: 0xF7 / 255, green: 0x95 / 255, blue: 0x4A / 255))
            : (Color(red: 0xFF / 255, green: 0xEE / 255, blue: 0xDF / 255),
               Color(red: 0xF7 / 255, green: 0x85 / 255, blue: 0x3A / 255))
    default:
        return isDark
            ? (Color(red: 0x20 / 255, green: 0x2B / 255, blue: 0x3A / 255),
               Color(red: 0x8F / 255, green: 0xA0 / 255, blue: 0xB6 / 255))
            : (Color(red: 0xE9 / 255, green: 0xF0 / 255, blue: 0xF8 / 255),
               Color(red: 0x5B / 255, green: 0x6B / 255, blue: 0x82 / 255))
    }
}

/// The button: blue while connected / busy, orange otherwise; 16pt
/// corners, 12 x 6 padding, 12pt bold white text (Android sizes).
private struct ActionPill: View {
    let entry: UnbarEntry

    var body: some View {
        Text(entry.isConnected || entry.isBusy ? entry.disconnectLabel : entry.connectLabel)
            .font(.system(size: 12, weight: .bold))
            .foregroundColor(.white)
            .lineLimit(1)
            .padding(.horizontal, 12)
            .padding(.vertical, 6)
            .background(RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(entry.isConnected ? unbarBlue : unbarOrange))
    }
}

private struct ActionButton: View {
    let entry: UnbarEntry

    @ViewBuilder
    var body: some View {
        if entry.serverName.isEmpty {
            // No server: open the app (Android opens MainActivity).
            Link(destination: URL(string: "unbar://open")!) { ActionPill(entry: entry) }
        } else if #available(iOS 17.0, *) {
            Button(intent: ToggleVPNIntent()) { ActionPill(entry: entry) }
                .buttonStyle(.plain)
        } else {
            Link(destination: URL(string: "unbar://toggle")!) { ActionPill(entry: entry) }
        }
    }
}

struct UnbarWidgetView: View {
    let entry: UnbarEntry
    @Environment(\.widgetFamily) private var family

    var body: some View {
        Group {
            if family == .systemSmall {
                small
            } else {
                bar
            }
        }
        .environment(\.layoutDirection, entry.rtl ? .rightToLeft : .leftToRight)
        .widgetURL(URL(string: "unbar://open"))
        .unbarWidgetBackground(Color("WidgetBackground"))
    }

    /// Android's Model A row: wordmark 72 x 20, " - name", the pill.
    private var bar: some View {
        HStack(spacing: 0) {
            Image("Wordmark")
                .resizable()
                .scaledToFit()
                .frame(width: 72, height: 20)
                .accessibility(label: Text("Unbar"))
            if !entry.serverName.isEmpty {
                Text(" - \(entry.serverName)")
                    .font(.system(size: 13, weight: .medium))
                    .foregroundColor(Color("WidgetBody"))
                    .lineLimit(1)
                    .padding(.trailing, 8)
                Spacer(minLength: 0)
            } else {
                Spacer(minLength: 0)
            }
            // (1.0.5, F1) Status pill, same label and tone as the home
            // card, between the server name and the action button.
            StatusPill(entry: entry)
                .padding(.trailing, 8)
            ActionButton(entry: entry)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 6)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    /// The same content stacked for the small square.
    private var small: some View {
        VStack(alignment: .leading, spacing: 8) {
            Image("Wordmark")
                .resizable()
                .scaledToFit()
                .frame(width: 72, height: 20)
                .accessibility(label: Text("Unbar"))
            if !entry.serverName.isEmpty {
                Text(entry.serverName)
                    .font(.system(size: 13, weight: .medium))
                    .foregroundColor(Color("WidgetBody"))
                    .lineLimit(2)
            }
            // (1.0.5, F1) Status pill, same label and tone as the home card.
            StatusPill(entry: entry)
            Spacer(minLength: 0)
            ActionButton(entry: entry)
        }
        .padding(12)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
    }
}

extension View {
    /// iOS 17 draws a widget's background through containerBackground;
    /// earlier versions take a plain background.
    @ViewBuilder
    func unbarWidgetBackground(_ color: Color) -> some View {
        if #available(iOSApplicationExtension 17.0, *) {
            self.containerBackground(color, for: .widget)
        } else {
            self.background(color)
        }
    }
}

struct UnbarWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: WidgetState.kind, provider: UnbarProvider()) { entry in
            UnbarWidgetView(entry: entry)
        }
        .configurationDisplayName("Unbar")
        .description(Text(LocalizedStringKey("widget.description")))
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}

// MARK: - Live Activity (Android connected notification)

#if canImport(ActivityKit)
@available(iOS 16.1, *)
private struct ActivityDisconnectButton: View {
    let state: UnbarActivityAttributes.ContentState

    @ViewBuilder
    var body: some View {
        if #available(iOS 17.0, *) {
            Button(intent: ToggleVPNIntent()) {
                Text(state.disconnectLabel)
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundColor(.white)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 6)
                    .background(RoundedRectangle(cornerRadius: 16, style: .continuous).fill(unbarBlue))
            }
            .buttonStyle(.plain)
        }
    }
}

@available(iOS 16.1, *)
struct UnbarLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: UnbarActivityAttributes.self) { context in
            // Lock Screen / banner: the "ub" mark, title (server name),
            // the speeds or status line under it, Disconnect.
            HStack(spacing: 12) {
                Image("NotificationUB")
                    .renderingMode(.template)
                    .resizable()
                    .scaledToFit()
                    .frame(width: 24, height: 24)
                    .foregroundColor(unbarBlue)
                VStack(alignment: .leading, spacing: 2) {
                    Text(context.state.title)
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundColor(Color("WidgetBody"))
                        .lineLimit(1)
                    Text(context.state.line)
                        .font(.system(size: 13))
                        .foregroundColor(Color("WidgetMuted"))
                        .lineLimit(1)
                }
                Spacer(minLength: 0)
                ActivityDisconnectButton(state: context.state)
            }
            .padding(16)
            .environment(\.layoutDirection, context.state.rtl ? .rightToLeft : .leftToRight)
            .activityBackgroundTint(Color("WidgetBackground"))
            .activitySystemActionForegroundColor(unbarBlue)
            .widgetURL(URL(string: "unbar://open"))
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Image("NotificationUB")
                        .renderingMode(.template)
                        .resizable()
                        .scaledToFit()
                        .frame(width: 24, height: 24)
                        .foregroundColor(unbarOrange)
                }
                DynamicIslandExpandedRegion(.center) {
                    Text(context.state.title)
                        .font(.system(size: 15, weight: .semibold))
                        .lineLimit(1)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    ActivityDisconnectButton(state: context.state)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    Text(context.state.line)
                        .font(.system(size: 13))
                        .lineLimit(1)
                }
            } compactLeading: {
                Image("NotificationUB")
                    .renderingMode(.template)
                    .resizable()
                    .scaledToFit()
                    .frame(width: 18, height: 18)
                    .foregroundColor(unbarOrange)
            } compactTrailing: {
                Text(context.state.line)
                    .font(.system(size: 11))
                    .lineLimit(1)
                    .frame(maxWidth: 90)
            } minimal: {
                Image("NotificationUB")
                    .renderingMode(.template)
                    .resizable()
                    .scaledToFit()
                    .frame(width: 18, height: 18)
                    .foregroundColor(unbarOrange)
            }
            .widgetURL(URL(string: "unbar://open"))
        }
    }
}
#endif

@main
struct UnbarWidgets: WidgetBundle {
    @WidgetBundleBuilder
    var body: some Widget {
        UnbarWidget()
        #if canImport(ActivityKit)
        if #available(iOS 16.1, *) {
            UnbarLiveActivity()
        }
        #endif
    }
}
