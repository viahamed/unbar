// HistoryView.swift — connection history list (1.0.15).
//
// (1.0.5-beta53 iOS, Android HistoryScreen) A "This month" card with
// the month's total, then the last 30 sessions as cards: server name
// and start time, zone, how long it lasted (HH:MM:SS) and how much data
// it moved. With no session yet, a centred clock icon and the Android
// empty-state line.

import SwiftUI

public struct HistoryView: View {
    @EnvironmentObject private var loc: LocalizationManager
    @State private var sessions: [HistorySession] = []

    public init() {}

    public var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                monthCard
                if sessions.isEmpty {
                    emptyState
                } else {
                    ForEach(sessions) { session in
                        sessionCard(session)
                    }
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
        }
        .background(Color("AppBackground").edgesIgnoringSafeArea(.all))
        .navigationBarTitle(loc.tr("history.title"), displayMode: .inline)
        .onAppear {
            sessions = ConnectionHistoryStore.shared.sessions()
        }
    }

    /// Android: data-usage icon and "This month" on the left, the total
    /// in bold on the right.
    private var monthCard: some View {
        HStack(alignment: .center) {
            HStack(spacing: 8) {
                Image(systemName: "chart.pie.fill")
                    .foregroundColor(Color("BrandBlue"))
                    .frame(width: 24, height: 24, alignment: .center)
                Text(loc.tr("history.month_label"))
                    .font(.system(size: 15, weight: .semibold))
            }
            Spacer()
            Text(StatsStore.formatBytes(ConnectionHistoryStore.shared.monthBytes()))
                .font(.system(size: 17, weight: .bold))
        }
        .padding(16)
        .background(Color("Surface"))
        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
        .accessibilityElement(children: .combine)
    }

    private var emptyState: some View {
        VStack(spacing: 10) {
            Image(systemName: "clock.arrow.circlepath")
                .font(.system(size: 22))
                .foregroundColor(.secondary)
                .frame(width: 24, height: 24, alignment: .center)
            Text(loc.tr("history.empty"))
                .font(.subheadline)
                .foregroundColor(.secondary)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity)
        .padding(24)
    }

    private func sessionCard(_ session: HistorySession) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .center) {
                Text(session.serverName)
                    .font(.system(size: 15, weight: .bold))
                    .lineLimit(1)
                Spacer()
                Text(formatDate(session.startedAt))
                    .font(.system(.caption, design: .monospaced))
                    .foregroundColor(.secondary)
            }
            Text(session.serverZone)
                .font(.system(.footnote, design: .monospaced))
                .foregroundColor(.secondary)
                .lineLimit(1)
            HStack(spacing: 16) {
                Text(formatDuration(session.duration))
                Text(StatsStore.formatBytes(session.totalBytes))
            }
            .font(.system(size: 15, weight: .semibold))
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .background(Color("Surface"))
        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
        .accessibilityElement(children: .combine)
    }

    /// (1.0.5-beta53 iOS, Android beta48) Month names and digits follow
    /// the app language (Persian in fa), always on the Gregorian calendar
    /// whatever the phone's calendar setting, as "MMM d, HH:mm" in the
    /// language's own order.
    private func formatDate(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.locale = Locale(identifier: loc.effectiveCode)
        formatter.setLocalizedDateFormatFromTemplate("MMMd HHmm")
        return formatter.string(from: date)
    }

    /// Android formatElapsed: HH:MM:SS.
    private func formatDuration(_ duration: TimeInterval) -> String {
        let total = max(0, Int(duration))
        return String(format: "%02d:%02d:%02d", total / 3600, (total % 3600) / 60, total % 60)
    }
}
