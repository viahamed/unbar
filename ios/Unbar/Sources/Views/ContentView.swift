// ContentView.swift — the root view: floating capsule navigation (Home, Servers, Settings, About) with RTL layout when Persian is active.
//
// On launch an in-app splash shows first: the static Unbar logo, centred, with a small spinning circle below it, for at least 2000ms from the moment it first appears (matching Android). The system LaunchScreen.storyboard still shows before this.

import SwiftUI

public struct ContentView: View {
    @EnvironmentObject private var settings: AppSettings
    @EnvironmentObject private var loc: LocalizationManager
    @EnvironmentObject private var router: TabRouter

@State private var pendingServer: Server?
@State private var pendingResolvers: [String] = []
@State private var showImportConfirm = false
/// (Android import_error_title dialog) An import rejected at confirm
/// time, e.g. the server is already there.
@State private var importError: String?
@State private var showSplash = true
@Namespace private var splashLogoNamespace
@Environment(\.accessibilityReduceMotion) private var reduceMotion
@State private var didAutoUpdate = false

public init() {}

public var body: some View {
    ZStack {
        ZStack(alignment: .bottom) {
            Group {
                switch router.selectedTab {
                case 1:
                    ServersView()
                case 2:
                    SettingsView()
                case 3:
                    NavigationView {
                        AboutView()
                    }
                default:
                    HomeView(splashLogoNamespace: splashLogoNamespace,
                             headerLogoVisible: !showSplash)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .navigationViewStyle(StackNavigationViewStyle())
            .accentColor(Color("AccentColor"))

            // Edge fade, bottom edge: app background at a flat 82%
            // through the home-indicator area, with a 96pt smoothstep
            // tail above it (zero slope at both ends, so no seam
            // line where the fade starts). Drawn below
            // the capsule, draw only: it takes no touches. The top
            // edge is the navigation bar itself (flat 82% plus its
            // 96pt shadow tail, see UnbarTopBar), so no second layer
            // is added here.
            SystemBarFade()

            FloatingCapsuleMenu(selectedTab: $router.selectedTab,
                                isExpanded: $router.capsuleExpanded,
                                loc: loc)
                .padding(.bottom, 16)
        }
        .environment(\.layoutDirection,
                     loc.isRTL ? .rightToLeft : .leftToRight)

        if showSplash {
            SplashView(appearance: settings.appearance,
                       logoNamespace: splashLogoNamespace,
                       reduceMotion: reduceMotion) {
                // Model 2: logo shrinks/moves to the Home header
                // while the splash background fades, revealing Home.
                withAnimation(reduceMotion
                              ? .easeOut(duration: 0.18)
                              : .timingCurve(0.2, 0, 0, 1, duration: 0.55)) {
                    showSplash = false
                }
            }
        }
    }
    .onAppear {
        if !didAutoUpdate {
            didAutoUpdate = true
            SubscriptionStore.shared.refreshAllSubscriptionsIfNeeded()
        }
    }
    .onReceive(settings.$appearance) { appearance in
        ThemeManager.shared.appearance = appearance
    }
    .onReceive(settings.$pendingImport) { server in
        // @Published replays its current value on subscribe, so a
        // link that opened the app cold still shows its dialog once
        // this view appears. The server is NOT added here — only the
        // confirmation dialog is shown (1.0.4, H1).
        if let server = server {
            pendingServer = server
            pendingResolvers = settings.pendingImportResolvers
            importError = nil
            showImportConfirm = true
        }
    }
    .alert(isPresented: $showImportConfirm) {
        // (Android 1.0.4 H1 dialog) Confirm BEFORE adding: server,
        // zone, SHA-256 key fingerprint, the resolver effect, and that
        // it is not activated. Or, after a rejected confirm, the reason
        // (Couldn't add server).
        if let error = importError {
            return Alert(title: Text(loc.tr("servers.import_error_title")),
                         message: Text(error),
                         dismissButton: .default(Text(loc.tr("common.close"))) {
                             importError = nil
                         })
        }
        let server = pendingServer
        let lines = [
            loc.tr("servers.import_confirm_server", server?.name ?? ""),
            loc.tr("servers.import_confirm_zone", server?.zone ?? ""),
            loc.tr("servers.import_confirm_key_fingerprint", server?.keyFingerprint ?? ""),
            loc.tr(pendingResolvers.isEmpty ? "servers.import_confirm_resolvers_unchanged"
                                            : "servers.import_confirm_resolvers_change"),
            loc.tr("servers.import_confirm_not_activated"),
        ]
        return Alert(
            title: Text(loc.tr("servers.import_confirm_title")),
            message: Text(lines.joined(separator: "\n\n")),
            primaryButton: .default(Text(loc.tr("servers.import_confirm_add"))) {
                confirmImport()
            },
            secondaryButton: .cancel(Text(loc.tr("common.cancel"))) {
                discardImport()
            })
    }
    }

    /// Adds the pending link import, without activating it — unless
    /// the same server (zone + key) is already there, in which case
    /// nothing is added and the active server is left alone.
    private func confirmImport() {
        guard let server = pendingServer else { return }
        let resolvers = pendingResolvers
        pendingServer = nil
        pendingResolvers = []
        settings.pendingImport = nil
        settings.pendingImportResolvers = []
        // (Android confirmPendingImport) The duplicate check runs again
        // here — the list may have changed since the dialog opened.
        if let error = ServerValidation.validateEntry(servers: settings.servers, excludeId: nil,
                                                      zone: server.zone, publicKeyB64: server.serverKeyB64) {
            DispatchQueue.main.asyncAfter(deadline: .now() + 0.4) {
                importError = error
                showImportConfirm = true
            }
            return
        }
        // Never auto-activated: the user connects to it themselves.
        settings.addServer(server, activate: false)
        // The link's resolvers become the Custom list ONLY when it
        // carries some; otherwise the resolver settings stay as they are.
        if !resolvers.isEmpty {
            settings.customResolvers = resolvers.joined(separator: ", ")
            settings.resolverMode = .custom
        }
        SharedLog.append("Imported server \(server.zone)", level: .info, tag: "Import")
    }

    /// Drops the pending link import without adding anything.
    private func discardImport() {
        pendingServer = nil
        pendingResolvers = []
        settings.pendingImport = nil
        settings.pendingImportResolvers = []
    }
}

/// Edge fade behind the bottom system area, as on Android: a 96pt
/// smoothstep tail from clear (top) to 82%, then a flat 82% through
/// the bottom safe area (home indicator) to the screen edge. The
/// smoothstep slope is zero at both ends, so no seam line shows.
/// The capsule is drawn after this view, so it stays at its own 92%
/// over the fade. AppBackground is a dynamic colour, so it follows
/// the light/dark theme at once.
private struct SystemBarFade: View {
    private let tailHeight: CGFloat = 96
    private let barAlpha: Double = 0.82

    var body: some View {
        GeometryReader { geo in
            let safeBottom = geo.safeAreaInsets.bottom
            let totalHeight = tailHeight + safeBottom
            VStack(spacing: 0) {
                Spacer(minLength: 0)
                LinearGradient(gradient: Gradient(stops: fadeStops(totalHeight: totalHeight)),
                               startPoint: .top, endPoint: .bottom)
                .frame(height: totalHeight)
            }
            .edgesIgnoringSafeArea(.bottom)
        }
        .allowsHitTesting(false)
        .accessibility(hidden: true)
    }

    private func fadeStops(totalHeight: CGFloat) -> [Gradient.Stop] {
        let tailFraction = totalHeight > 0 ? tailHeight / totalHeight : 1
        func smooth(_ f: CGFloat) -> CGFloat { f * f * (3 - 2 * f) }
        var stops: [Gradient.Stop] = [0, 0.25, 0.5, 0.75, 1].map { f in
            .init(color: Color("AppBackground").opacity(barAlpha * Double(smooth(f))),
                  location: tailFraction * f)
        }
        stops.append(.init(color: Color("AppBackground").opacity(barAlpha), location: 1))
        return stops
    }
}

// Capsule menu icon: white hamburger (3 lines; middle line shorter +
// shifted left), turning into an X when expanded — the approved
// Model C icon. (1.0.6) Original behaviour restored: tapping the
// menu opens it and it stays open across item picks and screen
// changes; only the X at the physical right of the items closes it.
private struct CapsuleMenuIcon: View {
    var expanded: Bool

    var body: some View {
        ZStack {
            if expanded {
                Path { path in
                    path.move(to: CGPoint(x: 5.6, y: 5.6))
                    path.addLine(to: CGPoint(x: 22.4, y: 22.4))
                    path.move(to: CGPoint(x: 22.4, y: 5.6))
                    path.addLine(to: CGPoint(x: 5.6, y: 22.4))
                }
                .stroke(Color.white,
                        style: StrokeStyle(lineWidth: 2.6, lineCap: .round))
                .frame(width: 28, height: 28)
            } else {
                VStack(spacing: 4) {
                    RoundedRectangle(cornerRadius: 1.5)
                        .fill(Color.white)
                        .frame(width: 22, height: 2.5)
                    RoundedRectangle(cornerRadius: 1.5)
                        .fill(Color.white)
                        .frame(width: 15, height: 2.5)
                        .offset(x: -3.5)
                    RoundedRectangle(cornerRadius: 1.5)
                        .fill(Color.white)
                        .frame(width: 22, height: 2.5)
                }
                .frame(width: 28, height: 28)
            }
        }
    }
}

private struct FloatingCapsuleMenu: View {
    @Binding var selectedTab: Int
    @Binding var isExpanded: Bool
    @ObservedObject var loc: LocalizationManager

    private let items: [(tag: Int, titleKey: String, icon: String)] = [
        (0, "tab.home", "house.fill"),
        (1, "tab.servers", "server.rack"),
        (2, "tab.settings", "gearshape.fill"),
        (3, "settings.about", "info.circle.fill")
    ]

    // (1.0.2) Cloud theme: the capsule colour follows the theme
    // (CapsuleBlue: light #173A6B, dark #212C3C), like Android's
    // UnbarCapsuleBlue.
    private let capsuleBlue = Color("CapsuleBlue")

    // (1.0.6) Original behaviour restored, with the current shape,
    // height and transparency unchanged: open is 260pt wide
    // (slightly narrower) and 56pt tall at 92% opacity, closed is
    // still 56 x 56. The X close button sits at the physical right
    // of the items (4pt inset + four equal 53pt items + 44pt X).
    // In Persian the
    // item order stays right-to-left (Home nearest the X); in
    // English it is left-to-right. The row itself is laid out LTR
    // so the X is on the physical right in both languages.
    private let openWidth: CGFloat = 260
    private let height: CGFloat = 56
    private let itemsInset: CGFloat = 4

    var body: some View {
        let orderedItems = loc.isRTL ? Array(items.reversed()) : items
        HStack(spacing: 0) {
            if isExpanded {
                HStack(spacing: 0) {
                    ForEach(orderedItems, id: \.tag) { item in
                        Button(action: {
                            selectedTab = item.tag
                        }) {
                            CapsuleMenuItem(icon: item.icon,
                                            title: loc.tr(item.titleKey),
                                            selected: selectedTab == item.tag)
                                .frame(width: 53, height: height, alignment: .center)
                                .contentShape(Rectangle())
                        }
                        .buttonStyle(PlainButtonStyle())
                    }
                }
                .padding(.leading, itemsInset)
                .transition(.opacity)
            }
            Button(action: {
                withAnimation(.easeInOut(duration: 0.22)) {
                    isExpanded.toggle()
                }
            }) {
                CapsuleMenuIcon(expanded: isExpanded)
                    .frame(width: isExpanded ? 44 : height, height: height, alignment: .center)
                    .contentShape(Rectangle())
            }
            .buttonStyle(PlainButtonStyle())
            .accessibilityLabel(loc.tr(isExpanded ? "menu.close" : "menu.open"))
        }
        .environment(\.layoutDirection, .leftToRight)
        .frame(width: isExpanded ? openWidth : height, height: height)
        // (1.0.5-beta53 iOS, Android beta51/53): slightly see-through
        // (92% opaque), so the screen shows behind it; no shadow (a
        // shadow darkens through a see-through fill).
        .background(capsuleBlue.opacity(0.92))
        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.capsule, style: .continuous))
    }
}

/// One capsule menu item. Every item, selected or not, has the
/// same fixed 53x46pt square — a 22pt icon, a 2pt gap and one 14pt
/// label line (12pt text) centred in it — so
/// the icons sit on one line, the block (46pt) is centred in the
/// 56pt capsule with 5pt above and below, and nothing moves when the
/// selection moves. The selected item's pill is orange with an 11pt
/// radius (16pt capsule - 5pt inset).
private struct CapsuleMenuItem: View {
    var icon: String
    var title: String
    var selected: Bool

    var body: some View {
        VStack(alignment: .center, spacing: 2) {
            Image(systemName: icon)
                .resizable()
                .scaledToFit()
                .frame(width: 22, height: 22, alignment: .center)
            Text(title)
                .font(.system(size: 12, weight: .regular))
                .lineLimit(1)
                .minimumScaleFactor(0.75)
                // One 14pt line box, text centred in it.
                .frame(height: 14, alignment: .center)
        }
        .foregroundColor(.white)
        .frame(width: 53, height: 46, alignment: .center)
        .background(
            RoundedRectangle(cornerRadius: UnbarRadius.capsulePill, style: .continuous)
                .fill(selected ? Color("BrandOrange") : Color.clear)
        )
    }
}

/// The launch splash: the Unbar logo, static and centred (it never rotates), with a small loading circle spinning below it. Stays visible for at least 2000ms measured from the first drawn frame: the timer starts in onAppear, which fires when the splash is first presented for drawing.
private struct SplashView: View {
    var appearance: AppearanceChoice
    var logoNamespace: Namespace.ID
    var reduceMotion: Bool
    var onDone: () -> Void
    @Environment(\.colorScheme) private var colorScheme

    /// Forced Light/Dark wins over the phone theme; System
    /// follows it. Explicit colours (not only the dynamic asset)
    /// so the splash is correct on its very first frame.
    private var isDark: Bool {
        switch appearance {
        case .light: return false
        case .dark: return true
        case .system: return colorScheme == .dark
        }
    }

var body: some View {
    ZStack {
        // (1.0.2) Cloud theme splash background (light #F6F9FD,
        // dark #101722), like Android's UnbarLightSplashBg.
        (isDark ? Color(red: 0.063, green: 0.090, blue: 0.133)
                : Color(red: 0.965, green: 0.976, blue: 0.992))
            .edgesIgnoringSafeArea(.all)
            .transition(.opacity)
        VStack(spacing: 28) {
            // Brand kit wordmark S1 + tagline: wide and transparent,
            // sized by width.
            Image("Logo")
                .resizable()
                .scaledToFit()
                .frame(width: 220)
                .matchedGeometryEffect(id: "splashLogo",
                                       in: logoNamespace,
                                       isSource: !reduceMotion)
                .transition(.opacity)
            ActivityIndicator()
                .transition(.opacity)
        }
    }
    .onAppear {
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.0) {
            onDone()
        }
    }
}

}
