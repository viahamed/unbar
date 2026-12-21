// HomeView.swift — the Model B dashboard.
// A big status card ("You are not protected" / "You are protected" plus the connected server's IP), live stat cards (speed, latency, data usage), the active server, and the status-card footer that connects/disconnects (1.0.53, item 45, variant D — the big Connect button is gone).

import SwiftUI

public struct HomeView: View {
    var splashLogoNamespace: Namespace.ID? = nil
    var headerLogoVisible: Bool = true
    @EnvironmentObject private var settings: AppSettings
    @EnvironmentObject private var vpn: VPNManager
    @EnvironmentObject private var stats: StatsStore
    @EnvironmentObject private var loc: LocalizationManager
    @EnvironmentObject private var router: TabRouter
    @Environment(\.colorScheme) private var colorScheme

@State private var showError = false
@State private var errorKey = ""
@State private var showLogs = false
/// (1.0.5-beta53 iOS) The status-card mode switch is held down.
@State private var modeSwitchPressed = false

public init(splashLogoNamespace: Namespace.ID? = nil,
                headerLogoVisible: Bool = true) {
        self.splashLogoNamespace = splashLogoNamespace
        self.headerLogoVisible = headerLogoVisible
    }

public var body: some View {
    NavigationView {
        ScrollView {
            // (1.0.5-beta53 iOS, Android beta22 onward) Android's Home:
            // Guide, the status card, the no-server card (only with no
            // server), the stats grid. The logo lockup sits in the top
            // bar (no "Home" title, no server row: the status card shows
            // the server). 14pt between items, 16 x 14 page padding.
            VStack(spacing: 14) {
                tutorialSection
                statusCard
                // (Android failover_switched, shown there in the
                // connection notification) iOS cannot change the Live
                // Activity from the tunnel, so the notice also shows
                // here for ~10 s after an automatic server switch.
                if let switched = stats.failoverSwitchedTo, vpn.isConnected {
                    Text(loc.tr("home.failover_switched", switched))
                        .font(.footnote)
                        .foregroundColor(Color("BrandOrange"))
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .fixedSize(horizontal: false, vertical: true)
                        .transition(.opacity)
                }
                if settings.servers.isEmpty {
                    noServerCard
                }
                statsGrid
                if vpn.state == .connected && settings.connectionMode == .socks {
                    NoteText(loc.tr("home.socks_note"))
                }
                Spacer().frame(height: 68)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 14)
        }
        // Page background (1.0.2 Cloud: light #F2F6FB, dark #101722).
        .background(Color("AppBackground"))
        // (1.0.31): the Home content keeps the locale direction
        // (RTL in Persian); the nav bar itself is forced LTR by the
        // NavigationView environment below, so the title stays left
        // and the moon toggle stays right.
        .environment(\.layoutDirection, loc.isRTL ? .rightToLeft : .leftToRight)
        // (1.0.5-beta53 iOS, Android UnbarApp top bar) The logo lockup
        // is the bar's title on Home; logs (only with Diagnostic logs
        // on) and the theme toggle on the end side, 8pt in from the edge.
        .navigationBarTitle("", displayMode: .inline)
        .navigationBarItems(leading: brandHeader, trailing: topBarButtons)
        // Hidden link driven by the debug shortcut button.
        .background(
            NavigationLink(destination: LogsView().environmentObject(loc), isActive: $showLogs) {
                EmptyView()
            }
        )
    }
    // (1.0.31): the Home top bar (nav title + moon toggle) stays LTR
    // in every language — in Persian the bar must not mirror.
    .environment(\.layoutDirection, .leftToRight)
    .onAppear {
        // (Android homeVisible) The live latency re-pings only while
        // Home is on screen.
        stats.homeVisible = true
        if vpn.isConnected {
            stats.startPolling()
            vpn.maybeBackgroundRescan()
        }
    }
    .onDisappear {
        stats.homeVisible = false
    }
    .onReceive(NotificationCenter.default.publisher(
        for: UIApplication.willEnterForegroundNotification)) { _ in
        // (1.0.53, item 40): foreground while connected is a
        // background re-scan trigger — a thin/stale pool refreshes
        // silently. maybeBackgroundRescan itself guards on
        // connected, Built-in, pool state, and once-a-day.
        if vpn.isConnected {
            vpn.maybeBackgroundRescan()
        }
    }
    .onReceive(vpn.$state) { state in
        if state == .connected {
            stats.startPolling()
            vpn.maybeBackgroundRescan()
            if let server = settings.activeServer {
                ConnectionHistoryStore.shared.sessionStarted(
                    serverName: server.name, serverZone: server.zone,
                    upBytes: stats.upBytes, downBytes: stats.downBytes)
            }
        } else if state == .disconnected {
            stats.stopPolling()
            ConnectionHistoryStore.shared.sessionEnded(
                upBytes: stats.upBytes, downBytes: stats.downBytes)
        }
    }
    .alert(isPresented: $showError) {
        Alert(title: Text(loc.tr("common.error")),
              message: Text(loc.tr(errorKey)),
              dismissButton: .default(Text(loc.tr("common.ok"))))
    }
}

// MARK: - Top bar buttons

/// Debug shortcut (1.0.38) next to the theme toggle: opens the
/// logs screen. The theme toggle stays at the far edge.
private var topBarButtons: some View {
    HStack(spacing: 4) {
        // (1.0.5-beta53 iOS, Android beta51) Only while Diagnostic logs
        // is on.
        if settings.diagnosticLogs {
            Button(action: { showLogs = true }) {
                Image(systemName: "ladybug.fill")
                    .font(.system(size: 18, weight: .medium))
                    .foregroundColor(Color("BrandBlue"))
                    .frame(width: 40, height: 40, alignment: .center)
                    .contentShape(Rectangle())
            }
            .buttonStyle(ScaleOnPressStyle(pressedScale: 0.85))
            .accessibility(label: Text(loc.tr("settings.logs")))
        }
        themeToggleButton
        // (Android beta51) the theme toggle sits a little in from the edge.
        Spacer().frame(width: 8)
    }
}

// MARK: - Theme toggle

private var isDarkMode: Bool {
    switch settings.appearance {
    case .dark:
        return true
    case .light:
        return false
    case .system:
        return colorScheme == .dark
    }
}

private var themeToggleButton: some View {
    Button(action: {
        let next: AppearanceChoice = isDarkMode ? .light : .dark
        settings.appearance = next
        ThemeManager.shared.appearance = next
    }) {
        Image(systemName: isDarkMode ? "sun.max.fill" : "moon.fill")
            .font(.system(size: 18, weight: .medium))
            .foregroundColor(Color("BrandBlue"))
            .frame(width: 40, height: 40, alignment: .center)
            .contentShape(Rectangle())
    }
    .buttonStyle(ScaleOnPressStyle(pressedScale: 0.85))
    .accessibility(label: Text(loc.tr(isDarkMode ? "home.cd_theme_to_light" : "home.cd_theme_to_dark")))
}

// MARK: - Brand header + status card

/// (1.0.5) The approved Unbar logo lockup — wordmark with "by Break
/// The Barriers" under it — the same "Logo" image as Splash and About
/// (light/dark variants in the asset). Hamed chose this (option B,
/// 2026-12-02) over the tagline beside a text title.
@ViewBuilder
private var brandHeader: some View {
    // (1.0.5-beta53 iOS) In the top bar like Android (UnbarLogo with
    // the tagline): the lockup's height fits the 44pt inline bar.
    // During the splash transition the header logo is a same-size
    // placeholder; the splash logo lands exactly here via matched
    // geometry, so the lockup is never drawn twice.
    if headerLogoVisible {
        let logo = Image("Logo")
            .resizable()
            .scaledToFit()
            .frame(height: 38)
            .accessibilityLabel(Text("Unbar"))
            .environment(\.layoutDirection, .leftToRight)
        if let splashLogoNamespace {
            logo.matchedGeometryEffect(id: "splashLogo",
                                       in: splashLogoNamespace)
        } else {
            logo
        }
    } else {
        Color.clear
            .frame(width: 38 * 2.32, height: 38)
            .accessibility(hidden: true)
    }
}

// MARK: - Home tutorial (1.0.53, item 45)
//
// The 16 Home topics, in one ungrouped section like the Servers
// tutorial. Text via loc.tr — keys tutorial.home.<topic>.title/body.

private var tutorialSection: some View {
    TutorialAccordion(titleKey: "guide.title", sections: [TutorialSection(topics: homeTutorialTopics)], asCard: true)
}

private var homeTutorialTopics: [TutorialTopic] {
    [
        // (1.0.5-beta53 iOS, Android beta48) First-time overview.
        TutorialTopic(titleKey: "tutorial.home.start.title",
                      bodyKey: "tutorial.home.start.body"),
        // (1.0.5) DNS-tunnel detectability: content is hidden, use is not.
        TutorialTopic(titleKey: "tutorial.home.detectability.title",
                      bodyKey: "tutorial.home.detectability.body"),
        TutorialTopic(titleKey: "tutorial.home.menu.title",
                      bodyKey: "tutorial.home.menu.body"),
        TutorialTopic(titleKey: "tutorial.home.status.title",
                      bodyKey: "tutorial.home.status.body"),
        // (1.0.5) Kill switch notice: blocked / not protected.
        TutorialTopic(titleKey: "tutorial.home.blocked.title",
                      bodyKey: "tutorial.home.blocked.body"),
        TutorialTopic(titleKey: "tutorial.home.server.title",
                      bodyKey: "tutorial.home.server.body"),
        TutorialTopic(titleKey: "tutorial.home.mode.title",
                      bodyKey: "tutorial.home.mode.body"),
        TutorialTopic(titleKey: "tutorial.home.download.title",
                      bodyKey: "tutorial.home.download.body"),
        TutorialTopic(titleKey: "tutorial.home.latency.title",
                      bodyKey: "tutorial.home.latency.body"),
        TutorialTopic(titleKey: "tutorial.home.quality.title",
                      bodyKey: "tutorial.home.quality.body"),
        TutorialTopic(titleKey: "tutorial.home.active.title",
                      bodyKey: "tutorial.home.active.body"),
        TutorialTopic(titleKey: "tutorial.home.scan.title",
                      bodyKey: "tutorial.home.scan.body"),
        TutorialTopic(titleKey: "tutorial.home.today.title",
                      bodyKey: "tutorial.home.today.body"),
        TutorialTopic(titleKey: "tutorial.home.session.title",
                      bodyKey: "tutorial.home.session.body"),
        TutorialTopic(titleKey: "tutorial.home.time.title",
                      bodyKey: "tutorial.home.time.body"),
        TutorialTopic(titleKey: "tutorial.home.streams.title",
                      bodyKey: "tutorial.home.streams.body"),
    ]
}

/// (1.0.5, H5) The tunnel is up but the extension's kill switch is
/// holding traffic while it reconnects (stats state "blocked").
private var trafficBlocked: Bool {
    vpn.isConnected && stats.tunnelState == "blocked"
}

/// (1.0.5, H5) The VPN went off after an error with the kill switch
/// off: traffic is going direct.
private var unprotectedAfterError: Bool {
    vpn.state == .disconnected && vpn.lastError != nil && !settings.killSwitch
}

/// (1.0.5, F1) Status tag, v4: shaped like the VPN mode key below —
/// a rounded rect (8pt corners), NOT a capsule — with solid brand
/// colours and white text (see DisplayStatus.pillColors). ~23pt tall
/// (12pt, 3x9 padding). Reads the single display-state source
/// (StatsStore.displayStatus) — never derived here.
private var statusPill: some View {
    let colors = stats.displayStatus.pillColors(isDark: isDarkMode)
    return Text(loc.tr(stats.displayStatus.labelKey))
        .font(.system(size: 12, weight: .semibold))
        .foregroundColor(colors.text)
        .lineLimit(1)
        .padding(.horizontal, 9)
        .padding(.vertical, 3)
        .background(RoundedRectangle(cornerRadius: 8).fill(colors.bg))
}

/// (1.0.5-beta53 iOS, ports Android beta22/48/52/53) The status card
/// stays on the surface colour in every state — the state is the
/// Connect / Disconnect word in the footer, not a coloured card. It
/// shows the server name on its own line, then (connected) the IP in
/// monospace with the country as a small two-letter pill (no flags
/// anywhere in the app). A failed connect tints the card pale orange
/// (orange 14% over the surface). The footer holds Connect /
/// Disconnect (orange) on the start side and the VPN / Proxy switch on
/// the end side. Every colour is read straight from the theme, so a
/// light/dark switch repaints the card, the footer and the switch on
/// the same frame as the rest of the app; only the error tint and the
/// switch fill animate their strength.
private var statusCard: some View {
    let blocked = trafficBlocked
    let connected = vpn.isConnected && !blocked
    let busy = vpn.isTransitioning
    let failed = vpn.state == .disconnected && vpn.lastError != nil
    let unprotected = unprotectedAfterError
    return VStack(alignment: .leading, spacing: 0) {
        VStack(alignment: .leading, spacing: 10) {
            VStack(alignment: .leading, spacing: 8) {
                if let server = settings.activeServer {
                    // (1.0.5, F1 v4) The tag sits on the PHYSICAL
                    // right in both languages, in the SAME row as the
                    // server name: after the name in LTR, before the
                    // name in RTL. An HStack lays its children out in
                    // layout-direction order, so the tag is placed
                    // before the name when the app is RTL (loc.isRTL
                    // is what the root layout direction is set from)
                    // and after it otherwise. The name truncates so a
                    // long name can never push the tag off the card;
                    // the tag is ~23pt tall (12pt, 3x9 padding), the
                    // same height as the name line, so the card size
                    // does not change. The country pill below stays
                    // as is.
                    HStack(alignment: .center, spacing: 8) {
                        if loc.isRTL {
                            statusPill
                        }
                        Text(server.name)
                            .font(.system(size: 14, weight: .bold))
                            .foregroundColor(Color("Ink"))
                            .lineLimit(1)
                            // The name MUST expand to fill the row
                            // (maxWidth .infinity): that is what pushes
                            // the tag to the far right edge. Without it
                            // the tag sits glued to the name (beta56 bug).
                            .frame(maxWidth: .infinity, alignment: .leading)
                        if !loc.isRTL {
                            statusPill
                        }
                    }
                    // (1.0.5, item 2) Display-only: the live IP wins;
                    // while Go has not resolved it yet, show this
                    // server's last-known IP instead of a blank row —
                    // the Android home card's connectedServerIp, which
                    // is seeded from ServerEntity.lastServerIp at
                    // connect and replaced by the live value after.
                    let displayIP = stats.serverIP.isEmpty
                        ? (server.lastServerIp ?? "") : stats.serverIP
                    if connected && !displayIP.isEmpty {
                        HStack(alignment: .center, spacing: 8) {
                            // IP stays left-to-right in Persian too.
                            Text(displayIP)
                                .font(.system(size: 14, design: .monospaced))
                                .foregroundColor(Color("Muted"))
                                .lineLimit(1)
                                .environment(\.layoutDirection, .leftToRight)
                            if stats.serverCountry.count == 2 {
                                Text(stats.serverCountry.uppercased())
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(Color("Muted"))
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 2)
                                    .background(Capsule().fill(Color("SurfaceVariant")))
                            }
                        }
                    }
                } else {
                    Text(loc.tr("home.no_server"))
                        .font(.system(size: 14, weight: .bold))
                        .foregroundColor(Color("Ink"))
                }
            }
            // (1.0.5) Kill switch hold: a steady orange line (never
            // red/green) while traffic is blocked and the extension
            // retries. Radius 10 = hero 30 - 20 card padding.
            if blocked {
                VStack(alignment: .leading, spacing: 2) {
                    HStack(alignment: .center, spacing: 8) {
                        Image(systemName: "lock.shield.fill")
                            .font(.system(size: 16))
                        Text(loc.tr("home.traffic_blocked"))
                            .font(.system(size: 14, weight: .semibold))
                    }
                    .foregroundColor(UnbarColors.orange)
                    Text(loc.tr("home.traffic_blocked_hint"))
                        .font(.system(size: 12))
                        .foregroundColor(Color("Muted"))
                        .fixedSize(horizontal: false, vertical: true)
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 8)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(
                    RoundedRectangle(cornerRadius: 10, style: .continuous)
                        .fill(UnbarColors.orange.opacity(0.14))
                )
            }
            // A failed connect: the error in orange under the server
            // (with the kill switch off, first say traffic is going
            // outside the tunnel).
            if failed, let error = vpn.lastError {
                VStack(alignment: .leading, spacing: 2) {
                    if unprotected {
                        Text(loc.tr("home.traffic_unprotected"))
                            .font(.system(size: 14, weight: .semibold))
                    }
                    Text(error)
                        .font(.system(size: 12))
                        .fixedSize(horizontal: false, vertical: true)
                }
                .foregroundColor(UnbarColors.orange)
            }
        }
        .padding(.horizontal, 20)
        .padding(.top, 20)
        Rectangle()
            .fill(Color("SurfaceVariant"))
            .frame(height: 1)
            .padding(.top, 10)
        HStack(alignment: .center) {
            Button(action: toggleConnection) {
                HStack(alignment: .center, spacing: 10) {
                    if busy {
                        ProgressViewPlaceholder(color: failed ? UIColor(named: "Ink") : UnbarColors.orangeUI)
                            .frame(width: 20, height: 20)
                        Text(vpn.state == .disconnecting ? loc.tr("home.disconnecting") : loc.tr("home.connecting"))
                    } else {
                        Image(systemName: "power")
                            .font(.system(size: 20, weight: .medium))
                        // Blocked is still a live session: the footer
                        // disconnects it.
                        Text(vpn.isConnected ? loc.tr("home.disconnect") : loc.tr("home.connect"))
                    }
                }
                .font(.system(size: 16, weight: .bold))
                .foregroundColor(failed ? Color("Ink") : UnbarColors.orange)
                .contentShape(Rectangle())
            }
            .buttonStyle(ScaleOnPressStyle())
            .disabled(settings.activeServer == nil && !vpn.isConnected && !busy)
            Spacer(minLength: 12)
            modeSwitch
        }
        .padding(.horizontal, 20)
        .padding(.vertical, 12)
    }
    .frame(maxWidth: .infinity, alignment: .leading)
    .background(
        ZStack {
            Color("Surface")
            UnbarColors.orange.opacity(0.14)
                .opacity(failed ? 1 : 0)
                .animation(.easeInOut(duration: 0.3), value: failed)
        }
    )
    .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.hero, style: .continuous))
}

/// (1.0.5-beta53 iOS, ports Android's status-card mode switcher,
/// 1.0.52 + beta14/18/48/52/53): a compact VPN | Proxy segmented
/// switch in the footer. The active segment is filled blue (VPN) or
/// orange (Proxy); the inactive one is plain text in the muted colour
/// in every state (beta53: it stays dark while connected) and is the
/// tap target. While connected the tap reconnects in the new mode;
/// while disconnected it only stores the mode for the next connect.
/// The whole switch — track and both segments — springs to 0.9 on
/// press (beta52). Only the fill's strength animates (200 ms), so a
/// light/dark switch repaints it at once. Radius 10 (8 + 2 inset).
private var modeSwitch: some View {
    HStack(spacing: 0) {
        modeSegment(label: loc.tr("home.mode_vpn"), mode: .vpn, activeColor: Color("BrandBlue"))
        modeSegment(label: loc.tr("home.mode_proxy"), mode: .socks, activeColor: UnbarColors.orange)
    }
    .padding(2)
    .background(
        RoundedRectangle(cornerRadius: 10, style: .continuous)
            .fill(Color("SurfaceVariant"))
    )
    .scaleEffect(modeSwitchPressed ? 0.9 : 1)
    .animation(.spring(response: 0.18, dampingFraction: 0.8), value: modeSwitchPressed)
    // The segments are Latin labels in a fixed order (VPN first).
    .environment(\.layoutDirection, .leftToRight)
}

private func modeSegment(label: String, mode: ConnectionMode, activeColor: Color) -> some View {
    let active = settings.connectionMode == mode
    // Dark theme: the VPN fill is the light blue (#6E9FDB), where white
    // text is too faint — dark navy on it, like Android.
    let activeText: Color = (mode == .vpn && colorScheme == .dark)
        ? Color(red: 0x0B / 255, green: 0x1E / 255, blue: 0x36 / 255)
        : .white
    return Button(action: {
        // The active segment is not a target: tapping it does nothing.
        guard !active else { return }
        vpn.switchMode(mode)
    }) {
        Text(label)
            .font(.system(size: 11, weight: .semibold))
            .lineLimit(1)
            .foregroundColor(active ? activeText : Color("Muted"))
            .padding(.horizontal, 7)
            .padding(.vertical, 3)
            .background(
                RoundedRectangle(cornerRadius: 8, style: .continuous)
                    .fill(activeColor)
                    .opacity(active ? 1 : 0)
                    .animation(.easeInOut(duration: 0.2), value: active)
            )
            .contentShape(Rectangle())
    }
    .buttonStyle(PressReportingStyle(pressed: $modeSwitchPressed))
}

/// "Streams: 12/256" while connected (max 0 = just the live count).
private var streamText: String {
    if stats.maxStreams > 0 {
        return "\(loc.tr("home.streams")) \(stats.activeStreams)/\(stats.maxStreams)"
    }
    return "\(loc.tr("home.streams")) \(stats.activeStreams)"
}

// MARK: - Stats

private var statsGrid: some View {
    VStack(spacing: 12) {
        HStack(spacing: 12) {
            StatCard(title: loc.tr("home.download"),
                     value: StatsStore.formatSpeed(stats.downSpeedBps),
                     icon: "arrow.down")
            StatCard(title: loc.tr("home.upload"),
                     value: StatsStore.formatSpeed(stats.upSpeedBps),
                     icon: "arrow.up")
        }
        HStack(spacing: 12) {
            StatCard(title: loc.tr("home.latency"),
                     value: vpn.isConnected ? StatsStore.formatLatency(stats.rttMs) : "—",
                     customIcon: .speed)
            qualityStatView
        }
        HStack(spacing: 12) {
            // (1.0.53, item 41): the LIVE traffic-spreading
            // count — Soar-verified + not-suspended paths,
            // uncapped. "—" while disconnected. The old
            // "below 16 → re-run Scan" signal is gone: dead
            // resolvers are replaced automatically.
            StatCard(title: loc.tr("home.healthy_resolvers"),
                     value: vpn.isConnected ? "\(stats.healthyResolverCount)" : "—",
                     customIcon: .dns)
            scanResolversCard
        }
        HStack(spacing: 12) {
            StatCard(title: loc.tr("home.data_today"),
                     value: StatsStore.formatBytes(stats.todayBytes),
                     customIcon: .dataUsage)
            StatCard(title: loc.tr("home.data_total"),
                     value: StatsStore.formatBytes(stats.upBytes + stats.downBytes),
                     customIcon: .storage)
        }
        HStack(spacing: 12) {
            // Connection time, matching Android (which shows it
            // instead of a monthly total on Home; the monthly total
            // is still in History). Ticks every second via the
            // 1s stats polling re-render while connected.
            StatCard(title: loc.tr("home.connection_time"),
                     value: connectionTimeValue,
                     customIcon: .timer)
            StatCard(title: loc.tr("home.streams"),
                     value: stats.maxStreams > 0
                         ? "\(stats.activeStreams)/\(stats.maxStreams)"
                         : "\(stats.activeStreams)",
                     customIcon: .swapHoriz)
        }
    }
}

/// Connection quality card: same card shell as StatCard, but the
/// value is the quality WORD (large, bold, orange) + the score
/// ("92 / 100"). No progress bar — the word + score are the whole
/// content. Compact inside (10pt vertical padding, 10pt gap) to fit
/// the shared 78pt height. Disconnected (or no live verified path
/// yet): "—".
private var qualityStatView: some View {
    VStack(alignment: .leading, spacing: 10) {
        HStack(alignment: .center, spacing: 6) {
            Image("ShieldCheck")
                .resizable()
                .scaledToFit()
                .frame(width: 16, height: 16)
            Text(loc.tr("home.connection_quality"))
                .font(.caption)
                .foregroundColor(.secondary)
        }
        if vpn.isConnected, let score = stats.qualityScore {
            // Five-segment quality bar (design 3): lit segments =
            // quality level (5 Excellent, 4 Good, 3 Fair, 2/1 Poor).
            // No word, no number — the bar alone shows the quality.
            HStack(spacing: 4) {
                let lit = qualityBars(for: score)
                ForEach(0..<5) { i in
                    RoundedRectangle(cornerRadius: 8)
                        .fill(i < lit ? Color("BrandOrange") : Color("Outline"))
                        .frame(maxWidth: .infinity)
                        .frame(height: 16)
                }
            }
        } else {
            Text("—")
                .font(.headline)
        }
    }
    .padding(.horizontal, 12)
    .padding(.vertical, 10)
    .frame(maxWidth: .infinity, alignment: .leading)
    .frame(height: statCardHeight)
    .background(Color("Surface"))
    .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
}

private func qualityBars(for score: Int) -> Int {
    switch score {
    case 80...: return 5
    case 60...: return 4
    case 40...: return 3
    case 20...: return 2
    default: return 1
    }
}

/// Scan-stage state for the Home card stepper, mirroring the
/// Settings stepper (1.0.36): stage 1 is DONE as soon as tested
/// reaches total, stage 2 is ACTIVE while stage 1 is done and
/// the scan still runs, stages 2 and 3 are DONE once the scan
/// completes. All PENDING before any scan.
private enum ScanStepState {
    case pending, active, done
}

/// Scan-resolvers shortcut card (1.0.53, item 39): same card
/// shell as StatCard. Top: magnifier icon + label + a small
/// orange "Scan" pill at the right (disabled/greyed while a
/// scan runs). Below: the horizontal 3-stage stepper (variant
/// C) — blue hollow circle = pending, orange spinning ring =
/// active, orange filled circle with a white check = done
/// (checks always sit inside the circle). NO text under the
/// bar — just the button and the stepper. Tapping Scan runs
/// the same testResolvers call the Settings button uses.
/// Compact inside to fit the shared 78pt height.
private var scanResolversCard: some View {
    let running = vpn.testScanRunning
    return VStack(alignment: .leading, spacing: 8) {
        HStack(alignment: .center, spacing: 6) {
            Image("MagnifierCheck")
                .resizable()
                .scaledToFit()
                .frame(width: 16, height: 16)
            // (1.0.5-beta53 iOS, Android beta48) The card reads
            // "Resolvers"; its Scan pill is the action.
            Text(loc.tr("home.resolvers_label"))
                .font(.caption)
                .foregroundColor(.secondary)
            Spacer()
            Button(action: { vpn.testResolvers() }) {
                Text(loc.tr("home.test_button"))
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(running ? .secondary : .white)
                    .padding(.horizontal, 10)
                    .padding(.vertical, 3)
                    .background(running ? Color("SurfaceVariant") : Color("BrandOrange"))
                    .cornerRadius(11)
            }
            .buttonStyle(ScaleOnPressStyle(tinted: true))
            .disabled(running)
            .buttonStyle(ScaleOnPressStyle())
        }
        HStack(alignment: .center, spacing: 0) {
            scanStepNode(scanStage1State)
            scanStepConnector
            scanStepNode(scanStage2State)
            scanStepConnector
            scanStepNode(scanStage3State)
        }
    }
    .padding(.horizontal, 12)
    .padding(.vertical, 10)
    .frame(maxWidth: .infinity, alignment: .leading)
    .frame(height: statCardHeight)
    .background(Color("Surface"))
    .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
}

/// True once a scan has completed (or the tunnel already has
/// verified paths) — the stepper then shows all 3 stages done.
private var scanCompleted: Bool {
    !vpn.testScanRunning && (vpn.scanTestedCount > 0
        || vpn.scanRespondingCount > 0
        || vpn.scanVerifiedCount > 0
        || stats.verifiedCount > 0)
}

private var scanStage1Done: Bool {
    scanCompleted || (vpn.scanTotalCount > 0 && vpn.scanTestedCount >= vpn.scanTotalCount)
}

private var scanStage1State: ScanStepState {
    if scanStage1Done { return .done }
    if vpn.testScanRunning { return .active }
    return .pending
}

private var scanStage2State: ScanStepState {
    if scanCompleted { return .done }
    if scanStage1Done && vpn.testScanRunning { return .active }
    return .pending
}

private var scanStage3State: ScanStepState {
    scanCompleted ? .done : .pending
}

private var scanStepConnector: some View {
    Rectangle()
        .fill(Color("Outline"))
        .frame(maxWidth: .infinity)
        .frame(height: 2)
}

private func scanStepNode(_ state: ScanStepState) -> some View {
    ZStack {
        switch state {
        case .done:
            ZStack {
                Circle()
                    .fill(Color("BrandOrange"))
                Image(systemName: "checkmark")
                    .font(.system(size: 11, weight: .bold))
                    .foregroundColor(.white)
            }
        case .active:
            // Orange spinning ring (the 20pt medium indicator,
            // scaled to the 18pt node).
            ActivityIndicator(color: UIColor(named: "BrandOrange"))
                .scaleEffect(0.9)
        case .pending:
            Circle()
                .strokeBorder(Color("BrandBlue"), lineWidth: 2)
        }
    }
    .frame(width: 18, height: 18)
}

/// Connection time (HH:MM:SS) since the current session started,
/// matching Android's ConnectionTimeStatCard. "—" when disconnected.
private var connectionTimeValue: String {
    guard vpn.isConnected,
          let start = ConnectionHistoryStore.shared.currentSessionStartedAt else {
        return "—"
    }
    return formatElapsed(Date().timeIntervalSince(start))
}

private func formatElapsed(_ seconds: TimeInterval) -> String {
    let total = max(0, Int(seconds))
    let h = total / 3600
    let m = (total % 3600) / 60
    let s = total % 60
    return String(format: "%02d:%02d:%02d", h, m, s)
}

// MARK: - Server row

/// (1.0.5-beta53 iOS, Android HomeScreen) Only with no server: a
/// secondary-container card, the "No server configured" line and an
/// outlined "+ Add server" button that opens Servers. 24pt outer
/// radius, 14pt padding.
private var noServerCard: some View {
    HStack(alignment: .center, spacing: 8) {
        Text(loc.tr("home.no_server_configured"))
            .font(.footnote)
            .foregroundColor(Color("Ink"))
            .fixedSize(horizontal: false, vertical: true)
            .frame(maxWidth: .infinity, alignment: .leading)
        Button(action: { router.selectedTab = 1 }) {
            HStack(spacing: 4) {
                Image(systemName: "plus")
                    .font(.system(size: 14, weight: .semibold))
                    .frame(width: 16, height: 16, alignment: .center)
                Text(loc.tr("home.add_server_cta"))
                    .font(.system(size: 14, weight: .medium))
            }
            .foregroundColor(Color("BrandBlue"))
            .padding(.horizontal, 16)
            .frame(height: 40)
            .overlay(Capsule().stroke(Color("Outline"), lineWidth: 1))
            .contentShape(Capsule())
        }
        .buttonStyle(ScaleOnPressStyle(tinted: true))
    }
    .padding(14)
    .background(Color("SecondaryContainer"))
    .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
}

private func toggleConnection() {
    // (1.0.5-beta53 iOS, like Android) Connected or still connecting:
    // the footer stops it. A pending mode-switch reconnect stands down.
    vpn.cancelModeSwitch()
    if vpn.isConnected || vpn.isTransitioning {
        vpn.disconnect()
        return
    }
    vpn.connect { errorKey in
        if let key = errorKey {
            self.errorKey = key
            self.showError = true
        }
    }
}

}

/// (1.0.5-beta53 iOS) Reports a button's pressed state into a
/// binding, so a group of buttons (the mode switch) can spring as one.
private struct PressReportingStyle: ButtonStyle {
    @Binding var pressed: Bool

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .onChange(of: configuration.isPressed) { isPressed in
                pressed = isPressed
            }
    }
}

/// The button shows a spinning activity indicator from UIKit instead of SwiftUI's ProgressView.
private struct ProgressViewPlaceholder: UIViewRepresentable {
    var color: UIColor?

    func makeUIView(context: Context) -> UIActivityIndicatorView {
        let view = UIActivityIndicatorView(style: .medium)
        view.color = color ?? .white
        view.startAnimating()
        return view
    }

    func updateUIView(_ uiView: UIActivityIndicatorView, context: Context) {
        uiView.color = color ?? .white
    }

}
