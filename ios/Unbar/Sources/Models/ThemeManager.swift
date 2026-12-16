// ThemeManager.swift — manual light/dark/system appearance.
//
// Unbar applies the choice through the key window's
// `overrideUserInterfaceStyle` (rather than `.preferredColorScheme`),
// so it applies app-wide. The manager is an ObservableObject;
// SceneDelegate and ContentView call `apply()` whenever the choice
// changes or the scene appears.

import UIKit
import Combine

public final class ThemeManager: ObservableObject {
    public static let shared = ThemeManager()

    @Published public var appearance: AppearanceChoice = .system {
        didSet { apply() }
    }

    private init() {}

    public var interfaceStyle: UIUserInterfaceStyle {
        switch appearance {
        case .system:
            return .unspecified
        case .light:
            return .light
        case .dark:
            return .dark
        }
    }

    /// Synchronous, for a window that is about to become visible:
    /// the forced Light/Dark choice must already be on the window
    /// before its first frame (the in-app splash), not one runloop
    /// turn later.
    public func apply(to window: UIWindow) {
        window.overrideUserInterfaceStyle = interfaceStyle
    }

    public func apply() {
        let style = interfaceStyle
        DispatchQueue.main.async {
            // connectedScenes (iOS 13+) instead of the deprecated
            // UIApplication.shared.windows.
            let windows = UIApplication.shared.connectedScenes
                .compactMap { $0 as? UIWindowScene }
                .flatMap { $0.windows }
            for window in windows {
                window.overrideUserInterfaceStyle = style
            }
        }
    }
}

// MARK: - Translucent top bar (1.0.5-beta53 iOS, ports Android beta51)

/// The navigation bar is translucent like Android's (and Telegram's):
/// the screens scroll behind it. Edge fade Model 3: the bar itself is
/// the surface colour at a flat 82%, then only a short 28pt smooth
/// tail below the bar fades from 82% to clear, ending just under the
/// logo/title instead of covering the first card (drawn as the bar's
/// shadow image, so it
/// adds nothing to its height). No blur, no hairline. Both images are
/// dynamic (light and dark variants in one image asset), so a
/// light/dark switch repaints the bar at once.
public enum UnbarTopBar {
    public static func apply() {
        let appearance = UINavigationBarAppearance()
        appearance.configureWithTransparentBackground()
        appearance.backgroundEffect = nil
        appearance.backgroundColor = .clear
        appearance.shadowColor = .clear
        appearance.backgroundImage = dynamicGradient(from: 0.82, to: 0.82, height: 96)
        appearance.backgroundImageContentMode = .scaleToFill
        appearance.shadowImage = dynamicGradient(from: 0.82, to: 0, height: 28)
        let bar = UINavigationBar.appearance()
        bar.standardAppearance = appearance
        bar.compactAppearance = appearance
        bar.scrollEdgeAppearance = appearance
    }

    /// A 1pt-wide vertical gradient of the Surface colour, `from` alpha
    /// at the top to `to` alpha at the bottom, with a light and a dark
    /// variant registered in one UIImageAsset.
    private static func dynamicGradient(from top: CGFloat, to bottom: CGFloat, height: CGFloat) -> UIImage {
        let asset = UIImageAsset()
        for style in [UIUserInterfaceStyle.light, .dark] {
            let traits = UITraitCollection(userInterfaceStyle: style)
            let base = (UIColor(named: "Surface") ?? .systemBackground).resolvedColor(with: traits)
            let image = gradientImage(color: base, top: top, bottom: bottom, height: height)
            asset.register(image, with: UITraitCollection(traitsFrom: [traits, UITraitCollection(displayScale: image.scale)]))
        }
        return asset.image(with: UITraitCollection.current).withRenderingMode(.alwaysOriginal)
    }

    private static func gradientImage(color: UIColor, top: CGFloat, bottom: CGFloat, height: CGFloat) -> UIImage {
        let size = CGSize(width: 1, height: height)
        let renderer = UIGraphicsImageRenderer(size: size)
        return renderer.image { context in
            // Smoothstep stops: zero slope at both ends, no seam.
            let fractions: [CGFloat] = [0, 0.25, 0.5, 0.75, 1]
            let colors = fractions.map { f -> CGColor in
                let smooth = f * f * (3 - 2 * f)
                return color.withAlphaComponent(top + (bottom - top) * smooth).cgColor
            } as CFArray
            guard let gradient = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: colors,
                                            locations: fractions) else { return }
            context.cgContext.drawLinearGradient(gradient, start: .zero, end: CGPoint(x: 0, y: height), options: [])
        }
    }
}
