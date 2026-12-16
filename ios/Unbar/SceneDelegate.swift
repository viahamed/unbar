// SceneDelegate.swift — hosts the SwiftUI root view and handles
// `unbar://add?c=...` config links.

import UIKit
import SwiftUI

public class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    public var window: UIWindow?

    public func scene(_ scene: UIScene,
                      willConnectTo session: UISceneSession,
                      options connectionOptions: UIScene.ConnectionOptions) {
        guard let windowScene = scene as? UIWindowScene else { return }
        let contentView = ContentView()
            .environmentObject(AppSettings.shared)
            .environmentObject(VPNManager.shared)
            .environmentObject(StatsStore.shared)
            .environmentObject(LocalizationManager.shared)
            .environmentObject(ThemeManager.shared)
            .environmentObject(TabRouter.shared)
        // (1.0.5-beta53 iOS) Translucent top bar, before any bar exists.
        UnbarTopBar.apply()
        let window = UIWindow(windowScene: windowScene)
        // Saved Light/Dark/System on the window BEFORE it is
        // visible, so the first (splash) frame is already in the
        // app theme even when it differs from the phone theme.
        // (The static LaunchScreen storyboard before this is drawn
        // by iOS from the phone appearance only; it cannot read
        // the in-app choice.)
        ThemeManager.shared.apply(to: window)
        window.rootViewController = UIHostingController(rootView: contentView)
        self.window = window
        window.makeKeyAndVisible()
        // Page background for List/Form screens (1.0.2 Cloud theme:
        // light #F2F6FB, dark #101722; rows on Surface, light #FFFFFF,
        // dark #18212E — Android's background/surface). iOS 14 has no
        // per-list SwiftUI background API, so the table colours are
        // set once here. ScrollView screens set it directly instead.
        // (iOS 16+ draws Form/List with a collection view, which keeps
        // the system grouped colours.)
        UITableView.appearance().backgroundColor = UIColor(named: "AppBackground") ?? UIColor.systemGroupedBackground
        UITableViewCell.appearance().backgroundColor = UIColor(named: "Surface") ?? UIColor.secondarySystemGroupedBackground
        for context in connectionOptions.urlContexts {
            openURL(context.url)
        }
    }

    public func scene(_ scene: UIScene, openURLContexts URLContexts: Set<UIOpenURLContext>) {
        for context in URLContexts {
            openURL(context.url)
        }
    }

    /// Handles an `unbar://add?c=...` link: parses the server and
    /// hands it to the UI for confirmation. (1.0.4, H1) Nothing is
    /// added or activated here — ContentView shows a confirmation
    /// dialog (name, zone, key fingerprint, resolver effect) first,
    /// and only adds the server, without activating it, if the user
    /// confirms. Staging it on AppSettings (rather than posting a
    /// notification) also survives a cold start from the link, when
    /// the view has not subscribed yet.
    private func openURL(_ url: URL) {
        guard url.scheme == ConfigCodec.scheme else { return }
        // (1.0.5-beta53 iOS) Home-screen widget links: unbar://open
        // only opens the app (the widget body, like Android's), and
        // unbar://toggle is the Connect / Disconnect button on iOS
        // 14-16 (iOS 17+ runs it in place with an App Intent).
        if url.host == "open" { return }
        if url.host == "toggle" {
            VPNManager.shared.toggleFromWidget {}
            return
        }
        guard let config = ConfigCodec.importConfig(from: url.absoluteString) else { return }
        AppSettings.shared.pendingImportResolvers = config.resolvers
        AppSettings.shared.pendingImport = config.server
    }
}
