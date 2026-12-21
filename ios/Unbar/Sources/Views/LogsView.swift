// LogsView.swift — capped debug log.
//
// Lines are written by the app and the extension into the shared App
// Group (see SharedLog). The log is capped at 500 lines (Android
// LogStore). The title shows the count ("View logs (n/500)"), Copy
// copies the whole buffer, details included, like Android's export. It never
// contains the SOCKS password or the server key.

import SwiftUI

public struct LogsView: View {
    @EnvironmentObject private var loc: LocalizationManager
    @State private var lines: [String] = []
    @State private var showDetails = false
    @State private var showingClearConfirm = false
    @State private var copied = false

    // Display-time filter only: the periodic 20s path/stream lines
    // (tags "SoarPath" / "Streams") are hidden by default, and
    // (1.0.5-beta53 iOS, Android beta48) the merged "Stats" and
    // "SoarStream" lines too. The shared log itself is untouched, so
    // nothing is lost and Copy still copies the whole buffer.
    private var displayedLines: [String] {
        showDetails ? lines : lines.filter { !Self.isPeriodic($0) }
    }

    private static let periodicTags: Set<String> = ["SoarPath", "Streams", "Stats", "SoarStream"]

    private static func isPeriodic(_ line: String) -> Bool {
        let entry = SharedLog.parse(line)
        if periodicTags.contains(entry.tag) { return true }
        // Lines written before tags existed carried "[Stats] " etc.
        return line.contains("[SoarPath]") || line.contains("[Streams]")
            || line.contains("[Stats]") || line.contains("[SoarStream]")
    }

    public init() {}

    public var body: some View {
        // (Android LogsScreen) The Show details row, then one card per
        // entry (outer radius, surface), newest first; lazy so 500
        // entries stay cheap.
        ScrollView {
            LazyVStack(alignment: .leading, spacing: 6) {
                if !lines.isEmpty {
                    // The app's own switch, like Android's UnbarSwitch —
                    // never the system Toggle.
                    TCPModeSwitchRow(label: loc.tr("logs.show_details"), isOn: $showDetails)
                        .padding(.vertical, 4)
                } else {
                    Text(loc.tr("logs.empty"))
                        .font(.subheadline)
                        .foregroundColor(.secondary)
                        .padding(12)
                }
                ForEach(Array(displayedLines.reversed().enumerated()), id: \.offset) { _, line in
                    logRow(SharedLog.parse(line))
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
        }
        .background(Color("AppBackground").edgesIgnoringSafeArea(.all))
        .navigationBarTitle("\(loc.tr("settings.logs")) (\(lines.count)/\(SharedLog.maxLines))", displayMode: .inline)
        // (1.0.5-beta53 iOS, Android LogsScreen) Copy and Clear icons,
        // scale on press.
        .navigationBarItems(trailing: HStack(spacing: 4) {
            Button(action: {
                UIPasteboard.general.string = lines.joined(separator: "\n")
                copied = true
            }) {
                Image(systemName: copied ? "checkmark" : "doc.on.doc")
                    .font(.system(size: 17, weight: .medium))
                    .foregroundColor(Color("BrandBlue"))
                    .frame(width: 44, height: 44, alignment: .center)
                    .contentShape(Rectangle())
            }
            .buttonStyle(ScaleOnPressStyle(pressedScale: 0.85))
            .accessibility(label: Text(loc.tr("common.copy")))
            Button(action: { showingClearConfirm = true }) {
                Image(systemName: "trash")
                    .font(.system(size: 17, weight: .medium))
                    .foregroundColor(Color("BrandBlue"))
                    .frame(width: 44, height: 44, alignment: .center)
                    .contentShape(Rectangle())
            }
            .buttonStyle(ScaleOnPressStyle(pressedScale: 0.85))
            .accessibility(label: Text(loc.tr("logs.clear")))
        })
        .onAppear {
            lines = SharedLog.read()
        }
        .alert(isPresented: $showingClearConfirm) {
            Alert(title: Text(loc.tr("logs.clear_title")),
                  message: Text(loc.tr("logs.clear_message")),
                  primaryButton: .default(Text(loc.tr("logs.clear"))) {
                    SharedLog.clear()
                    lines = []
                  },
                  secondaryButton: .cancel(Text(loc.tr("common.cancel"))))
        }
    }

    private func logRow(_ entry: LogEntry) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack(spacing: 8) {
                if !entry.time.isEmpty {
                    Text(entry.time).foregroundColor(.secondary)
                }
                Text(entry.level.rawValue)
                    .foregroundColor(entry.level == .info ? Color("BrandBlue") : Color("BrandOrange"))
                if !entry.tag.isEmpty {
                    Text(entry.tag).foregroundColor(.secondary)
                }
            }
            .font(.system(size: 11, design: .monospaced))
            Text(entry.message)
                .font(.system(size: 12, design: .monospaced))
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .background(Color("Surface"))
        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
        // Log text is English, numbers and addresses: left-to-right
        // even in the Persian locale.
        .environment(\.layoutDirection, .leftToRight)
    }
}
