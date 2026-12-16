// Components.swift — small reusable pieces for the Model B dashboard.

import SwiftUI

/// (1.0.2) Nested corner radius rule, app-wide (mirrors Android
/// ui/theme/Theme.kt): inner radius = outer radius - padding.
/// Top-level cards are 24pt with 16pt padding, so panels, list boxes,
/// text fields and inner cards inside them are 8pt. The capsule menu
/// is 16pt with a 5pt inset, so its selected pill is 11pt. Fully
/// round pills and badges that do not hug a container corner keep
/// their own shape.
public enum UnbarRadius {
    /// Top-level cards (Home stat cards, server / subscription cards,
    /// About rows, the Add button).
    public static let outer: CGFloat = 24
    /// Panels, list boxes, text fields and inner cards inside a
    /// top-level card (24 - 16 padding).
    public static let inner: CGFloat = 8
    /// The Home status (hero) card, 30 like Android's: its VPN/Proxy
    /// switch (radius 10) sits 20 from the corner (1.0.5-beta53 iOS).
    public static let hero: CGFloat = 30
    /// Floating capsule menu and its selected pill (16 - 5 inset).
    public static let capsule: CGFloat = 16
    public static let capsulePill: CGFloat = 11
    /// Standard padding inside a top-level card.
    public static let cardPadding: CGFloat = 16
}

/// (1.0.5-beta53 iOS) Fixed brand colours that do not change with the
/// theme, like Android's UnbarOrange (#F7853A): the status-card footer,
/// the Proxy segment and the solid subscription badge.
public enum UnbarColors {
    public static let orange = Color(red: 0xF7 / 255, green: 0x85 / 255, blue: 0x3A / 255)
    public static let orangeUI = UIColor(red: 0xF7 / 255, green: 0x85 / 255, blue: 0x3A / 255, alpha: 1)
}

/// (1.0.5-beta53 iOS, Android beta48 splitStatValue) Splits a Home stat
/// value into its number and unit: "1.2 KB/s" -> ("1.2", "KB/s"),
/// "412 ms" -> ("412", "ms"), "39/128" -> ("39", "/128"). A value with
/// no unit ("01:42:07", "—", a count) comes back whole.
public func splitStatValue(_ raw: String) -> (number: String, unit: String) {
    let v = raw.replacingOccurrences(of: "\u{200E}", with: "").trimmingCharacters(in: .whitespaces)
    if let space = v.lastIndex(of: " "), space > v.startIndex {
        return (String(v[..<space]), String(v[v.index(after: space)...]))
    }
    if let slash = v.firstIndex(of: "/"), slash > v.startIndex,
       v[..<slash].allSatisfy({ $0.isNumber }) {
        return (String(v[..<slash]), String(v[slash...]))
    }
    return (v, "")
}

/// Shared fixed height for every Home stat card — the simple
/// cards' natural height — so all rows stay even. The richer
/// Quality and Test cards tighten their inner spacing to fit it.
public let statCardHeight: CGFloat = 78

/// One live-stat card (speed up/down, latency, data usage).
/// `icon` is an SF Symbol name; `customIcon` is a two-tone custom
/// icon (StatIcons.swift) — when set it replaces the SF Symbol.
public struct StatCard: View {
    public var title: String
    public var value: String
    public var icon: String
    public var customIcon: StatIconKind?

    public init(title: String, value: String, icon: String) {
        self.title = title
        self.value = value
        self.icon = icon
        self.customIcon = nil
    }

    public init(title: String, value: String, customIcon: StatIconKind) {
        self.title = title
        self.value = value
        self.icon = ""
        self.customIcon = customIcon
    }

    public var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .center, spacing: 6) {
                if let customIcon = customIcon {
                    StatIconView(kind: customIcon, size: 14)
                } else {
                    Image(systemName: icon)
                        .font(.system(size: 14))
                        .foregroundColor(Color("BrandBlue"))
                }
                Text(title)
                    .font(.caption)
                    .foregroundColor(.secondary)
            }
            // (1.0.5-beta53 iOS, Android beta48) Style B: the number
            // large and bold, its unit small and grey beside it, so the
            // eye lands on the value. LRM keeps "12 ms" in that order
            // in Persian.
            statValueText
                .lineLimit(1)
                .minimumScaleFactor(0.6)
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .frame(height: statCardHeight)
        .background(Color("Surface"))
        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
    }
}

extension StatCard {
    fileprivate var statValueText: Text {
        let parts = splitStatValue(value)
        let number = Text("\u{200E}" + parts.number)
            .font(.system(size: 22, weight: .bold))
        guard !parts.unit.isEmpty else { return number }
        return number + Text(" " + parts.unit)
            .font(.system(size: 12, weight: .medium))
            .foregroundColor(Color("Muted").opacity(0.7))
    }
}

/// A labelled row used in forms where a plain Text label is not enough.
public struct NoteText: View {
    public var text: String

    public init(_ text: String) {
        self.text = text
    }

    public var body: some View {
        Text(text)
            .font(.footnote)
            .foregroundColor(.secondary)
            .fixedSize(horizontal: false, vertical: true)
    }
}

/// The app's switch (1.0.5-beta53 iOS, ports Android's UnbarSwitch,
/// "switch model 2 blue", beta13/14/48): a 46x28 pill, a FIXED 21pt
/// white thumb in both states (it never shrinks), inset 2pt, sliding
/// on a stiff no-bounce spring. ON = brand-blue track and border; OFF
/// = neutral grey track (#E3E7EA) with a grey border (#C9D2DA), grey by
/// design — in the dark theme the dark greys #2B3646 / #465469, so an
/// OFF switch never looks white on the dark surface. Only the on/off
/// change animates: a light/dark switch repaints on the same frame
/// as the rest of the app. The whole switch springs to 0.95 on press.
/// Used for every switch in the app — never the system Toggle.
public struct TCPModeSwitch: View {
    @Binding public var isOn: Bool
    @Environment(\.colorScheme) private var colorScheme

    public init(isOn: Binding<Bool>) {
        self._isOn = isOn
    }

    private static let offTrack = Color(red: 0xE3 / 255, green: 0xE7 / 255, blue: 0xEA / 255)
    private static let offBorder = Color(red: 0xC9 / 255, green: 0xD2 / 255, blue: 0xDA / 255)
    private static let offTrackDark = Color(red: 0x2B / 255, green: 0x36 / 255, blue: 0x46 / 255)
    private static let offBorderDark = Color(red: 0x46 / 255, green: 0x54 / 255, blue: 0x69 / 255)

    public var body: some View {
        let dark = colorScheme == .dark
        let track = isOn ? Color("BrandBlue") : (dark ? Self.offTrackDark : Self.offTrack)
        let border = isOn ? Color("BrandBlue") : (dark ? Self.offBorderDark : Self.offBorder)
        return Button(action: { isOn.toggle() }) {
            ZStack(alignment: .leading) {
                Capsule()
                    .fill(track)
                    .overlay(Capsule().strokeBorder(border, lineWidth: 1.5))
                    .animation(.easeInOut(duration: 0.2), value: isOn)
                Circle()
                    .fill(Color.white)
                    .frame(width: 21, height: 21)
                    .shadow(color: Color.black.opacity(0.18), radius: 1, x: 0, y: 1)
                    // Off at x = 2, on at 46 - 2 - 21 = 23.
                    .offset(x: isOn ? 23 : 2)
                    .animation(.spring(response: 0.16, dampingFraction: 1), value: isOn)
            }
            .frame(width: 46, height: 28)
            // LTR geometry in Persian too: on is always knob-right,
            // like the system switch.
            .environment(\.layoutDirection, .leftToRight)
        }
        .buttonStyle(ScaleOnPressStyle())
        .accessibility(label: Text(isOn ? "On" : "Off"))
    }
}

/// (1.0.5-beta53 iOS, ports Android's scaleOnPress/pressScale): the
/// pressed element shrinks and springs back — no colour change, no
/// dimming. 0.95 by default; small controls use a smaller scale.
public struct ScaleOnPressStyle: ButtonStyle {
    public var pressedScale: CGFloat = 0.95
    /// (1.0.5-beta53 iOS) Keep the accent tint a default (or
    /// borderless) button gives its label, for text buttons in Form
    /// rows that now scale instead of flashing the row (Android's
    /// no-ripple PlainClickable + pressScale).
    public var tinted: Bool = false

    public init(pressedScale: CGFloat = 0.95, tinted: Bool = false) {
        self.pressedScale = pressedScale
        self.tinted = tinted
    }

    public func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .foregroundColor(tinted ? Color("AccentColor") : nil)
            .scaleEffect(configuration.isPressed ? pressedScale : 1)
            .animation(.spring(response: 0.18, dampingFraction: 0.8), value: configuration.isPressed)
    }
}

/// A full settings row: label on the left, the app's switch on the
/// right. The switch itself carries the state; the row never uses the
/// system Toggle.
public struct TCPModeSwitchRow: View {
    public var label: String
    /// Optional one-line explanation under the label (Android
    /// SwitchRow's subtitle), muted and small.
    public var subtitle: String?
    @Binding public var isOn: Bool

    public init(label: String, subtitle: String? = nil, isOn: Binding<Bool>) {
        self.label = label
        self.subtitle = subtitle
        self._isOn = isOn
    }

    public var body: some View {
        HStack(alignment: .center) {
            if let subtitle = subtitle {
                VStack(alignment: .leading, spacing: 2) {
                    Text(label)
                    Text(subtitle)
                        .font(.footnote)
                        .foregroundColor(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }
            } else {
                Text(label)
            }
            Spacer()
            TCPModeSwitch(isOn: $isOn)
        }
    }
}

// MARK: - Android Button / OutlinedButton (1.0.5-beta53 iOS)

/// Approved compact filled button (1.0.6): content-fit width,
/// 32pt visual height, 13pt semibold, 10pt horizontal padding,
/// 16pt radius, centred in a 48pt touch target. Wrap in a
/// Button with ScaleOnPressStyle.
public struct FilledPillLabel: View {
    public var title: String
    public init(_ title: String) { self.title = title }
    public var body: some View {
        Text(title)
            .font(.system(size: 13, weight: .semibold))
            .lineLimit(1)
            .foregroundColor(.white)
            .padding(.horizontal, 10)
            .frame(height: 32, alignment: .center)
            .background(RoundedRectangle(cornerRadius: 16, style: .continuous)
                .fill(Color("BrandBlue")))
            .frame(height: 48, alignment: .center)
            .contentShape(Rectangle())
    }
}

/// Approved compact outlined button (1.0.6): same metrics as
/// FilledPillLabel, brand-blue outline and text.
public struct OutlinedPillLabel: View {
    public var title: String
    public var systemImage: String?
    public init(_ title: String, systemImage: String? = nil) {
        self.title = title
        self.systemImage = systemImage
    }
    public var body: some View {
        HStack(spacing: 4) {
            if let name = systemImage {
                Image(systemName: name)
                    .font(.system(size: 13, weight: .semibold))
            }
            Text(title)
                .font(.system(size: 13, weight: .semibold))
                .lineLimit(1)
                .minimumScaleFactor(0.8)
        }
        .foregroundColor(Color("BrandBlue"))
        .padding(.horizontal, 10)
        .frame(height: 32, alignment: .center)
        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous)
            .stroke(Color("BrandBlue"), lineWidth: 1))
        .frame(height: 48, alignment: .center)
        .contentShape(Rectangle())
    }
}

// MARK: - Share sheet (Android Intent.ACTION_SEND chooser)

/// Opens the iOS share sheet for plain text from the top-most screen,
/// like Android's createChooser(ACTION_SEND). Presented from UIKit so it
/// also works from inside a sheet; on iPad it pops over the screen centre.
public enum ShareSheet {
    public static func share(text: String) {
        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
        guard let window = scenes.flatMap({ $0.windows }).first(where: { $0.isKeyWindow })
                ?? scenes.first?.windows.first,
              var top = window.rootViewController else { return }
        while let presented = top.presentedViewController { top = presented }
        let activity = UIActivityViewController(activityItems: [text], applicationActivities: nil)
        if let popover = activity.popoverPresentationController {
            popover.sourceView = top.view
            popover.sourceRect = CGRect(x: top.view.bounds.midX, y: top.view.bounds.midY, width: 0, height: 0)
            popover.permittedArrowDirections = []
        }
        top.present(activity, animated: true)
    }
}
