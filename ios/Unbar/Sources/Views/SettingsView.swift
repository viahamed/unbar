//
// SettingsView.swift — connection, resolver, proxy, bandwidth, routing and system settings.
//
// Connection settings apply when the tunnel is next started; the on-demand toggle is written to the saved VPN configuration right away. Per-app routing and a kill switch are Android-only and are deliberately NOT here: iOS per-app VPN is enterprise/MDM-only, and iOS has no true kill switch — on-demand VPN is the iOS equivalent.
//
// Resolvers (1.0.16 redesign): Built-in uses the bundled 2,307 Iranian resolvers; Custom uses only the resolvers typed in the field; (1.0.2) Import uses only the list imported from a .txt file (its own stored list; Custom's is never touched). Every setting auto-saves — there is no Save button on any settings section. The custom field saves on a 3s debounce (typing resets the clock) and is never rewritten while typing.

import SwiftUI
import Network

public struct SettingsView: View {
    @EnvironmentObject private var settings: AppSettings
    @EnvironmentObject private var vpn: VPNManager
    @EnvironmentObject private var loc: LocalizationManager
    @EnvironmentObject private var theme: ThemeManager

@State private var socksPortText: String = "1080"
@State private var socksPassword: String = ""
// (1.0.5-beta53 iOS) The SOCKS "Username & password" switch.
@State private var socksAuthOn = false
@State private var showingLogs = false

// Check for update: whether a check is running, the release an
// available update offers (shown in the dialog), and the notice
// (up-to-date confirmation or failure) shown in an alert. iOS
// cannot install from inside the app, so the dialog opens the
// release page in Safari instead of downloading a file.
@State private var updateChecking = false
@State private var updateRelease: ReleaseInfo?
@State private var showUpdateAlert = false
@State private var updateNoticeTitle = ""
@State private var updateNoticeMessage = ""
// (Android) the Custom bypass list, one entry per line, and the two
// bandwidth fields, saved as they change.
@State private var bypassText = ""
@State private var bandwidthUpText = "0"
@State private var bandwidthDownText = "0"
// (Android mtu_live) the MTU Auto picked for the running session.
@State private var autoMtuInUse = 0
// The MTU Auto measured for the next connection.
@State private var measuredAutoMtu = 0

// Custom-resolver editing: the field holds its own text and only
// writes back to settings on a 3s debounce, so the field is never
// rewritten while the user is typing.
@State private var customText: String = ""
@State private var customSaveWorkItem: DispatchWorkItem?

// "Test resolvers" feedback: local state gives the spinner and
// the B1 stepper immediately; completion comes from the scan itself
// (VPNManager polls the core, 120s cap, works disconnected). The
// stepper shows the 3 real stages — DNS + RTT screening (live
// tested/total + responding), Soar handshake vetting (verified),
// ranking + saving (remembered count) — with an orange checkmark
// per completed stage. Blue + orange only, never green.
@State private var isTestingResolvers = false
@State private var scanFinished = false

// Remembered healthy resolvers (1.0.53, item 40: the single
// Soar-verified pool, ~600 entries), refreshed whenever the
// view appears or a scan finishes.
@State private var remembered: [RememberedResolver] = []
// (1.0.3): the core's pre-scan check of the Custom / Import list
// (CoreCheckResolverList), refreshed off the main thread.
@State private var listCheck: ResolverListCheck?

public init() {}

public var body: some View {
    NavigationView {
        Form {
            // (1.0.5-beta53 iOS) Android SettingsScreen order: Tutorial,
            // Connection, Protection, Resolvers, Proxy, Share,
            // Bandwidth, Routing, Appearance & language, System &
            // diagnostics.
            tutorialSection
            connectionSection
            protectionSection
            resolverSection
            proxySection
            // (1.0.5-beta53 iOS, Android 1.0.5) Share over hotspot / Wi-Fi.
            ShareSection()
            bandwidthSection
            routingSection
            appearanceSection
            supportSection
            Section(footer: Color.clear.frame(height: 56)) {
                EmptyView()
            }
        }
        .navigationBarTitle(loc.tr("settings.title"), displayMode: .large)
        .onAppear {
            socksPortText = "\(settings.socksPort)"
            socksPassword = KeychainHelper.shared.socksPassword()
            socksAuthOn = !settings.socksUsername.isEmpty || !socksPassword.isEmpty
            customText = settings.customResolvers
            bypassText = Self.bypassLines(settings.bypassDomains)
            bandwidthUpText = "\(settings.bandwidthUpKBps)"
            bandwidthDownText = "\(settings.bandwidthDownKBps)"
            refreshAutoMtu()
            refreshRemembered()
        }
        .onDisappear {
            save()
        }
        // Measured Auto MTU refreshes on foreground return and on
        // connect/reconnect/disconnect. Event-driven only: no
        // polling, no background wakeups.
        .onReceive(NotificationCenter.default.publisher(
            for: UIApplication.willEnterForegroundNotification)) { _ in
            refreshAutoMtu()
        }
        .onReceive(vpn.$state) { _ in
            refreshAutoMtu()
        }
        // One alert at a time (iOS 14 keeps only the last .alert on a
        // view): the update dialog or the update notice.
        .alert(isPresented: $showUpdateAlert) {
            if let release = updateRelease {
                return Alert(title: Text(loc.tr("update.available_title")),
                             message: Text(updateDialogMessage),
                             primaryButton: .default(Text(loc.tr("update.open_release"))) {
                                 if let url = URL(string: release.pageURL) {
                                     UIApplication.shared.open(url, options: [:], completionHandler: nil)
                                 }
                                 updateRelease = nil
                             },
                             secondaryButton: .cancel(Text(loc.tr("update.later"))) {
                                 updateRelease = nil
                             })
            }
            return Alert(title: Text(updateNoticeTitle),
                         message: Text(updateNoticeMessage),
                         dismissButton: .default(Text(loc.tr("common.ok"))))
        }
    }
}

// MARK: - Sections

// Settings Tutorial (1.0.30, top of the Settings screen): the 15
// settings topics, grouped under 6 group headings. Text via loc.tr.
private var tutorialSection: some View {
    Section {
        TutorialAccordion(sections: settingsTutorialSections)
    }
}

private var settingsTutorialSections: [TutorialSection] {
    [
        TutorialSection(groupTitleKey: "tutorial.settings.group_connection", topics: [
            TutorialTopic(titleKey: "tutorial.settings.vpn.title",
                          bodyKey: "tutorial.settings.vpn.body"),
            TutorialTopic(titleKey: "tutorial.settings.tcp.title",
                          bodyKey: "tutorial.settings.tcp.body"),
            TutorialTopic(titleKey: "tutorial.settings.mtu.title",
                          bodyKey: "tutorial.settings.mtu.body"),
            TutorialTopic(titleKey: "tutorial.settings.answer_size.title",
                          bodyKey: "tutorial.settings.answer_size.body"),
            TutorialTopic(titleKey: "tutorial.settings.nettest.title",
                          bodyKey: "tutorial.settings.nettest.body"),
        ]),
        // (1.0.5, H5) Always-on + Kill switch, as two topics, second
        // group like Android's tutorial (same topic order on both).
        TutorialSection(groupTitleKey: "tutorial.settings.group_protection", topics: [
            TutorialTopic(titleKey: "tutorial.settings.always_on.title",
                          bodyKey: "tutorial.settings.always_on.body"),
            TutorialTopic(titleKey: "tutorial.settings.kill_switch.title",
                          bodyKey: "tutorial.settings.kill_switch.body"),
        ]),
        TutorialSection(groupTitleKey: "tutorial.settings.group_resolvers", topics: [
            TutorialTopic(titleKey: "tutorial.settings.resolvers.title",
                          bodyKey: "tutorial.settings.resolvers.body"),
            TutorialTopic(titleKey: "tutorial.settings.test_resolvers.title",
                          bodyKey: "tutorial.settings.test_resolvers.body"),
        ]),
        TutorialSection(groupTitleKey: "tutorial.settings.group_proxy_bandwidth", topics: [
            TutorialTopic(titleKey: "tutorial.settings.proxy.title",
                          bodyKey: "tutorial.settings.proxy.body"),
            // (1.0.5-beta53 iOS, Android 1.0.5) Share connection.
            TutorialTopic(titleKey: "tutorial.settings.share.title",
                          bodyKey: "tutorial.settings.share.body"),
            TutorialTopic(titleKey: "tutorial.settings.bandwidth.title",
                          bodyKey: "tutorial.settings.bandwidth.body"),
        ]),
        TutorialSection(groupTitleKey: "tutorial.settings.group_routing", topics: [
            TutorialTopic(titleKey: "tutorial.settings.geo_bypass.title",
                          bodyKey: "tutorial.settings.geo_bypass.body"),
            TutorialTopic(titleKey: "tutorial.settings.bypass_list.title",
                          bodyKey: "tutorial.settings.bypass_list.body"),
        ]),
        // (1.0.5-beta53 iOS, Android beta46/48) Android's order. Its
        // notification topic is the Live Activity here; its battery
        // topic has no iOS counterpart (iOS has no battery-optimization
        // setting for apps), and per-app routing (Routing group) needs
        // MDM on iOS, so both stay out.
        TutorialSection(groupTitleKey: "tutorial.settings.group_system", topics: [
            TutorialTopic(titleKey: "tutorial.settings.notification.title",
                          bodyKey: "tutorial.settings.notification.body"),
            TutorialTopic(titleKey: "tutorial.settings.history.title",
                          bodyKey: "tutorial.settings.history.body"),
            TutorialTopic(titleKey: "tutorial.settings.appearance.title",
                          bodyKey: "tutorial.settings.appearance.body"),
            TutorialTopic(titleKey: "tutorial.settings.update.title",
                          bodyKey: "tutorial.settings.update.body"),
            TutorialTopic(titleKey: "tutorial.settings.logs.title",
                          bodyKey: "tutorial.settings.logs.body"),
            TutorialTopic(titleKey: "tutorial.settings.paths.title",
                          bodyKey: "tutorial.settings.paths.body"),
            TutorialTopic(titleKey: "tutorial.settings.privacy.title",
                          bodyKey: "tutorial.settings.privacy.body"),
        ]),
    ]
}

private var connectionSection: some View {
    Section(header: Text(loc.tr("settings.connection"))) {
        Picker(loc.tr("settings.mode"), selection: $settings.connectionMode) {
            Text(loc.tr("settings.mode_vpn")).tag(ConnectionMode.vpn)
            Text(loc.tr("settings.mode_socks")).tag(ConnectionMode.socks)
        }
        .pickerStyle(SegmentedPickerStyle())
        if settings.connectionMode == .socks {
            NoteText(loc.tr("settings.socks_note"))
        }
        TCPModeSwitchRow(label: loc.tr("settings.tcp_mode"),
                         isOn: $settings.tcpModeEnabled)
        NoteText(loc.tr("settings.tcp_mode_explanation"))
        VStack(alignment: .leading, spacing: 8) {
            Text(loc.tr("settings.mtu_label"))
            HStack(spacing: 10) {
                mtuChip(0)
                ForEach([1280, 1400, 1500], id: \.self) { value in
                    mtuChip(value)
                }
            }
            // (Android mtu_live) What Auto uses in this session,
            // and the measured next-connection value when it
            // differs or nothing is applied (disconnected/Proxy).
            if settings.mtu == 0 {
                if vpn.isConnected && autoMtuInUse > 0 {
                    Text(loc.tr("settings.mtu_live", autoMtuInUse))
                        .font(.footnote)
                        .foregroundColor(Color("BrandBlue"))
                }
                if measuredAutoMtu > 0 &&
                    !(vpn.isConnected && measuredAutoMtu == autoMtuInUse) {
                    Text(loc.tr("settings.mtu_next", measuredAutoMtu))
                        .font(.footnote)
                        .foregroundColor(Color("BrandBlue"))
                }
            }
            NoteText(loc.tr("settings.mtu_explanation"))
        }
        VStack(alignment: .leading, spacing: 8) {
            Text(loc.tr("settings.dns_answer_size_label"))
            ScrollView(.horizontal, showsIndicators: false) {
              HStack(spacing: 8) {
                answerSizeChip(0)
                // Selectable chips: Auto / 512 / 1232. A stored size
                // that is not one of them (legacy 752/992, or a
                // network-test exact class size such as 1136) gets
                // its own selected chip, so the existing choice stays
                // visible; tapping another chip removes it.
                ForEach(answerSizeOptions, id: \.self) { value in
                    answerSizeChip(value)
                }
              }
            }
            // (1.0.5) Live size under Auto: what Soar has proven so far.
            if settings.maxAnswer == 0 {
                LiveAnswerSizeNote().environmentObject(loc)
            }
            NoteText(loc.tr("settings.dns_answer_size_explanation"))
            NoteText(loc.tr("settings.connection_footer"))
        }
        // (1.0.5) What gets through on this network (read-only test).
        NavigationLink(destination: NetworkTestView()
                        .environmentObject(loc)
                        .environmentObject(vpn)) {
            VStack(alignment: .leading, spacing: 4) {
                Text(loc.tr("nettest.title"))
                NoteText(loc.tr("nettest.explanation"))
            }
        }
    }
}

/// Re-read the applied Auto MTU and refresh the measured
/// next-connection value. While connected the extension owns the
/// measurement (it publishes on start and every path change), so
/// the shared value is read; while disconnected the app measures
/// the active physical interface itself with a one-shot path
/// monitor. Called on Settings appear, foreground return and VPN
/// state change only.
private func refreshAutoMtu() {
    autoMtuInUse = AppGroup.defaults?.integer(forKey: SharedFlags.autoMtuInUse) ?? 0
    if vpn.isConnected {
        measuredAutoMtu = AppGroup.defaults?.integer(forKey: SharedFlags.measuredAutoMtu) ?? 0
        return
    }
    let monitor = NWPathMonitor()
    let queue = DispatchQueue(label: "org.breakthebarriers.unbar.mtu-probe")
    monitor.pathUpdateHandler = { path in
        monitor.cancel()
        let name = path.availableInterfaces.first {
            $0.type == .wifi || $0.type == .cellular || $0.type == .wiredEthernet
        }?.name
        let value = path.status == .satisfied
            ? AutoMtu.measured(interfaceName: name) : 0
        DispatchQueue.main.async {
            measuredAutoMtu = value
            AppGroup.defaults?.set(value, forKey: SharedFlags.measuredAutoMtu)
        }
    }
    monitor.start(queue: queue)
}

private var answerSizeOptions: [Int] {
    let base = AppSettings.manualMaxAnswerOptions
    let v = settings.maxAnswer
    return (v != 0 && !base.contains(v)) ? (base + [v]).sorted() : base
}

// (1.0.5) A number in the app language's digits (Persian digits in fa).
private func localizedNumber(_ value: Int) -> String {
    String(format: "%d", locale: Locale(identifier: loc.effectiveCode), value)
}

private func mtuChip(_ value: Int) -> some View {
    let selected = settings.mtu == value
    return Button(action: { settings.mtu = value }) {
        Text(value == 0 ? loc.tr("settings.mtu_auto") : localizedNumber(value))
            .font(.system(size: 15, weight: selected ? .semibold : .regular))
            .lineLimit(1)
            .padding(.horizontal, 16)
            // (1.0.2): fixed 34pt box, text centred vertically.
            .frame(height: 34, alignment: .center)
            .background(selected ? Color("BrandBlue") : Color("SurfaceVariant"))
            .foregroundColor(selected ? .white : Color("BrandBlue"))
            // Free-standing chip: fully round, keeps its shape.
            .clipShape(Capsule())
            .overlay(
                Capsule()
                    .stroke(Color("BrandBlue"), lineWidth: selected ? 0 : 1)
            )
    }
    .buttonStyle(ScaleOnPressStyle())
}

// DNS answer-size cap (1.0.28; class boundaries): 0 = Auto,
// 1232 = manual top size, otherwise a stored exact size. Same chip style as MTU, with tighter
// spacing/padding so all options fit one row. Auto-saves on tap (no
// Save button), applies on next connect (logged as such).
private func answerSizeChip(_ value: Int) -> some View {
    let selected = settings.maxAnswer == value
    let label = value == 0 ? loc.tr("settings.dns_answer_size_auto") : localizedNumber(value)
    return Button(action: {
        settings.maxAnswer = value
        SharedLog.append("DNS answer size set to \(value == 0 ? "Auto" : "\(value)"); applies on next connect", level: .info, tag: "Settings")
    }) {
        Text(label)
            .font(.system(size: 15, weight: selected ? .semibold : .regular))
            .lineLimit(1)
            .padding(.horizontal, 12)
            // (1.0.2): fixed 34pt box, text centred vertically.
            .frame(height: 34, alignment: .center)
            .background(selected ? Color("BrandBlue") : Color("SurfaceVariant"))
            .foregroundColor(selected ? .white : Color("BrandBlue"))
            // Free-standing chip: fully round, keeps its shape.
            .clipShape(Capsule())
            .overlay(
                Capsule()
                    .stroke(Color("BrandBlue"), lineWidth: selected ? 0 : 1)
            )
    }
    .buttonStyle(ScaleOnPressStyle())
}

private var resolverSection: some View {
    Section(header: Text(loc.tr("settings.resolvers"))) {
        Picker(loc.tr("settings.resolver_mode"), selection: $settings.resolverMode) {
            Text(loc.tr("settings.resolver_builtin")).tag(ResolverMode.builtIn)
            Text(loc.tr("settings.resolver_custom")).tag(ResolverMode.custom)
            // (1.0.2): Import, right after Custom.
            Text(loc.tr("settings.resolver_import")).tag(ResolverMode.imported)
        }
        .pickerStyle(SegmentedPickerStyle())
        // (1.0.33, fix 3): a mode switch clears the displayed
        // scan results — they belong to the other mode.
        .onChange(of: settings.resolverMode) { _ in
            vpn.clearScanResults()
            // (1.0.5-beta53 iOS) each mode shows its own saved pool.
            refreshRemembered()
        }
        // (1.0.5-beta53 iOS, Android beta51) A new Custom list or a new
        // import is a new (empty) pool.
        .onReceive(settings.$customResolvers) { _ in
            DispatchQueue.main.async { refreshRemembered() }
        }
        .onReceive(settings.$importedResolvers) { _ in
            DispatchQueue.main.async { refreshRemembered() }
        }
        if settings.resolverMode == .builtIn {
            NoteText(loc.tr("settings.resolver_builtin_note"))
        } else if settings.resolverMode == .imported {
            // (1.0.2): file card / Replace / View list / Clear and
            // the fix report. The scan row below is shared and
            // unchanged (same 3-stage stepper as Custom).
            ResolverImportView()
        } else {
            TextField(loc.tr("settings.custom_resolvers_label"),
                      text: customBinding)
                .autocapitalization(.none)
                .disableAutocorrection(true)
                .keyboardType(.URL)
            // (1.0.33): the count is the EXPANDED number of
            // addresses the scan will probe — a /24 shows 256,
            // not 1 — so a range never reads as a single IP.
            Text(loc.tr("settings.custom_resolvers_count", ResolverNormalization.expandedResolverCount(customText)))
                .font(.footnote)
                .foregroundColor(.secondary)
            if !droppedCustom.isEmpty {
                Text(loc.tr("settings.custom_resolvers_ignored",
                            droppedCustom.joined(separator: ", ")))
                    .font(.footnote)
                    .foregroundColor(Color("BrandOrange"))
                    .fixedSize(horizontal: false, vertical: true)
            }
            // (1.0.33): warn about ranges too large to scan
            // (>4096 addresses, prefix < /20) — the core skips
            // them, so say so instead of letting the scan run
            // on nothing.
            if !oversizeCustom.isEmpty {
                Text(loc.tr("settings.custom_resolvers_range_too_large",
                            oversizeCustom.joined(separator: ", ")))
                    .font(.footnote)
                    .foregroundColor(Color("BrandOrange"))
                    .fixedSize(horizontal: false, vertical: true)
            }
            // Android: the format note, then the CIDR note.
            NoteText(loc.tr("settings.custom_resolvers_format_note"))
            NoteText(loc.tr("settings.custom_resolvers_cidr_note"))
        }
        testResolversRow
        rememberedSection
        NoteText(loc.tr("settings.connection_footer"))
    }
}

/// The custom field's binding: every keystroke updates the local
/// text and (re)starts the 3s save debounce; the field itself is
/// never written back to.
private var customBinding: Binding<String> {
    Binding(get: { customText }, set: { newValue in
        customText = newValue
        scheduleCustomSave()
    })
}

/// The field's resolvers, normalized for display (dot-as-separator
/// and :53 already handled by ResolverNormalization).
private var normalizedCustom: [String] {
    return ResolverNormalization.normalizeResolvers(customText)
}

/// The field's entries normalization drops, shown as a warning
/// instead of being dropped silently.
private var droppedCustom: [String] {
    return ResolverNormalization.droppedResolverTokens(customText)
}

/// The field's ranges too large to scan (>4096 addresses),
/// shown as a warning instead of being skipped silently.
private var oversizeCustom: [String] {
    return ResolverNormalization.oversizeResolverRanges(customText)
}

/// (1.0.3): one "Scan over" chip — same look as the MTU chips
/// (34pt capsule, text centred, blue only). Locked while a scan
/// runs (the running scan keeps the mode it started with).
private func scanOverChip(udpTcp: Bool) -> some View {
    let selected = settings.scanUdpTcp == udpTcp
    return Button(action: { if !scanInProgress { settings.scanUdpTcp = udpTcp } }) {
        Text(udpTcp ? "UDP + TCP" : "UDP")
            .font(.system(size: 15, weight: selected ? .semibold : .regular))
            .lineLimit(1)
            .padding(.horizontal, 16)
            .frame(height: 34, alignment: .center)
            .background(selected ? Color("BrandBlue") : Color("SurfaceVariant"))
            .foregroundColor(selected ? .white : Color("BrandBlue"))
            .clipShape(Capsule())
            .overlay(
                Capsule()
                    .stroke(Color("BrandBlue"), lineWidth: selected ? 0 : 1)
            )
    }
    .buttonStyle(ScaleOnPressStyle())
}

/// (1.0.3): the list the core will expand — Custom / Import only.
private var checkListCsv: String {
    return settings.resolverMode == .builtIn ? "" : settings.effectiveResolvers
}

/// (1.0.3): recompute the core's list check off the main thread.
private func refreshListCheck() {
    let csv = checkListCsv
    guard !csv.isEmpty else {
        listCheck = nil
        return
    }
    DispatchQueue.global(qos: .userInitiated).async {
        let result = VPNManager.checkResolverList(csv)
        DispatchQueue.main.async {
            // Drop a stale answer if the list changed meanwhile.
            if csv == checkListCsv { listCheck = result }
        }
    }
}

private var testResolversRow: some View {
    VStack(alignment: .leading, spacing: 8) {
        // (1.0.3): scan transport, above the Scan button. UDP is the
        // classic scan; UDP + TCP also keeps resolvers that answer
        // only over TCP/53 (the scan takes longer). Auto-saves.
        Text(loc.tr("settings.scan_over"))
        HStack(spacing: 10) {
            scanOverChip(udpTcp: false)
            scanOverChip(udpTcp: true)
        }
        NoteText(loc.tr("settings.scan_over_note"))
        // (1.0.32): Stop / Pause / Resume sit next to Test while a
        // scan runs. Test is disabled while testing; Stop cancels
        // the scan (partial results kept); Pause holds it and
        // Resume continues it — the button flips between Pause and
        // Resume from vpn.scanPaused, so only one is ever shown.
        HStack(spacing: 8) {
            Button(action: testResolvers) {
                Text(loc.tr("settings.test_resolvers"))
                    .font(.system(size: 13, weight: .semibold))
                    .lineLimit(1)
                    .padding(.horizontal, 10)
                    .frame(height: 32)
            }
            .buttonStyle(ScaleOnPressStyle(tinted: true))
            .disabled(isTestingResolvers || vpn.testScanRunning)
            if scanInProgress {
                Button(action: { vpn.stopScan() }) {
                    Text(loc.tr("settings.stop_scan"))
                }
                .buttonStyle(ScaleOnPressStyle(tinted: true))
                if vpn.scanPaused {
                    Button(action: { vpn.resumeScan() }) {
                        Text(loc.tr("settings.resume_scan"))
                    }
                    .buttonStyle(ScaleOnPressStyle(tinted: true))
                } else {
                    Button(action: { vpn.pauseScan() }) {
                        Text(loc.tr("settings.pause_scan"))
                    }
                    .buttonStyle(ScaleOnPressStyle(tinted: true))
                }
            }
        }
        // B1 stepper: appears when a scan starts, stays visible
        // during the scan, and shows all 3 stages done after it
        // completes. The old spinner + "Testing…" next to the
        // button and the verified/responding lines are replaced by
        // the stepper's live stage stats.
        if scanInProgress || scanFinished {
            scanStepper
        }
        // (1.0.3): pre-scan check with the core's own expansion
        // (CoreCheckResolverList, no tunnel): how many resolvers the
        // Custom / Import list gives and what is left out (ranges
        // wider than /20, 5000 cap). The core's warning lines are
        // English and name the exact ranges: shown LTR as details.
        if settings.resolverMode != .builtIn, let check = listCheck {
            NoteText(loc.tr("settings.resolver_list_check_count", check.count))
            if check.dropped > 0 {
                Text(loc.tr("settings.resolver_list_check_dropped", check.dropped))
                    .font(.footnote)
                    .foregroundColor(Color("BrandOrange"))
                    .fixedSize(horizontal: false, vertical: true)
                VStack(alignment: .leading, spacing: 2) {
                    ForEach(Array(check.warnings.prefix(5).enumerated()), id: \.offset) { _, w in
                        Text(w)
                            .font(.caption)
                            .foregroundColor(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                }
                .environment(\.layoutDirection, .leftToRight)
            }
        }
        // (1.0.3): the core reports resolver-list entries it could
        // not use — CIDR ranges larger than /20 are skipped and the
        // expanded list is capped at 5000 (Stats()
        // "resolverListDropped"). Custom / Import only, and only when
        // the pre-scan check above is unavailable (it says the same).
        if settings.resolverMode != .builtIn && vpn.scanListDropped > 0 && listCheck == nil {
            Text(loc.tr("settings.resolver_list_trimmed_warning", vpn.scanListDropped))
                .font(.footnote)
                .foregroundColor(Color("BrandOrange"))
        }
    }
    .onAppear(perform: refreshListCheck)
    .onChange(of: checkListCsv) { _ in refreshListCheck() }
}

// MARK: - B1 scan stepper

/// Scan-stage state, derived from the observed scan state only:
///
/// - stage 1 is ACTIVE while a scan runs, DONE after it completes;
/// - stage 2 is DONE once the verified count is known after the scan;
/// - stage 3 is DONE once the remembered list is updated after the scan;
/// - all PENDING before any scan.
///
/// Stages 2 and 3 complete quickly after stage 1 — that is the real
/// behavior; stage 1 is the long live part.
private enum ScanStageStatus {
    case pending, active, done
}

private var scanInProgress: Bool {
    isTestingResolvers || vpn.testScanRunning
}

/// (1.0.36): per-stage states follow REAL progress, not just
/// "scan running / scan done" — the 1.0.35 field report was that
/// the scan looked stuck on stage 1 (spinner) and then suddenly
/// jumped to all-done with the verified count. Stage 1 is DONE
/// as soon as tested reaches total (stage 1 finished), even
/// while the scan still runs (stage 2 vetting). Stage 2 is
/// ACTIVE while stage 1 is done and the scan still runs — its
/// count is live now (the Go core publishes scanVerified on
/// every vet poll).
private var stage1Done: Bool {
    scanFinished || (vpn.scanTotalCount > 0 && vpn.scanTestedCount >= vpn.scanTotalCount)
}

private var stage1Status: ScanStageStatus {
    if stage1Done { return .done }
    if scanInProgress { return .active }
    return .pending
}

private var stage2Status: ScanStageStatus {
    if scanFinished { return .done }
    if stage1Done && scanInProgress { return .active }
    return .pending
}

private var stage3Status: ScanStageStatus {
    scanFinished ? .done : .pending
}

/// Stage 1 live stats: probes completed / total, plus how many
/// answered so far (shown once any have responded).
private var stage1Details: [String] {
    var details = [loc.tr("settings.scan_tested", vpn.scanTestedCount, vpn.scanTotalCount)]
    if vpn.scanRespondingCount > 0 {
        details.append(loc.tr("settings.resolvers_responding", vpn.scanRespondingCount))
    }
    return details
}

/// Stage 2 live stats: the Soar-verified count. (1.0.36): shown
/// live while vetting runs (the Go core publishes the verified
/// list on every vet poll), not only once the scan has finished.
private var stage2Details: [String] {
    guard stage2Status != .pending else { return [] }
    return [loc.tr("settings.resolvers_verified", vpn.scanVerifiedCount)]
}

/// Stage 3 live stats: how many healthy resolvers were saved to
/// the remembered list after the scan.
private var stage3Details: [String] {
    guard scanFinished else { return [] }
    return [loc.tr("settings.scan_saved", remembered.count)]
}

/// The vertical stepper, minimal style (approved 2026-11-20):
/// a 1pt line, tiny markers (9pt hollow blue dot pending, 13pt
/// orange check done, 12pt orange spinner active), no card
/// behind the timeline, compact text and airy spacing. Blue +
/// orange only — a completed stage gets an ORANGE checkmark,
/// never green; the current stage is highlighted with a spinner.
private var scanStepper: some View {
    VStack(alignment: .leading, spacing: 0) {
        scanStageRow(titleKey: "settings.scan_stage1_title",
                     status: stage1Status, details: stage1Details)
        scanStageConnector(done: stage1Status == .done)
        scanStageRow(titleKey: "settings.scan_stage2_title",
                     status: stage2Status, details: stage2Details)
        scanStageConnector(done: stage2Status == .done)
        scanStageRow(titleKey: "settings.scan_stage3_title",
                     status: stage3Status, details: stage3Details)
    }
    .padding(.vertical, 4)
}

private func scanStageRow(titleKey: String,
                          status: ScanStageStatus, details: [String]) -> some View {
    HStack(alignment: .top, spacing: 10) {
        scanStageIcon(status: status)
        VStack(alignment: .leading, spacing: 2) {
            Text(loc.tr(titleKey))
                .font(.system(size: 13, weight: status == .pending ? .regular : .medium))
                .foregroundColor(status == .pending ? .secondary : .primary)
            ForEach(details, id: \.self) { detail in
                Text(detail)
                    .font(.caption)
                    .foregroundColor(.secondary)
            }
        }
        Spacer()
    }
}

private func scanStageIcon(status: ScanStageStatus) -> some View {
    // Tiny markers centred in a 13pt column (the largest marker,
    // the check, is 13pt). No filled circle behind the check and
    // no number in the pending dot — just the dot itself.
    ZStack {
        switch status {
        case .done:
            // Orange checkmark, never green.
            Image(systemName: "checkmark")
                .font(.system(size: 13, weight: .bold))
                .foregroundColor(Color("BrandOrange"))
        case .active:
            // Small orange spinner (medium style is 20pt; 0.6x = 12pt).
            ActivityIndicator(color: UIColor(named: "BrandOrange"))
                .scaleEffect(0.6)
        case .pending:
            Circle()
                .strokeBorder(Color("BrandBlue").opacity(0.5), lineWidth: 1)
                .frame(width: 9, height: 9)
        }
    }
    .frame(width: 13, height: 13)
}

private func scanStageConnector(done: Bool) -> some View {
    Rectangle()
        .fill(Color("BrandBlue").opacity(done ? 0.5 : 0.25))
        .frame(width: 1, height: 24)
        // Centered under the 13pt marker column (13 / 2 - 1 / 2 = 6).
        .padding(.leading, 6)
        .padding(.vertical, 2)
}

private var rememberedSection: some View {
    Group {
        // (1.0.5-beta53 iOS, Android beta51): every mode shows its own
        // pool — Custom and Import keep the resolvers a scan verified
        // from their list, in the same box as Built-in.
        if !remembered.isEmpty {
            VStack(alignment: .leading, spacing: 8) {
                // (Android ResolversHealthSection) Title with Copy all
                // on the same row; "N resolvers passed the check" (the
                // live verified count, else the pool size); the best
                // SEED_COUNT (24) rows, 5 visible and the rest
                // scrolling; "and N more saved" under the box. Copy all
                // still copies the whole pool.
                HStack(alignment: .center) {
                    Text(loc.tr("settings.remembered_resolvers_title"))
                        .font(.headline)
                    Spacer()
                    Button(action: copyAllRemembered) {
                        Text(loc.tr("settings.copy_all_resolvers", remembered.count))
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundColor(Color("BrandBlue"))
                            .lineLimit(1)
                            .padding(.horizontal, 10)
                            .frame(height: 32)
                            .overlay(RoundedRectangle(cornerRadius: 16).stroke(Color("BrandBlue"), lineWidth: 1))
                    }
                    .buttonStyle(ScaleOnPressStyle())
                }
                Text(loc.tr("settings.resolvers_spread_note", spreadCount))
                    .font(.footnote)
                    .foregroundColor(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
                ScrollView {
                    VStack(alignment: .leading, spacing: 8) {
                        ForEach(Array(remembered.prefix(ResolverHealthStore.seedCount)), id: \.addr) { entry in
                            rememberedRow(entry)
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 6)
                }
                .frame(height: 132)
                // Nested radius: outer card radius minus its padding.
                .background(RoundedRectangle(cornerRadius: UnbarRadius.inner, style: .continuous)
                    .fill(Color("SurfaceVariant").opacity(0.5)))
                if remembered.count > ResolverHealthStore.seedCount {
                    Text(loc.tr("settings.remembered_resolvers_more", remembered.count - ResolverHealthStore.seedCount))
                        .font(.footnote)
                        .foregroundColor(.secondary)
                }
            }
        }
    }
}

/// (Android) The live verified count when a session reports one, else
/// the saved pool's size.
private var spreadCount: Int {
    let live = StatsStore.shared.verifiedCount
    return live > 0 ? live : remembered.count
}

private func rememberedRow(_ entry: RememberedResolver) -> some View {
    Button(action: {
        UIPasteboard.general.string = entry.addr
    }) {
        HStack {
            Text(entry.addr)
                .font(.subheadline)
                .foregroundColor(.primary)
            // (1.0.3): transport tag between ip:port and the ping.
            transportTag(entry.transport)
            Spacer()
            Text("\(entry.rttMs) ms")
                .font(.caption)
                .foregroundColor(.secondary)
            Image(systemName: "doc.on.doc")
                .font(.caption)
                .foregroundColor(Color("BrandBlue"))
        }
        // The row is numbers + an IP (mathematical, left-to-right): forced LTR
        // so the Persian RTL locale neither mirrors the row nor reverses the IP.
        .environment(\.layoutDirection, .leftToRight)
    }
    .buttonStyle(ScaleOnPressStyle())
}

/// (1.0.3): small transport tag on a remembered row — "UDP" on a
/// blue container, "TCP" on an orange container, "UDP·TCP" blue
/// container with orange text (blue and orange only). Unknown
/// (entries saved before 1.0.3) shows nothing. Pill radius 8,
/// text centred.
@ViewBuilder
private func transportTag(_ transport: String?) -> some View {
    switch (transport ?? "").lowercased().replacingOccurrences(of: " ", with: "") {
    case "udp":
        tagPill("UDP", fill: Color("BrandBlue").opacity(0.16), text: Color("BrandBlue"))
    case "tcp":
        tagPill("TCP", fill: Color("BrandOrange").opacity(0.20), text: Color("BrandOrange"))
    case "udp+tcp", "tcp+udp":
        tagPill("UDP·TCP", fill: Color("BrandBlue").opacity(0.16), text: Color("BrandOrange"))
    default:
        EmptyView()
    }
}

private func tagPill(_ label: String, fill: Color, text: Color) -> some View {
    Text(label)
        .font(.system(size: 11, weight: .semibold))
        .lineLimit(1)
        .multilineTextAlignment(.center)
        .foregroundColor(text)
        .padding(.horizontal, 6)
        .padding(.vertical, 1)
        .background(RoundedRectangle(cornerRadius: 8, style: .continuous).fill(fill))
}

private var proxySection: some View {
    Section(header: Text(loc.tr("settings.proxy"))) {
        HStack {
            Text(loc.tr("settings.proxy_port"))
            Spacer()
            TextField("1080", text: $socksPortText)
                .keyboardType(.numberPad)
                .multilineTextAlignment(.trailing)
                .frame(width: 100)
        }
        // (1.0.5-beta53 iOS, Android beta51/52) Authentication is opt-in
        // behind a switch, on when credentials are saved. Off = no
        // username/password: the two fields fold away (250 ms ease) and,
        // once the fold has finished, the credentials are cleared and
        // saved — clearing them mid-animation made the page jump.
        TCPModeSwitchRow(label: loc.tr("settings.socks_auth_label"),
                         subtitle: loc.tr("settings.socks_auth_subtitle"),
                         isOn: socksAuthBinding)
        if socksAuthOn {
            TextField(loc.tr("settings.proxy_username"), text: $settings.socksUsername)
                .autocapitalization(.none)
                .disableAutocorrection(true)
                .transition(.opacity)
            SecureField(loc.tr("settings.proxy_password"), text: $socksPassword)
                .autocapitalization(.none)
                .disableAutocorrection(true)
                .transition(.opacity)
            // (Android) A password without a username is ignored.
            if !socksPassword.trimmingCharacters(in: .whitespaces).isEmpty
                && settings.socksUsername.trimmingCharacters(in: .whitespaces).isEmpty {
                Text(loc.tr("settings.socks_password_needs_username"))
                    .font(.footnote)
                    .foregroundColor(Color("BrandOrange"))
                    .fixedSize(horizontal: false, vertical: true)
            }
        }
    }
}

private var socksAuthBinding: Binding<Bool> {
    Binding(get: { socksAuthOn }, set: { on in
        withAnimation(.easeInOut(duration: 0.25)) {
            socksAuthOn = on
        }
        guard !on else { return }
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) {
            // Switched back on during the fold: keep what is there.
            guard !socksAuthOn else { return }
            if !settings.socksUsername.isEmpty {
                settings.socksUsername = ""
            }
            if !socksPassword.isEmpty || !KeychainHelper.shared.socksPassword().isEmpty {
                socksPassword = ""
                KeychainHelper.shared.setSocksPassword("")
            }
        }
    })
}

private var bandwidthSection: some View {
    // (Android) Two number fields, KB/s, 0 = unlimited; saved as typed.
    Section(header: Text(loc.tr("settings.bandwidth"))) {
        labeledNumberField(loc.tr("settings.bandwidth_up"), text: $bandwidthUpText) { v in
            settings.bandwidthUpKBps = v
        }
        labeledNumberField(loc.tr("settings.bandwidth_down"), text: $bandwidthDownText) { v in
            settings.bandwidthDownKBps = v
        }
    }
}

private func labeledNumberField(_ label: String, text: Binding<String>,
                                onValue: @escaping (Int) -> Void) -> some View {
    VStack(alignment: .leading, spacing: 4) {
        Text(label)
            .font(.footnote)
            .foregroundColor(.secondary)
        TextField("0", text: Binding(get: { text.wrappedValue }, set: { new in
            let digits = String(new.filter { ("0"..."9").contains($0) }.prefix(6))
            text.wrappedValue = digits
            onValue(Int(digits) ?? 0)
        }))
        .keyboardType(.numberPad)
    }
}

private var routingSection: some View {
    Section(header: Text(loc.tr("settings.routing"))) {
        // (1.0.5-beta53 iOS) The app's own switch — never the system Toggle.
        TCPModeSwitchRow(label: loc.tr("settings.geo_bypass"), isOn: $settings.geoBypass)
        // The cost of this being on, in plain
        // words, right under the switch.
        NoteText(loc.tr("settings.geo_bypass_warning"))
        GeoFilesRow()
        // (Android) Custom bypass list: one domain or IP per line
        // (commas also work); saved as the core's comma list.
        VStack(alignment: .leading, spacing: 4) {
            Text(loc.tr("settings.bypass_placeholder"))
                .font(.footnote)
                .foregroundColor(.secondary)
            TextEditor(text: Binding(get: { bypassText }, set: { new in
                bypassText = new
                settings.bypassDomains = Self.bypassList(new).joined(separator: ",")
            }))
            .autocapitalization(.none)
            .disableAutocorrection(true)
            .frame(minHeight: 66, maxHeight: 110)
        }
        // Android shows Per-app routing here (VPN mode); on iOS it needs
        // enterprise management, so a note stands in for it.
        if settings.connectionMode == .vpn {
            NoteText(loc.tr("settings.system_footer"))
        }
    }
}

/// Android parseLines: split on new lines and commas, trim, drop
/// empties and duplicates.
private static func bypassList(_ raw: String) -> [String] {
    raw.components(separatedBy: CharacterSet(charactersIn: "\n,"))
        .map { $0.trimmingCharacters(in: .whitespaces) }
        .filter { !$0.isEmpty }
        .distinctPreservingOrder()
}

private static func bypassLines(_ stored: String) -> String {
    bypassList(stored).joined(separator: "\n")
}

// (1.0.5, H5) Protection: Always-on (on-demand VPN, key kept) and
// the Kill switch, each with a one-line explanation under it.
private var protectionSection: some View {
    Section(header: Text(loc.tr("settings.protection")),
            footer: Text(loc.tr("settings.protection_footer"))) {
        // Same rows as TCP Mode (1.0.4): the app's blue TCPModeSwitchRow
        // (never the stock green/grey Toggle) with its NoteText under it.
        TCPModeSwitchRow(label: loc.tr("settings.on_demand"),
                         isOn: $settings.onDemandEnabled)
        NoteText(loc.tr("settings.on_demand_hint"))
        TCPModeSwitchRow(label: loc.tr("settings.kill_switch"),
                         isOn: $settings.killSwitch)
        NoteText(loc.tr("settings.kill_switch_hint"))
    }
}

// (Android AppearanceSection) Language and theme as chips.
private var appearanceSection: some View {
    Section(header: Text(loc.tr("settings.appearance_section"))) {
        VStack(alignment: .leading, spacing: 8) {
            Text("Language / زبان")
                .font(.footnote)
            HStack(spacing: 8) {
                choiceChip(loc.tr("settings.language_system"), selected: settings.language == .system) {
                    settings.language = .system
                }
                choiceChip("English", selected: settings.language == .en) {
                    settings.language = .en
                }
                choiceChip("فارسی", selected: settings.language == .fa) {
                    settings.language = .fa
                }
            }
        }
        VStack(alignment: .leading, spacing: 8) {
            Text(loc.tr("settings.appearance"))
                .font(.footnote)
            HStack(spacing: 8) {
                choiceChip(loc.tr("settings.appearance_system"), selected: settings.appearance == .system) {
                    settings.appearance = .system
                }
                choiceChip(loc.tr("settings.appearance_light"), selected: settings.appearance == .light) {
                    settings.appearance = .light
                }
                choiceChip(loc.tr("settings.appearance_dark"), selected: settings.appearance == .dark) {
                    settings.appearance = .dark
                }
            }
        }
    }
    .onReceive(settings.$language) { _ in
        // Apply the language immediately; strings reload through
        // the LocalizationManager.
        LocalizationManager.shared.language = settings.language
    }
    .onReceive(settings.$appearance) { _ in
        ThemeManager.shared.appearance = settings.appearance
    }
}

/// The app's chip (same look as the MTU chips): blue filled when
/// selected, blue outline otherwise; 34pt, text centred.
private func choiceChip(_ title: String, selected: Bool, action: @escaping () -> Void) -> some View {
    Button(action: action) {
        Text(title)
            .font(.system(size: 15, weight: selected ? .semibold : .regular))
            .lineLimit(1)
            .padding(.horizontal, 14)
            .frame(height: 34, alignment: .center)
            .background(selected ? Color("BrandBlue") : Color("SurfaceVariant"))
            .foregroundColor(selected ? .white : Color("BrandBlue"))
            .clipShape(Capsule())
            .overlay(Capsule().stroke(Color("BrandBlue"), lineWidth: selected ? 0 : 1))
    }
    .buttonStyle(ScaleOnPressStyle())
}

private var supportSection: some View {
    Section(header: Text(loc.tr("settings.section_diagnostics"))) {
        // (1.0.5-beta53 iOS, Android "Speeds in notification") The Live
        // Activity stands in for Android's notification.
        TCPModeSwitchRow(label: loc.tr("settings.speeds_in_live_activity"),
                         isOn: $settings.showSpeedsInLiveActivity)
        // (1.0.5-beta53 iOS, Android beta48/51) Diagnostic logs: the
        // detailed lines (Stats, stream closes); while on, a logs
        // button also shows at the top of Home.
        TCPModeSwitchRow(label: loc.tr("settings.diagnostic_logs"),
                         subtitle: loc.tr("settings.diagnostic_logs_note"),
                         isOn: $settings.diagnosticLogs)
        // Android order: View logs, then History.
        NavigationLink(destination: LogsView().environmentObject(loc)) {
            Text(loc.tr("settings.logs"))
        }
        NavigationLink(destination: HistoryView().environmentObject(loc)) {
            Text(loc.tr("settings.history"))
        }
        // (1.0.3, Android PathDiagnosticsPanel): live per-path
        // diagnostics inline, collapsed by default: title + subtitle and
        // a chevron; open, the summary with Copy and one panel per path.
        PathDiagnosticsPanel().environmentObject(loc)
        // Check for update (Android: last row of System & diagnostics):
        // one tap checks GitHub Releases for a newer build. While a
        // check runs the row is disabled and shows a spinner.
        Button(action: startUpdateCheck) {
            HStack {
                Text(loc.tr("update.check"))
                Spacer()
                if updateChecking {
                    ActivityIndicator()
                } else {
                    Image(systemName: "chevron.right")
                        .font(.caption)
                        .foregroundColor(.secondary)
                }
            }
        }
        .buttonStyle(ScaleOnPressStyle(tinted: true))
        .disabled(updateChecking)
    }
}

// MARK: - Actions

/// 3s debounce: every keystroke cancels the pending save and
/// restarts the clock; the save writes the raw text and the
/// snapshot normalizes it, without ever touching the field.
private func scheduleCustomSave() {
    customSaveWorkItem?.cancel()
    let work = DispatchWorkItem { [customText] in
        settings.customResolvers = customText
    }
    customSaveWorkItem = work
    DispatchQueue.main.asyncAfter(deadline: .now() + 3.0, execute: work)
}

private func testResolvers() {
    guard !isTestingResolvers && !vpn.testScanRunning else { return }
    isTestingResolvers = true
    scanFinished = false
    vpn.testResolvers { _ in
        isTestingResolvers = false
        scanFinished = true
        refreshRemembered()
    }
}

/// One check per tap, no retries: the result is a notice alert,
/// or the update dialog when a newer release exists.
private func startUpdateCheck() {
    guard !updateChecking else { return }
    updateChecking = true
    AppUpdateChecker.checkForUpdate(currentVersion: appVersion()) { result in
        updateChecking = false
        switch result {
        case .upToDate:
            updateNoticeTitle = loc.tr("update.check")
            updateNoticeMessage = loc.tr("update.latest")
            showUpdateAlert = true
        case .failed(let kind):
            updateNoticeTitle = loc.tr("common.error")
            switch kind {
            case .noPage:
                updateNoticeMessage = loc.tr("update.no_page")
            default:
                updateNoticeMessage = loc.tr("update.check_failed")
            }
            showUpdateAlert = true
        case .available(let release):
            updateRelease = release
            showUpdateAlert = true
        }
    }
}

/// The installed version name, from the bundle — the same value
/// the About screen shows (without the build number).
private func appVersion() -> String {
    Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "0.1"
}

/// The update dialog's message: the new version, then the release
/// notes. Notes are capped at 500 characters — the full notes are
/// on the release page the dialog opens.
private var updateDialogMessage: String {
    guard let release = updateRelease else { return "" }
    var message = loc.tr("update.available_body", release.version)
    if !release.notes.isEmpty {
        let shown = release.notes.count > 500
            ? String(release.notes.prefix(500)) + "…"
            : release.notes
        message += "\n\n" + shown
    }
    return message
}

private func refreshRemembered() {
    remembered = settings.poolStore.load()
}

private func copyAllRemembered() {
    UIPasteboard.general.string = remembered.map { $0.addr }.joined(separator: ", ")
}

// MARK: - Save

private func save() {
    customSaveWorkItem?.cancel()
    settings.customResolvers = customText
    if let port = Int(socksPortText), port > 0, port <= 65535 {
        settings.socksPort = port
    }
    KeychainHelper.shared.setSocksPassword(socksPassword)
    settings.save()
    // Writes the Always-on (on-demand) and Kill switch choices into
    // the saved VPN configuration without reconnecting; other changes
    // apply on next connect.
    vpn.applySettings()
}

}


// MARK: - Live answer size (1.0.5)

/// The answer size Auto is using right now: the largest answer limit
/// Soar has proven on a healthy path (verified, not suspended). Soar
/// sizes each path on its own, starting at 512 and trying larger
/// classes up to 1232, so this can rise while connected. Read from
/// the shared stats snapshot every 3 s; hidden when not connected.
struct LiveAnswerSizeNote: View {
    @EnvironmentObject private var loc: LocalizationManager
    @State private var limit = 0
    private let timer = Timer.publish(every: 3, on: .main, in: .common).autoconnect()

    var body: some View {
        Group {
            if limit > 0 {
                Text(loc.tr("settings.dns_answer_size_live", limit))
                    .font(.footnote)
                    .foregroundColor(Color("BrandBlue"))
            }
        }
        .onAppear(perform: reload)
        .onReceive(timer) { _ in reload() }
    }

    private func reload() {
        guard let data = AppGroup.defaults?.data(forKey: SharedKey.stats),
              let snapshot = StatsSnapshot.decode(data),
              snapshot.state != "stopped" else {
            limit = 0
            return
        }
        limit = snapshot.pathStats
            .filter { $0.verified && !$0.suspended && $0.answerLimit > 0 }
            .map { $0.answerLimit }
            .max() ?? 0
    }
}

// MARK: - Path diagnostics (1.0.3)

/// Path diagnostics: the core's Stats() "pathStats" array, as the
/// extension writes it into the shared stats snapshot, shown per
/// path — state, transport, RTT, loss, window, answer limit and
/// query-name length — with a Copy button for bug reports.
/// Re-read every 3 s while the page is open. Nested radius: 24
/// outer card / 16 padding / 8 inner panels. Numbers and IPs are
/// forced LTR so the Persian layout never mirrors them.
struct PathDiagnosticsPanel: View {
    @EnvironmentObject private var loc: LocalizationManager
    @State private var expanded = false
    @State private var paths: [SoarPathStat] = []
    @State private var copied = false
    private let timer = Timer.publish(every: 3, on: .main, in: .common).autoconnect()

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            Button(action: {
                withAnimation(.easeInOut(duration: 0.2)) { expanded.toggle() }
                copied = false
                if expanded { reload() }
            }) {
                HStack(alignment: .center, spacing: 8) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(loc.tr("paths.title"))
                            .foregroundColor(.primary)
                        Text(loc.tr("paths.subtitle"))
                            .font(.footnote)
                            .foregroundColor(.secondary)
                            .fixedSize(horizontal: false, vertical: true)
                    }
                    Spacer()
                    Image(systemName: expanded ? "chevron.up" : "chevron.down")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundColor(.secondary)
                        .frame(width: 24, height: 24, alignment: .center)
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(ScaleOnPressStyle(pressedScale: 0.98))
            if expanded {
                HStack(alignment: .center, spacing: 12) {
                    Text(paths.isEmpty
                         ? loc.tr("paths.empty")
                         : loc.tr("paths.summary", paths.count, paths.filter { isHealthy($0) }.count))
                        .font(.footnote)
                        .foregroundColor(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                    Spacer()
                    Button(action: copyReport) {
                        OutlinedPillLabel(copied ? loc.tr("common.copied") : loc.tr("common.copy"),
                                          systemImage: "doc.on.doc")
                    }
                    .buttonStyle(ScaleOnPressStyle())
                }
                ForEach(Array(paths.enumerated()), id: \.offset) { _, path in
                    row(path)
                }
            }
        }
        .padding(.vertical, 4)
        .onReceive(timer) { _ in if expanded { reload() } }
    }

    private func reload() {
        guard let data = AppGroup.defaults?.data(forKey: SharedKey.stats),
              let snapshot = StatsSnapshot.decode(data),
              snapshot.state != "stopped" else {
            paths = []
            return
        }
        paths = snapshot.pathStats
    }

    private func isHealthy(_ p: SoarPathStat) -> Bool {
        // Older extension builds have no "healthy" key: approximate.
        return p.healthy ?? (p.verified && !p.suspended && p.loss < 0.5)
    }

    private func stateKey(_ p: SoarPathStat) -> String {
        if p.suspended { return "paths.state.suspended" }
        if !p.verified { return "paths.state.unverified" }
        return isHealthy(p) ? "paths.state.healthy" : "paths.state.degraded"
    }

    private func stateColor(_ p: SoarPathStat) -> Color {
        if p.suspended || !p.verified { return Color("BrandOrange") }
        return isHealthy(p) ? Color("BrandBlue") : .secondary
    }

    private func row(_ p: SoarPathStat) -> some View {
        VStack(spacing: 6) {
            HStack {
                Text(p.resolver.isEmpty ? "—" : p.resolver)
                    .font(.system(.subheadline, design: .monospaced).weight(.semibold))
                    .environment(\.layoutDirection, .leftToRight)
                Spacer()
                Text(loc.tr(stateKey(p)))
                    .font(.caption.weight(.bold))
                    .foregroundColor(stateColor(p))
            }
            HStack(spacing: 0) {
                metric(loc.tr("paths.transport"), p.transport.isEmpty ? "—" : p.transport)
                metric(loc.tr("paths.rtt"), "\(p.rttMs) ms")
                metric(loc.tr("paths.loss"), String(format: "%.0f%%", locale: Locale(identifier: "en_US_POSIX"), p.loss * 100))
            }
            HStack(spacing: 0) {
                metric(loc.tr("paths.window"), String(format: "%.1f", locale: Locale(identifier: "en_US_POSIX"), p.window))
                metric(loc.tr("paths.answer_limit"), "\(p.answerLimit)")
                metric(loc.tr("paths.name_len"), "\(p.nameLen)")
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(Color("SurfaceVariant").opacity(0.5))
        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.inner, style: .continuous))
    }

    private func metric(_ label: String, _ value: String) -> some View {
        VStack(spacing: 2) {
            Text(label)
                .font(.caption2)
                .foregroundColor(.secondary)
            Text(value)
                .font(.system(.caption, design: .monospaced))
                .environment(\.layoutDirection, .leftToRight)
        }
        .frame(maxWidth: .infinity)
        .multilineTextAlignment(.center)
    }

    private func copyReport() {
        let version = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? ""
        guard !paths.isEmpty else {
            UIPasteboard.general.string = "Unbar \(version) path diagnostics: no paths"
            copied = true
            return
        }
        var lines = ["Unbar \(version) path diagnostics: \(paths.count) paths, \(paths.filter { isHealthy($0) }.count) healthy"]
        for p in paths {
            let state: String
            if p.suspended { state = "suspended" }
            else if !p.verified { state = "unverified" }
            else { state = isHealthy(p) ? "healthy" : "degraded" }
            lines.append("\(p.resolver) state=\(state) transport=\(p.transport) rtt=\(p.rttMs)ms "
                + String(format: "loss=%.2f window=%.1f", locale: Locale(identifier: "en_US_POSIX"), p.loss, p.window)
                + " answer_limit=\(p.answerLimit) name_len=\(p.nameLen) inflight=\(p.inflight)")
        }
        UIPasteboard.general.string = lines.joined(separator: "\n")
        copied = true
    }
}

// (1.0.5) Downloaded Iran geo lists: state and the Update button. The
// lists are not bundled; they download once after the first connect,
// then refresh daily by themselves; this button forces one now. Polls every second while an update runs,
// every 5 s otherwise.
private struct GeoFilesRow: View {
    @EnvironmentObject private var vpn: VPNManager
    @EnvironmentObject private var loc: LocalizationManager
    @State private var info: GeoFilesInfo?
    @State private var ticks = 0
    private let timer = Timer.publish(every: 1, on: .main, in: .common).autoconnect()

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            ForEach(statusLines, id: \.self) { line in
                NoteText(line)
            }
            if let info = info, !info.updating, !info.error.isEmpty {
                Text(loc.tr("settings.geo_files_failed", loc.tr(geoErrorKey(info.errorCode))))
                    .font(.footnote)
                    .foregroundColor(Color("BrandOrange"))
                    .fixedSize(horizontal: false, vertical: true)
            }
            Button(loc.tr("settings.geo_files_update")) {
                vpn.updateGeoFiles { info = $0 ?? info }
            }
            .buttonStyle(ScaleOnPressStyle(tinted: true))
            .disabled(info?.updating == true)
        }
        .onAppear { vpn.geoFilesInfo(reload: true) { info = $0 } }
        .onReceive(timer) { _ in
            ticks += 1
            if info?.updating == true || ticks % 5 == 0 {
                vpn.geoFilesInfo { info = $0 ?? info }
            }
        }
    }

    // Version and date of the lists on their own lines, matching Android.
    private var statusLines: [String] {
        guard let info = info else { return [] }
        if info.updating { return [loc.tr("settings.geo_files_updating")] }
        if info.loaded {
            let date = info.updatedAt.map {
                DateFormatter.localizedString(from: $0, dateStyle: .medium, timeStyle: .none)
            } ?? "-"
            return [loc.tr("settings.geo_files_version", info.version.isEmpty ? "-" : info.version),
                    loc.tr("settings.geo_files_updated", date)]
        }
        return [loc.tr("settings.geo_files_none")]
    }

    // Short localized reason from the core's error code; the raw text
    // is only in the log.
    private func geoErrorKey(_ code: String) -> String {
        switch code {
        case "timeout": return "settings.geo_error.timeout"
        case "no_network": return "settings.geo_error.no_network"
        case "blocked": return "settings.geo_error.blocked"
        case "bad_file": return "settings.geo_error.bad_file"
        case "storage": return "settings.geo_error.storage"
        default: return "settings.geo_error.unknown"
        }
    }

}

// MARK: - Network test (1.0.5)

/// What gets through on the network the phone is on: plain DNS, DNS
/// reaching the server, a real tunnel handshake. Read-only until the
/// user taps "Use for this network", which saves TCP mode and answer
/// size for this network only (NetworkSettingsStore). While connected
/// the test runs in the extension (outside its own tunnel); while
/// disconnected, in the app.
struct NetworkTestView: View {
    @EnvironmentObject private var loc: LocalizationManager
    @EnvironmentObject private var vpn: VPNManager
    @ObservedObject private var model = NetworkTestModel.shared
    @State private var notStarted = false
    @State private var noNetwork = false
    @State private var copied = false
    @State private var saved: NetworkSettingsStore.Entry?

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                card {
                    Text(loc.tr("nettest.intro"))
                        .font(.subheadline)
                        .fixedSize(horizontal: false, vertical: true)
                    // (Android) Start is a filled button; while the
                    // test runs, an outlined Stop and a small spinner.
                    HStack(spacing: 8) {
                        if model.running {
                            Button(action: { model.stop(vpn: vpn) }) {
                                OutlinedPillLabel(loc.tr("nettest.stop"))
                            }
                            .buttonStyle(ScaleOnPressStyle())
                            ActivityIndicator(color: UIColor(named: "BrandBlue"))
                        } else {
                            Button(action: {
                                model.start(vpn: vpn) { ok in notStarted = !ok }
                            }) {
                                FilledPillLabel(loc.tr("nettest.start"))
                            }
                            .buttonStyle(ScaleOnPressStyle())
                        }
                        Spacer()
                    }
                    if model.running {
                        Text(loc.tr(stageKey))
                            .font(.footnote)
                            .foregroundColor(Color("BrandBlue"))
                    }
                    if notStarted && !model.running {
                        Text(loc.tr("nettest.not_started"))
                            .font(.footnote)
                            .foregroundColor(Color("BrandOrange"))
                    }
                }
                if let r = model.result, !r.running, r.stage > 0 {
                    verdictCard(r)
                }
                if let e = saved {
                    card {
                        Text(loc.tr("nettest.saved", tcpLabel(e.tcpOn), sizeLabel(e.maxAnswer)))
                            .font(.subheadline)
                            .fixedSize(horizontal: false, vertical: true)
                        Button(action: {
                            let key = ResolverHealthStore.shared.currentNetworkKey()
                            NetworkSettingsStore.shared.remove(networkKey: key)
                            NetworkDnsStore.shared.remove(networkKey: key)
                            saved = nil
                        }) {
                            Text(loc.tr("nettest.forget"))
                                .font(.system(size: 15, weight: .semibold))
                                .foregroundColor(Color("BrandBlue"))
                                .frame(minHeight: 40)
                        }
                        .buttonStyle(ScaleOnPressStyle())
                    }
                }
                if model.networkDnsSkipped && (model.running || model.result != nil) {
                    // Connected with no network DNS remembered for this
                    // network: say so where its row would be.
                    Text(loc.tr("nettest.network_dns_skipped"))
                        .font(.footnote)
                        .foregroundColor(Color("BrandOrange"))
                        .fixedSize(horizontal: false, vertical: true)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(12)
                        .background(Color("Surface"))
                        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.inner, style: .continuous))
                }
                if let rows = model.result?.rows, !rows.isEmpty {
                    ForEach(rows, id: \.resolver) { row in
                        rowView(row, noServer: model.result?.noServer ?? false)
                    }
                }
            }
            .padding()
        }
        .background(Color("AppBackground"))
        .navigationBarTitle(loc.tr("nettest.title"), displayMode: .inline)
        .onAppear { saved = NetworkSettingsStore.shared.get(networkKey: ResolverHealthStore.shared.currentNetworkKey()) }
    }

    private var stageKey: String {
        switch model.result?.stage ?? 1 {
        case 1: return "nettest.stage1"
        case 2: return "nettest.stage2"
        default: return "nettest.stage3"
        }
    }

    private func tcpLabel(_ on: Bool) -> String { loc.tr(on ? "nettest.tcp_on" : "nettest.tcp_auto") }
    private func sizeLabel(_ v: Int) -> String {
        v == 0 ? loc.tr("nettest.size_auto") : String(format: "%d", locale: Locale(identifier: loc.effectiveCode), v)
    }

    private func card<Content: View>(@ViewBuilder _ content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 10, content: content)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(UnbarRadius.cardPadding)
            .background(Color("Surface"))
            .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
    }

    private func verdictCard(_ r: NetTestResultModel) -> some View {
        let s = r.summary
        let good = s.verdict == "ok" || s.verdict == "tcp_only"
        let verdictKey: String
        switch s.verdict {
        case "ok": verdictKey = "nettest.verdict.ok"
        case "tcp_only": verdictKey = "nettest.verdict.tcp_only"
        case "zone_blocked": verdictKey = "nettest.verdict.zone_blocked"
        case "dns_blocked": verdictKey = "nettest.verdict.dns_blocked"
        default: verdictKey = "nettest.verdict.no_server"
        }
        // The app's TCP switch offers auto/on; "only" is shown and saved as on.
        let tcpOn = s.recTcpMode == "on" || s.recTcpMode == "only"
        return card {
            Text(loc.tr(verdictKey))
                .font(.subheadline.weight(.bold))
                .foregroundColor(Color(good ? "BrandBlue" : "BrandOrange"))
            NoteText(loc.tr("nettest.counts", s.tested, s.plainWorks, s.zoneReach, s.verified))
            if s.onlyAaaa { NoteText(loc.tr("nettest.only_aaaa")) }
            if r.canceled {
                Text(loc.tr("nettest.canceled")).font(.footnote).foregroundColor(Color("BrandOrange"))
            }
            if s.hasRec {
                Text(loc.tr("nettest.suggest", tcpLabel(tcpOn), sizeLabel(s.recMaxAnswer)))
                    .font(.subheadline)
                if saved?.tcpOn != tcpOn || saved?.maxAnswer != s.recMaxAnswer {
                    Button(action: {
                        if let key = ResolverHealthStore.shared.currentNetworkKey() {
                            NetworkSettingsStore.shared.put(networkKey: key, tcpOn: tcpOn, maxAnswer: s.recMaxAnswer)
                            saved = NetworkSettingsStore.shared.get(networkKey: key)
                            noNetwork = false
                        } else {
                            noNetwork = true
                        }
                    }) {
                        FilledPillLabel(loc.tr("nettest.use"))
                    }
                    .buttonStyle(ScaleOnPressStyle())
                }
                if noNetwork {
                    Text(loc.tr("nettest.no_network")).font(.footnote).foregroundColor(Color("BrandOrange"))
                }
            }
            // (Android network_test_share) Share report opens the share
            // sheet; Copy report stays beside it (iOS addition).
            HStack(spacing: 8) {
                Button(action: { ShareSheet.share(text: r.report) }) {
                    OutlinedPillLabel(loc.tr("nettest.share_report"), systemImage: "square.and.arrow.up")
                }
                .buttonStyle(ScaleOnPressStyle())
                Button(action: {
                    UIPasteboard.general.string = r.report
                    copied = true
                }) {
                    OutlinedPillLabel(copied ? loc.tr("common.copied") : loc.tr("nettest.copy_report"),
                                      systemImage: "doc.on.doc")
                }
                .buttonStyle(ScaleOnPressStyle())
            }
            NoteText(loc.tr("nettest.report_note"))
        }
    }

    // One resolver: the address (always LTR), then plain DNS, reach to
    // the server and the tunnel, in the app's language and direction.
    private func rowView(_ row: NetTestRowModel, noServer: Bool) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 6) {
                Text(verbatim: row.resolver)
                    .font(.system(.subheadline, design: .monospaced))
                    .environment(\.layoutDirection, .leftToRight)
                if row.system {
                    Text(loc.tr("nettest.network_dns"))
                        .font(.footnote)
                        .foregroundColor(.secondary)
                }
            }
            Text(loc.tr("nettest.row_plain", st(row.plainUdp), st(row.plainTcp)))
                .font(.footnote)
                .foregroundColor(.secondary)
            if !noServer {
                Text(loc.tr("nettest.row_server", st(row.zoneUdp), st(row.zoneTcp))
                     + (row.zoneAaaa.isEmpty ? "" : loc.tr("nettest.row_aaaa", st(row.zoneAaaa))))
                    .font(.footnote)
                    .foregroundColor(.secondary)
                Text(row.verified
                     ? loc.tr("nettest.row_tunnel", row.transport.uppercased(), row.recordType, row.answerLimit, row.tunnelRttMs)
                     : loc.tr("nettest.row_tunnel_none"))
                    .font(.footnote)
                    .foregroundColor(Color(row.verified ? "BrandBlue" : "BrandOrange"))
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(12)
        .background(Color("Surface"))
        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.inner, style: .continuous))
    }

    // The core's per-query result codes, in the user's language.
    private func st(_ code: String) -> String {
        switch code {
        case "ok": return loc.tr("nettest.st_ok")
        case "timeout": return loc.tr("nettest.st_timeout")
        case "refused": return loc.tr("nettest.st_refused")
        case "servfail": return loc.tr("nettest.st_servfail")
        case "": return loc.tr("nettest.st_none")
        default: return loc.tr("nettest.st_error")
        }
    }
}
