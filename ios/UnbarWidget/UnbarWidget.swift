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

    var isConnected: Bool { status == "connected" }
    var isBusy: Bool { status == "connecting" || status == "disconnecting" }

    static func current() -> UnbarEntry {
        return UnbarEntry(date: Date(), status: WidgetState.status, serverName: WidgetState.serverName,
                          connectLabel: WidgetState.connectLabel, disconnectLabel: WidgetState.disconnectLabel,
                          rtl: WidgetState.rtl)
    }
}

struct UnbarProvider: TimelineProvider {
    func placeholder(in context: Context) -> UnbarEntry {
        return UnbarEntry(date: Date(), status: "disconnected", serverName: "", connectLabel: "Connect",
                          disconnectLabel: "Disconnect", rtl: false)
    }

    func getSnapshot(in context: Context, completion: @escaping (UnbarEntry) -> Void) {
        completion(UnbarEntry.current())
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<UnbarEntry>) -> Void) {
        // Never polls: the app and the extension reload it on change.
        completion(Timeline(entries: [UnbarEntry.current()], policy: .never))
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
