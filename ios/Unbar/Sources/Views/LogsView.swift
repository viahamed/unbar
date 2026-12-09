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
    // (tags "[SoarPath]" / "[Streams]") are hidden by default, and
    // (1.0.5-beta53 iOS, Android beta48) the merged "[Stats]" and
    // "[SoarStream]" lines too. The shared log itself is untouched,
    // so nothing is lost.
    // Note: on iOS the live stats normally travel via SharedKey.stats,
    // not the log, so this is a symmetric guard with the Android
    // screen (LogsScreen.kt) for any such line that lands here.
    private var displayedLines: [String] {
        showDetails ? lines : lines.filter { !Self.isPeriodic($0) }
    }

    private static func isPeriodic(_ line: String) -> Bool {
        line.contains("[SoarPath]") || line.contains("[Streams]")
            || line.contains("[Stats]") || line.contains("[SoarStream]")
    }

    public init() {}

    public var body: some View {
        List {
            Section {
                // (1.0.5-beta53 iOS) The app's own switch, like
                // Android's UnbarSwitch — never the system Toggle.
                TCPModeSwitchRow(label: loc.tr("logs.show_details"), isOn: $showDetails)
            }
            if displayedLines.isEmpty {
                if lines.isEmpty {
                    Text(loc.tr("logs.empty"))
                        .foregroundColor(.secondary)
                }
            }
            ForEach(displayedLines, id: \.self) { line in
                Text(line)
                    .font(.caption)
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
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
}
