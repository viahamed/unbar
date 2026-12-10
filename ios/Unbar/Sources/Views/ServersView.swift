// ServersView.swift — list, add, edit, delete and test servers.
//
// The active server is the one the VPN connects to. "Auto-select
// fastest" tests every server and activates the quickest one that
// works. Config import (pasted link) and export (QR code) live here.
//
// Add (1.0.19, Model C): the + action opens ONE "Add" sheet with
// three cards — Import config, Add server, Subscription — and each
// form has a "< Back" link to the cards. The subscription section
// below renders ONLY when at least one subscription exists.

import SwiftUI

/// (1.0.5-beta53 iOS, Android ServersScreen) The one alert the screen
/// shows at a time: a delete confirmation. iOS 14
/// keeps only one .alert per view, so they share one item.
private enum ServersAlert: Identifiable {
    case deleteServer(Server)
    case deleteSubscription(Subscription)

    var id: String {
        switch self {
        case .deleteServer(let s): return "server-" + s.id.uuidString
        case .deleteSubscription(let s): return "sub-" + s.id.uuidString
        }
    }
}

private enum AddSheetPage {
    case cards
    case importConfig
    case manual
    case subscription
}

public struct ServersView: View {
    @EnvironmentObject private var settings: AppSettings
    @EnvironmentObject private var vpn: VPNManager
    @EnvironmentObject private var loc: LocalizationManager
    @EnvironmentObject private var router: TabRouter
    @ObservedObject private var subscriptions = SubscriptionStore.shared

    @State private var editingServer: Server?
    @State private var showingAdd = false
    @State private var addPage: AddSheetPage = .cards
    @State private var importText = ""
    @State private var alert: ServersAlert?
    /// A validation error for the import alert (nil = not a valid link).
    @State private var importErrorText: String?
    /// Shown on the Import page itself: an alert on the screen behind
    /// the open sheet would never appear.
    @State private var showImportError = false
    @State private var showingScanner = false
    /// A subscription link the QR scanner read; the Subscription page
    /// opens with it once the scanner sheet has closed.
    @State private var scannedSubscriptionURL: String?
    @State private var subURL = ""
    @State private var subAdding = false
    @State private var subStatusText: String?
    // Id of the subscription being edited in the Add sheet, or nil
    // when the sheet is adding a new one. Set by the pencil on a
    // subscription row; cleared when the sheet opens for adding.
    @State private var editingSubscriptionId: UUID?
    @State private var exportingServer: Server?
    @State private var testingId: UUID?
    @State private var autoSelecting = false
    @State private var autoSelectMessage: String?

    public init() {}

    public var body: some View {
        NavigationView {
            ScrollView {
                VStack(spacing: 14) {
                    TutorialAccordion(sections: serversTutorialSections, asCard: true)
                    // (1.0.5-beta53 iOS, Android ServersScreen order):
                    // tutorial, subscriptions, the two chips, then the
                    // servers (or the empty-state card).
                    subscriptionSection
                    // (1.0.5-beta53 iOS, Android) Adding is the floating
                    // + button now (overlay below), not a row.
                    // (1.0.5) Two toggle chips, side by side, in the app's
                    // own chip style (like the MTU chips in Settings).
                    // "Fastest" picks the fastest server on every connect
                    // (and once right away when turned on); "Auto switch"
                    // is the automatic server switch. Explanations live in
                    // the tutorial.
                    HStack(spacing: 10) {
                        toggleChip(selected: settings.autoSelectOnConnect,
                                   busy: autoSelecting,
                                   icon: "wand.and.stars",
                                   title: loc.tr("servers.auto_select_short")) {
                            settings.autoSelectOnConnect.toggle()
                            if settings.autoSelectOnConnect && (vpn.state == .disconnected || vpn.state == .invalid) {
                                autoSelect()
                            }
                        }
                        toggleChip(selected: settings.autoFailover,
                                   busy: false,
                                   icon: "arrow.left.arrow.right",
                                   title: loc.tr("servers.auto_failover_short")) {
                            settings.autoFailover.toggle()
                        }
                    }
                    if let message = autoSelectMessage {
                        Text(message)
                            .font(.footnote)
                            .foregroundColor(.secondary)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    if settings.servers.isEmpty {
                        emptyCard
                    } else {
                        ForEach(settings.servers) { server in
                            serverRow(server)
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
                // Room for the floating + button over the last row.
                .padding(.bottom, 72)
            }
            // (1.0.5-beta53 iOS, Android ServersScreen FAB) The floating
            // + button: orange, white plus, 56pt, 16pt corners, bottom
            // end 16pt in, on the capsule's row; scales on press. Hidden
            // while the capsule is open (the see-through capsule would
            // show it behind, Android beta52).
            .overlay(addFab, alignment: .bottomTrailing)
            // (1.0.2) Cloud theme: page background behind the cards.
            .background(Color("AppBackground").edgesIgnoringSafeArea(.all))
            .navigationBarTitle(loc.tr("servers.title"), displayMode: .large)
            .sheet(isPresented: $showingAdd) {
                addSheet
                    .environmentObject(settings)
                    .environmentObject(vpn)
                    .environmentObject(loc)
            }
            .sheet(item: $editingServer) { server in
                ServerEditView(server: server)
                    .environmentObject(settings)
                    .environmentObject(vpn)
                    .environmentObject(loc)
            }
            .sheet(item: $exportingServer) { server in
                ExportView(server: server)
                    .environmentObject(settings)
                    .environmentObject(loc)
            }
            .alert(item: $alert) { which in
                makeAlert(which)
            }
        }
    }

    private var addFab: some View {
        Group {
            if !router.capsuleExpanded {
                Button(action: openAddSheet) {
                    Image(systemName: "plus")
                        .font(.system(size: 22, weight: .semibold))
                        .foregroundColor(.white)
                        .frame(width: 56, height: 56, alignment: .center)
                        .background(RoundedRectangle(cornerRadius: 16, style: .continuous)
                            .fill(Color("BrandOrange")))
                        .contentShape(RoundedRectangle(cornerRadius: 16, style: .continuous))
                }
                .buttonStyle(ScaleOnPressStyle())
                .accessibility(label: Text(loc.tr("servers.add_sheet_title")))
                .padding(.trailing, 16)
                .padding(.bottom, 16)
                .transition(.opacity)
            }
        }
        .animation(.easeInOut(duration: 0.2), value: router.capsuleExpanded)
    }

    // MARK: - Tutorial (1.0.30)

    /// Servers Tutorial (top of the Servers screen): the 6
    /// server topics, ungrouped. Text via loc.tr.
    private var serversTutorialSections: [TutorialSection] {
        [TutorialSection(topics: [
            TutorialTopic(titleKey: "tutorial.servers.add.title",
                          bodyKey: "tutorial.servers.add.body"),
            TutorialTopic(titleKey: "tutorial.servers.import.title",
                          bodyKey: "tutorial.servers.import.body"),
            TutorialTopic(titleKey: "tutorial.servers.subscription.title",
                          bodyKey: "tutorial.servers.subscription.body"),
            TutorialTopic(titleKey: "tutorial.servers.latency.title",
                          bodyKey: "tutorial.servers.latency.body"),
            TutorialTopic(titleKey: "tutorial.servers.failover.title",
                          bodyKey: "tutorial.servers.failover.body"),
            TutorialTopic(titleKey: "tutorial.servers.edit.title",
                          bodyKey: "tutorial.servers.edit.body"),
        ])]
    }

    // MARK: - Rows

    // V1 compact server card: status dot + name + badge + latency
    // pill on the top row, mono zone below, a divider, then the four
    // action icons spread across one row. Selected = filled blue dot
    // + blue border; unselected = hollow grey dot + grey border.
    private func toggleChip(selected: Bool, busy: Bool, icon: String, title: String,
                            action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if busy {
                    ActivityIndicator(color: selected ? .white : UIColor(named: "BrandBlue"))
                } else {
                    Image(systemName: selected ? "checkmark" : icon)
                }
                Text(title).lineLimit(1)
            }
            .font(.system(size: 15, weight: selected ? .semibold : .regular))
            .frame(maxWidth: .infinity)
            .frame(height: 34)
            .background(selected ? Color("BrandBlue") : Color("SurfaceVariant"))
            .foregroundColor(selected ? .white : Color("BrandBlue"))
            .clipShape(Capsule())
            .overlay(Capsule().stroke(Color("BrandBlue"), lineWidth: selected ? 0 : 1))
        }
        .buttonStyle(ScaleOnPressStyle())
    }

    private func serverRow(_ server: Server) -> some View {
        let active = settings.activeServerId == server.id
            || (settings.activeServerId == nil && settings.servers.first?.id == server.id)
        return VStack(alignment: .leading, spacing: 0) {
            Button(action: { settings.selectServer(server) }) {
                VStack(alignment: .leading, spacing: 4) {
                    HStack(alignment: .center, spacing: 6) {
                        Image(systemName: active ? "circle.fill" : "circle")
                            .font(.system(size: 10))
                            .foregroundColor(active ? Color("BrandBlue") : Color("Muted"))
                        Text(server.name)
                            .font(.system(size: 16, weight: .bold))
                            .lineLimit(1)
                        if server.subscriptionId != nil {
                            // (1.0.5-beta53 iOS, Android beta52): solid
                            // orange (#F7853A), white text, radius 6.
                            Text(loc.tr("subscription.badge"))
                                .font(.system(size: 11, weight: .semibold))
                                .lineLimit(1)
                                .padding(.horizontal, 6)
                                .padding(.vertical, 2)
                                .foregroundColor(.white)
                                .background(UnbarColors.orange)
                                .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
                        }
                        Spacer()
                        latencyPill(server)
                    }
                    Text(server.zone)
                        .font(.system(.caption, design: .monospaced))
                        .foregroundColor(.secondary)
                        .padding(.leading, 16)
                }
            }
            .buttonStyle(ScaleOnPressStyle())
            Divider()
                .padding(.top, 10)
            HStack(alignment: .center, spacing: 0) {
                Button(action: { test(server) }) {
                    if testingId == server.id {
                        ActivityIndicator()
                    } else {
                        Image(systemName: "gauge")
                    }
                }
                .buttonStyle(ScaleOnPressStyle(tinted: true))
                .disabled(testingId != nil)
                .frame(maxWidth: .infinity)
                // (Android contentDescription) Screen-reader names for
                // the icon-only buttons: Test, Export config, Edit, Delete.
                .accessibility(label: Text(loc.tr("servers.test")))
                Button(action: { exportingServer = server }) {
                    Image(systemName: "qrcode")
                }
                .buttonStyle(ScaleOnPressStyle(tinted: true))
                .frame(maxWidth: .infinity)
                .accessibility(label: Text(loc.tr("servers.export_config")))
                Button(action: { editingServer = server }) {
                    Image(systemName: "pencil")
                }
                .buttonStyle(ScaleOnPressStyle(tinted: true))
                .frame(maxWidth: .infinity)
                .accessibility(label: Text(loc.tr("common.edit")))
                Button(action: { alert = .deleteServer(server) }) {
                    Image(systemName: "trash")
                        .foregroundColor(Color("AccentColor"))
                }
                .buttonStyle(ScaleOnPressStyle(tinted: true))
                .frame(maxWidth: .infinity)
                .accessibility(label: Text(loc.tr("common.delete")))
            }
            .foregroundColor(Color("BrandBlue"))
            .buttonStyle(ScaleOnPressStyle())
            .padding(.top, 6)
        }
        .padding(UnbarRadius.cardPadding)
        .background(Color("Surface"))
        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous)
                .stroke(active ? Color("BrandBlue") : Color("Outline"), lineWidth: active ? 2 : 1)
        )
    }

    /// The latency at the right of the card's top row (Android
    /// ServersScreen): a spinner while testing; a light-blue pill
    /// while a measurement exists, followed by "(dial)" when it is the
    /// connect-time dial time rather than the real generate_204 ping;
    /// orange "Unreachable" when the last test failed; nothing when
    /// never tested.
    @ViewBuilder
    private func latencyPill(_ server: Server) -> some View {
        if testingId == server.id {
            ActivityIndicator()
        } else if let latency = server.lastLatencyMs {
            HStack(alignment: .center, spacing: 4) {
                Text("\u{200E}\(latency) ms")
                    .font(.system(size: 12, weight: .bold))
                    .foregroundColor(Color("BrandBlue"))
                    .lineLimit(1)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 4)
                    .background(Color("BrandBlue").opacity(0.12))
                    .clipShape(Capsule())
                if server.lastLatencyProbe == Server.probeDial {
                    Text(loc.tr("servers.latency_probe_dial"))
                        .font(.system(size: 11))
                        .foregroundColor(.secondary)
                        .lineLimit(1)
                }
            }
        } else if server.lastTestFailed {
            Text(loc.tr("servers.unreachable"))
                .font(.system(size: 12, weight: .medium))
                .foregroundColor(Color("BrandOrange"))
                .lineLimit(1)
        }
    }

    /// (Android servers_empty card) Shown instead of the server list
    /// while no server exists: bold title and the no-preset note.
    private var emptyCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(loc.tr("servers.empty_title"))
                .font(.system(size: 17, weight: .bold))
            Text(loc.tr("servers.empty_body"))
                .font(.subheadline)
                .foregroundColor(.secondary)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(22)
        .background(Color("Surface"))
        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
    }

    // MARK: - Alerts

    /// (1.0.5-beta5 H5 on Android) Delete confirmations: the server
    /// dialog names the server and says what happens to the active
    /// server; the subscription dialog names the link and the number
    /// of servers that go with it, and says so when the active server
    /// belongs to it. Same text as Android.
    private func makeAlert(_ which: ServersAlert) -> Alert {
        switch which {
        case .deleteServer(let server):
            var lines = [loc.tr("servers.delete_message", server.name)]
            if isActive(server) {
                if let next = settings.servers.first(where: { $0.id != server.id }) {
                    lines.append(loc.tr("servers.delete_active_switch", next.name))
                } else {
                    lines.append(loc.tr("servers.delete_active_last"))
                }
            }
            return Alert(title: Text(loc.tr("servers.delete_title")),
                         message: Text(lines.joined(separator: "\n\n")),
                         primaryButton: .default(Text(loc.tr("common.delete"))) {
                             deleteServer(server)
                         },
                         secondaryButton: .cancel(Text(loc.tr("common.cancel"))))
        case .deleteSubscription(let sub):
            var lines = [loc.tr("subscription.delete_message", sub.url, sub.serverCount)]
            let activeId = settings.activeServer?.id
            if settings.servers.contains(where: { $0.subscriptionId == sub.id && $0.id == activeId }) {
                lines.append(loc.tr("subscription.delete_active_note"))
            }
            return Alert(title: Text(loc.tr("subscription.delete_title")),
                         message: Text(lines.joined(separator: "\n\n")),
                         primaryButton: .default(Text(loc.tr("common.delete"))) {
                             subscriptions.deleteSubscription(id: sub.id)
                         },
                         secondaryButton: .cancel(Text(loc.tr("common.cancel"))))
        }
    }

    private func isActive(_ server: Server) -> Bool {
        settings.activeServerId == server.id
            || (settings.activeServerId == nil && settings.servers.first?.id == server.id)
    }

    /// Delete one server (trash icon in the card action row): the
    /// same path as the old swipe-to-delete, via the row's index.
    private func deleteServer(_ server: Server) {
        if let index = settings.servers.firstIndex(where: { $0.id == server.id }) {
            settings.deleteServer(at: IndexSet(integer: index))
        }
    }

    // MARK: - Subscription section (only when >= 1 subscription)

    private var subscriptionSection: some View {
        Group {
            if !subscriptions.subscriptions.isEmpty {
                subscriptionCard
                ForEach(subscriptions.subscriptions) { sub in
                    subscriptionRow(sub)
                        .padding(UnbarRadius.cardPadding)
                        .background(Color("Surface"))
                        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
                }
            }
        }
    }

    /// The V1 subscription banner: orange-bordered card with a book
    /// icon + "Subscription" + the status on the right, the
    /// auto-update toggle row, and the HTTPS note.
    private var subscriptionCard: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(alignment: .center, spacing: 8) {
                Image(systemName: "book")
                    .foregroundColor(Color("BrandOrange"))
                Text(loc.tr("subscription.title"))
                    .font(.system(size: 16, weight: .bold))
                Spacer()
                subscriptionStatusView
            }
            if let errorMessage = subscriptionErrorMessage {
                Text(errorMessage)
                    .font(.footnote)
                    .foregroundColor(Color("AccentColor"))
            }
            TCPModeSwitchRow(label: loc.tr("subscription.auto_update"),
                             isOn: $settings.autoUpdateSubscriptions)
            NoteText(loc.tr("subscription.https_note"))
        }
        .padding(UnbarRadius.cardPadding)
        .background(Color("Surface"))
        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous)
                .stroke(Color("BrandOrange"), lineWidth: 1.5)
        )
    }

    /// The effective subscription status: the store's status, or the
    /// latest subscription's state when the store has none yet (same
    /// fallback as Android's effectiveSubscriptionStatus).
    private var effectiveSubscriptionStatus: SubscriptionStatus {
        if let status = subscriptions.status { return status }
        if let latest = subscriptions.subscriptions
            .filter({ $0.lastUpdated != nil })
            .max(by: { ($0.lastUpdated ?? .distantPast) < ($1.lastUpdated ?? .distantPast) }) {
            return .updated(serverCount: latest.serverCount, skippedCount: 0)
        }
        return .neverUpdated
    }

    /// The error message for the current status, or nil when the
    /// status is not an error. Kept out of the view builder so the
    /// banner can use a plain `if let`.
    private var subscriptionErrorMessage: String? {
        if case .error(let kind, let detail) = effectiveSubscriptionStatus {
            return subscriptionErrorText(kind: kind, detail: detail)
        }
        return nil
    }

    /// The status at the right of the banner header: Updated is an
    /// orange pill with the server count; Updating a spinner + text;
    /// NeverUpdated muted text. Error is rendered below the header.
    @ViewBuilder
    private var subscriptionStatusView: some View {
        switch effectiveSubscriptionStatus {
        case .updated(let count, _):
            Text(loc.tr("subscription.status_pill", count))
                .font(.system(size: 13, weight: .semibold))
                .foregroundColor(.white)
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(Color("BrandOrange"))
                .clipShape(Capsule())
        case .updating:
            HStack(alignment: .center, spacing: 6) {
                ActivityIndicator(color: UIColor(named: "BrandOrange"))
                Text(loc.tr("subscription.updating"))
                    .font(.footnote)
                    .foregroundColor(Color("BrandOrange"))
            }
        case .neverUpdated:
            Text(loc.tr("subscription.never_updated"))
                .font(.footnote)
                .foregroundColor(.secondary)
        case .error:
            EmptyView()
        }
    }

    private func subscriptionRow(_ sub: Subscription) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(sub.url)
                .font(.subheadline)
                .lineLimit(2)
            HStack(spacing: 12) {
                Text(sub.lastUpdated.map { loc.tr("subscription.last_updated", shortDate($0)) }
                     ?? loc.tr("subscription.never_updated"))
                Text(loc.tr("subscription.server_count", sub.serverCount))
            }
            .font(.caption)
            .foregroundColor(.secondary)
            HStack(spacing: 16) {
                Button(action: { refreshSubscription(sub) }) {
                    HStack(spacing: 4) {
                        if subscriptions.updatingIds.contains(sub.id) {
                            ActivityIndicator()
                        } else {
                            Image(systemName: "arrow.clockwise")
                        }
                        Text(loc.tr("subscription.refresh"))
                    }
                }
                .buttonStyle(ScaleOnPressStyle(tinted: true))
                .disabled(subscriptions.updatingIds.contains(sub.id))
                Button(action: { editSubscription(sub) }) {
                    HStack(spacing: 4) {
                        Image(systemName: "pencil")
                        Text(loc.tr("common.edit"))
                    }
                }
                .buttonStyle(ScaleOnPressStyle(tinted: true))
                Button(action: { alert = .deleteSubscription(sub) }) {
                    HStack(spacing: 4) {
                        Image(systemName: "trash")
                        Text(loc.tr("common.delete"))
                    }
                }
                .buttonStyle(ScaleOnPressStyle(tinted: true))
                .foregroundColor(Color("BrandOrange"))
            }
            .font(.subheadline)
            .foregroundColor(Color("BrandBlue"))
            .buttonStyle(ScaleOnPressStyle())
        }
    }

    private func shortDate(_ date: Date) -> String {
        let formatter = DateFormatter()
        formatter.dateStyle = .medium
        formatter.timeStyle = .short
        formatter.locale = Locale(identifier: loc.effectiveCode)
        return formatter.string(from: date)
    }

    private func subscriptionErrorText(kind: SubscriptionErrorKind, detail: String?) -> String {
        switch kind {
        case .emptyURL:
            return loc.tr("subscription.error_empty_url")
        case .httpScheme, .nonHttpsScheme:
            return loc.tr("subscription.error_http_scheme")
        case .invalidURL:
            return loc.tr("subscription.error_invalid_url")
        case .httpStatus:
            return loc.tr("subscription.error_http_status", detail ?? "")
        case .invalidFormat:
            return loc.tr("subscription.error_invalid_format")
        case .network:
            return loc.tr("subscription.error_network", detail ?? "")
        }
    }

    // MARK: - Add sheet (Model C)

    private func openAddSheet() {
        editingSubscriptionId = nil
        addPage = .cards
        showingAdd = true
    }

    private var addSheet: some View {
        Group {
            if addPage == .manual {
                // ServerEditView brings its own NavigationView; its
                // leading item is "< Back" to the cards.
                ServerEditView(server: nil, onBack: { addPage = .cards })
                    .environmentObject(settings)
                    .environmentObject(vpn)
                    .environmentObject(loc)
            } else {
                NavigationView {
                    addSheetBody
                        .navigationBarTitle(loc.tr("servers.add_sheet_title"),
                                            displayMode: .inline)
                        .navigationBarItems(trailing: Button(loc.tr("common.cancel")) {
                            showingAdd = false
                        })
                }
            }
        }
    }

    private var addSheetBody: some View {
        Group {
            switch addPage {
            case .cards:
                cardsPage
            case .importConfig:
                importPage
            case .subscription:
                subscriptionPage
            case .manual:
                EmptyView()
            }
        }
    }

    private var cardsPage: some View {
        List {
            addCard(icon: "square.and.arrow.down",
                    title: loc.tr("servers.import"),
                    subtitle: loc.tr("servers.add_card_import_subtitle")) {
                addPage = .importConfig
            }
            addCard(icon: "server.rack",
                    title: loc.tr("servers.add"),
                    subtitle: loc.tr("servers.add_card_server_subtitle")) {
                addPage = .manual
            }
            addCard(icon: "link",
                    title: loc.tr("subscription.title"),
                    subtitle: loc.tr("servers.add_card_subscription_subtitle")) {
                subStatusText = nil
                editingSubscriptionId = nil
                addPage = .subscription
            }
        }
        .listStyle(GroupedListStyle())
    }

    private func addCard(icon: String, title: String, subtitle: String,
                         action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(alignment: .center, spacing: 12) {
                Image(systemName: icon)
                    .font(.system(size: 24))
                    .foregroundColor(Color("BrandOrange"))
                    .frame(width: 36)
                VStack(alignment: .leading, spacing: 4) {
                    Text(title)
                        .font(.headline)
                        .foregroundColor(.primary)
                    Text(subtitle)
                        .font(.subheadline)
                        .foregroundColor(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Spacer()
                Image(systemName: "chevron.right")
                    .foregroundColor(.secondary)
            }
            .padding(.vertical, 6)
        }
        .buttonStyle(ScaleOnPressStyle())
    }

    private var backButton: some View {
        Button(action: { addPage = .cards }) {
            HStack(spacing: 4) {
                Image(systemName: "chevron.left")
                Text(loc.tr("common.back"))
            }
            .foregroundColor(Color("BrandBlue"))
        }
        .buttonStyle(ScaleOnPressStyle())
    }

    // MARK: - Import page

    private var importPage: some View {
        Form {
            Section {
                backButton
            }
            Section(header: Text(loc.tr("servers.import_title"))) {
                TextField(loc.tr("servers.import_placeholder"),
                          text: $importText)
                    .autocapitalization(.none)
                    .disableAutocorrection(true)
                NoteText(loc.tr("servers.import_hint"))
            }
            Section {
                Button(action: { showingScanner = true }) {
                    HStack {
                        Image(systemName: "qrcode.viewfinder")
                        Text(loc.tr("servers.scan_qr"))
                    }
                }
                .buttonStyle(ScaleOnPressStyle(tinted: true))
                Button(action: pasteImport) {
                    HStack {
                        Image(systemName: "doc.on.clipboard")
                        Text(loc.tr("common.paste"))
                    }
                }
                .buttonStyle(ScaleOnPressStyle(tinted: true))
                Button(action: doImport) {
                    Text(loc.tr("servers.import_button"))
                }
                .buttonStyle(ScaleOnPressStyle(tinted: true))
                .disabled(importText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }
        }
        .alert(isPresented: $showImportError) {
            Alert(title: Text(loc.tr("servers.import_error_title")),
                  message: Text(importErrorText ?? loc.tr("servers.import_invalid")),
                  dismissButton: .default(Text(loc.tr("common.close"))) {
                      importErrorText = nil
                  })
        }
        .sheet(isPresented: $showingScanner, onDismiss: {
            // Switch pages only once the scanner has gone, so the
            // sheet's host (this page) is still there while it closes.
            if let url = scannedSubscriptionURL {
                scannedSubscriptionURL = nil
                subURL = url
                subStatusText = nil
                editingSubscriptionId = nil
                addPage = .subscription
            }
        }) {
            QRScannerView(onCode: { code in
                // (1.0.5-beta53 iOS, Android beta51): a scanned
                // subscription link (an HTTPS URL, as the export
                // sheet's subscription QR carries) opens the
                // Subscription page with the link filled in; the user
                // still taps Add. Anything else re-opens the Import
                // page, pre-filled with the scanned link.
                let scanned = code.trimmingCharacters(in: .whitespacesAndNewlines)
                if scanned.lowercased().hasPrefix("https://") {
                    scannedSubscriptionURL = scanned
                } else {
                    importText = code
                    addPage = .importConfig
                }
            })
            .environmentObject(loc)
        }
    }

    private func pasteImport() {
        if let text = UIPasteboard.general.string {
            importText = text
        }
    }

    /// (Android importConfigString) A valid link is never added here:
    /// it is staged for the app-wide confirmation dialog (server, zone,
    /// key fingerprint, resolver effect, not activated), which opens
    /// once this sheet has closed.
    private func doImport() {
        guard let config = ConfigCodec.importConfig(from: importText) else {
            importErrorText = nil
            showImportError = true
            return
        }
        if let error = ServerValidation.validateEntry(servers: settings.servers, excludeId: nil,
                                                      zone: config.server.zone,
                                                      publicKeyB64: config.server.serverKeyB64) {
            importErrorText = error
            showImportError = true
            return
        }
        importText = ""
        showingAdd = false
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
            settings.pendingImportResolvers = config.resolvers
            settings.pendingImport = config.server
        }
    }

    // MARK: - Subscription page

    private var subscriptionPage: some View {
        Form {
            Section {
                backButton
            }
            Section(header: Text(loc.tr("subscription.title"))) {
                TextField(loc.tr("subscription.url_label"), text: $subURL)
                    .autocapitalization(.none)
                    .disableAutocorrection(true)
                    .keyboardType(.URL)
                NoteText(loc.tr("subscription.https_note"))
            }
            Section {
                Button(action: pasteSubscription) {
                    HStack {
                        Image(systemName: "doc.on.clipboard")
                        Text(loc.tr("common.paste"))
                    }
                }
                .buttonStyle(ScaleOnPressStyle(tinted: true))
                Button(action: saveSubscription) {
                    HStack {
                        Text(loc.tr(editingSubscriptionId != nil ? "common.save" : "servers.add_action"))
                        Spacer()
                        if subAdding {
                            ActivityIndicator()
                        }
                    }
                }
                .buttonStyle(ScaleOnPressStyle(tinted: true))
                .disabled(subURL.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
                          || subAdding)
                if let status = subStatusText {
                    Text(status)
                        .font(.footnote)
                        .foregroundColor(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
    }

    private func pasteSubscription() {
        if let text = UIPasteboard.general.string {
            subURL = text
        }
    }

    // In edit mode the action updates the existing subscription by id
    // (its servers stay linked); otherwise it adds a new subscription.
    private func saveSubscription() {
        if let id = editingSubscriptionId {
            updateSubscription(id: id)
        } else {
            addSubscription()
        }
    }

    private func editSubscription(_ sub: Subscription) {
        subURL = sub.url
        subStatusText = nil
        editingSubscriptionId = sub.id
        addPage = .subscription
        showingAdd = true
    }

    private func updateSubscription(id: UUID) {
        let url = subURL.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !url.isEmpty else { return }
        subAdding = true
        subStatusText = nil
        subscriptions.updateSubscriptionUrl(id: id, url: url) { status in
            subAdding = false
            switch status {
            case .updated(let count, let skipped):
                if skipped > 0 {
                    subStatusText = String(format: loc.tr("subscription.status_updated_skipped"),
                                           locale: Locale(identifier: loc.effectiveCode),
                                           count, skipped)
                } else {
                    subStatusText = loc.tr("subscription.status_updated", count)
                }
                subURL = ""
                editingSubscriptionId = nil
            case .error(let kind, let detail):
                subStatusText = subscriptionErrorText(kind: kind, detail: detail)
            case .updating, .neverUpdated:
                subStatusText = nil
            }
        }
    }

    private func addSubscription() {
        let url = subURL.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !url.isEmpty else { return }
        subAdding = true
        subStatusText = nil
        subscriptions.addOrUpdateSubscription(url: url) { status in
            subAdding = false
            switch status {
            case .updated(let count, let skipped):
                if skipped > 0 {
                    subStatusText = String(format: loc.tr("subscription.status_updated_skipped"),
                                           locale: Locale(identifier: loc.effectiveCode),
                                           count, skipped)
                } else {
                    subStatusText = loc.tr("subscription.status_updated", count)
                }
                subURL = ""
            case .error(let kind, let detail):
                subStatusText = subscriptionErrorText(kind: kind, detail: detail)
            case .updating, .neverUpdated:
                subStatusText = nil
            }
        }
    }

    // MARK: - Actions

    private func test(_ server: Server) {
        testingId = server.id
        // VPNManager saves the result on the server (latency + probe,
        // or the failure shown as Unreachable).
        vpn.testServer(server) { _, _, _ in
            testingId = nil
        }
    }

    private func autoSelect() {
        autoSelecting = true
        autoSelectMessage = nil
        vpn.autoSelectFastest { winner in
            autoSelecting = false
            if let winner = winner {
                autoSelectMessage = loc.tr("servers.auto_select_done", winner.name)
            } else {
                autoSelectMessage = loc.tr("servers.auto_select_none")
            }
        }
    }

    private func refreshSubscription(_ sub: Subscription) {
        subscriptions.refreshSubscription(id: sub.id) { _ in }
    }
}

// MARK: - Export sheet (QR + copyable link)

/// (1.0.5-beta53 iOS, Android beta51/52) For a server that came from a
/// subscription the sheet has two modes, picked with two chips in the
/// app's chip style: Config (the server's own unbar:// link) or
/// Subscription link (the subscription URL), so another phone can add
/// the whole subscription by scanning instead of typing the link. The
/// QR, the text, the note and Copy all follow the chosen mode.
private struct ExportView: View {
    var server: Server
    @EnvironmentObject private var settings: AppSettings
    @EnvironmentObject private var loc: LocalizationManager
    @Environment(\.presentationMode) private var presentation
    @State private var copied = false
    @State private var showSubscription = false

    private var subscriptionURL: String? {
        guard let id = server.subscriptionId,
              let url = SubscriptionStore.shared.subscription(id: id)?.url,
              !url.isEmpty else { return nil }
        return url
    }

    private var shownText: String? {
        if showSubscription, let url = subscriptionURL { return url }
        return ConfigCodec.exportLink(for: server, settings: settings)
    }

    var body: some View {
        NavigationView {
            VStack(spacing: 16) {
                if subscriptionURL != nil {
                    HStack(spacing: 8) {
                        modeChip(loc.tr("servers.qr_mode_config"), selected: !showSubscription) {
                            showSubscription = false
                            copied = false
                        }
                        modeChip(loc.tr("subscription.url_label"), selected: showSubscription) {
                            showSubscription = true
                            copied = false
                        }
                    }
                }
                if let link = shownText {
                    // (Android QrCodeDialog) White 210pt box, inner
                    // radius, the QR centred in it.
                    QRCodeView(text: link, size: 190, padding: 10,
                               cornerRadius: UnbarRadius.inner)
                        .accessibility(label: Text(loc.tr(showSubscription
                            ? "servers.subscription_qr_a11y" : "servers.config_qr_a11y")))
                    Text(link)
                        .font(.system(.caption, design: .monospaced))
                        .foregroundColor(.secondary)
                        .multilineTextAlignment(.center)
                        .lineLimit(3)
                        .padding(.horizontal)
                    // Android: "Local SOCKS credentials are never
                    // included..." under a config; the subscription
                    // note under a subscription link.
                    NoteText(loc.tr(showSubscription ? "servers.subscription_qr_note"
                                                     : "servers.export_security_note"))
                        .multilineTextAlignment(.center)
                        .padding(.horizontal)
                    HStack(spacing: 12) {
                        Button(action: { presentation.wrappedValue.dismiss() }) {
                            Text(loc.tr("common.close"))
                                .foregroundColor(Color("BrandBlue"))
                                .padding(.horizontal, 16)
                                .frame(height: 44)
                        }
                        .buttonStyle(ScaleOnPressStyle())
                        Button(action: {
                            UIPasteboard.general.string = link
                            copied = true
                        }) {
                            Text(copied ? "✓ " + loc.tr("common.copy") : loc.tr("common.copy"))
                                .foregroundColor(.white)
                                .padding(.horizontal, 24)
                                .frame(height: 44)
                                .background(Capsule().fill(Color("BrandBlue")))
                        }
                        .buttonStyle(ScaleOnPressStyle())
                    }
                } else {
                    Text(loc.tr("common.error"))
                }
                Spacer()
            }
            .padding(.top, 24)
            .navigationBarTitle(loc.tr("servers.export_config_title", server.name), displayMode: .inline)
        }
    }

    /// The app's option chip (same style as the Settings MTU chips).
    private func modeChip(_ title: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 15, weight: selected ? .semibold : .regular))
                .lineLimit(1)
                .padding(.horizontal, 16)
                .frame(height: 34, alignment: .center)
                .background(selected ? Color("BrandBlue") : Color("SurfaceVariant"))
                .foregroundColor(selected ? .white : Color("BrandBlue"))
                .clipShape(Capsule())
                .overlay(Capsule().stroke(Color("BrandBlue"), lineWidth: selected ? 0 : 1))
        }
        .buttonStyle(ScaleOnPressStyle())
    }
}

/// Small UIKit activity indicator for inline use. An explicit
/// color tints the spinner (e.g. orange for the scan stepper);
/// without one it keeps the default system colour.
public struct ActivityIndicator: UIViewRepresentable {
    private let color: UIColor?

    public init(color: UIColor? = nil) {
        self.color = color
    }

    public func makeUIView(context: Context) -> UIActivityIndicatorView {
        let view = UIActivityIndicatorView(style: .medium)
        if let color {
            view.color = color
        }
        view.startAnimating()
        return view
    }

    public func updateUIView(_ uiView: UIActivityIndicatorView, context: Context) {}
}

// MARK: - Tutorial accordion (1.0.30)
//
// Two-level accordion shared by the Servers and Settings
// tutorials: only the "Tutorial" header shows first; tapping it
// reveals the topic rows; tapping a topic shows its paragraph.
// Collapsed by default. All text comes from Localizable.strings
// via loc.tr — no hardcoded user-visible strings.

/// One tutorial topic: title + body string keys.
public struct TutorialTopic {
    public let titleKey: String
    public let bodyKey: String
    public init(titleKey: String, bodyKey: String) {
        self.titleKey = titleKey
        self.bodyKey = bodyKey
    }
}

/// A group of tutorial topics, optionally under a group heading
/// (the Settings tutorial groups its topics; Servers has one
/// ungrouped section).
public struct TutorialSection {
    public let groupTitleKey: String?
    public let topics: [TutorialTopic]
    public init(groupTitleKey: String? = nil, topics: [TutorialTopic]) {
        self.groupTitleKey = groupTitleKey
        self.topics = topics
    }
}

public struct TutorialAccordion: View {
    @EnvironmentObject private var loc: LocalizationManager
    public let sections: [TutorialSection]
    public let titleKey: String
    @State private var expanded = false
    @State private var openTopics: Set<String> = []

    /// (1.0.2): on Home and Servers the accordion stands on the page
    /// background, so it is drawn as a top-level card (24pt radius,
    /// 16pt padding, like Android's tutorial card). In Settings it
    /// sits inside a Form row and stays bare.
    public let asCard: Bool

    // The header title is a parameter: Home passes "guide.title";
    // Servers/Settings use the default "tutorial.title".
    public init(titleKey: String = "tutorial.title", sections: [TutorialSection], asCard: Bool = false) {
        self.titleKey = titleKey
        self.sections = sections
        self.asCard = asCard
    }

    public var body: some View {
        if asCard {
            content
                .padding(.horizontal, UnbarRadius.cardPadding)
                .padding(.vertical, 10)
                .background(Color("Surface"))
                .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
        } else {
            content
        }
    }

    private var content: some View {
        VStack(alignment: .leading, spacing: 0) {
            Button(action: { expanded.toggle() }) {
                HStack(alignment: .center) {
                    Image(systemName: "book")
                        .foregroundColor(Color("BrandOrange"))
                    Text(loc.tr(titleKey))
                        .font(.headline)
                        .foregroundColor(Color("BrandOrange"))
                    Spacer()
                    Image(systemName: "chevron.down")
                        .foregroundColor(Color("BrandOrange"))
                        .rotationEffect(.degrees(expanded ? 180 : 0))
                }
                .padding(.vertical, 6)
            }
            .buttonStyle(ScaleOnPressStyle())
            if expanded {
                ForEach(sections.indices, id: \.self) { index in
                    let section = sections[index]
                    if let groupKey = section.groupTitleKey {
                        Text(loc.tr(groupKey))
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(Color("BrandOrange"))
                            .padding(.top, 10)
                    }
                    ForEach(section.topics, id: \.titleKey) { topic in
                        topicRow(topic)
                    }
                }
            }
        }
    }

    private func topicRow(_ topic: TutorialTopic) -> some View {
        let isOpen = openTopics.contains(topic.titleKey)
        return VStack(alignment: .leading, spacing: 0) {
            Button(action: {
                if isOpen {
                    openTopics.remove(topic.titleKey)
                } else {
                    openTopics.insert(topic.titleKey)
                }
            }) {
                HStack(alignment: .center) {
                    Text(loc.tr(topic.titleKey))
                        .font(.subheadline)
                        .foregroundColor(.primary)
                    Spacer()
                    Image(systemName: "chevron.down")
                        .font(.caption)
                        .foregroundColor(.secondary)
                        .rotationEffect(.degrees(isOpen ? 180 : 0))
                }
                .padding(.vertical, 8)
            }
            .buttonStyle(ScaleOnPressStyle())
            if isOpen {
                Text(loc.tr(topic.bodyKey))
                    .font(.subheadline)
                    .foregroundColor(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.bottom, 8)
            }
            Divider()
        }
    }
}
