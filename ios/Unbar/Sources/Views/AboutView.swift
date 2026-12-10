// AboutView.swift — (1.0.3) About redesign, the user-approved final
// mockup ("F"), matching Android's AboutScreen:
//
//  1. Hero card — 1.0.5: "C2" layout, see heroCard. Was: blue hero card (UnbarRadius.hero = 24, like the Home status
//     card): Unbar logo tile (1.0.5) | thin divider | Break The Barriers tile
//     (white tile in light; #101722 tile with the dark BTB logo variant
//     in dark — asset-catalog appearances), the "Unbar" wordmark (all
//     white, logo letterforms), "by Break The Barriers", the tagline, and two
//     chips: "App v<CFBundleShortVersionString>" (read at runtime) and
//     "Soar core v0.2.6".
//  2. Links card: Website, Telegram channel, Source code — icon tile +
//     title + subtitle + chevron, with dividers.
//  3. Donation card, collapsed by default (tutorial-accordion style):
//     orange heart + bold title + muted chevron; expanded: the note,
//     then USDT · BEP20 and TON in full, monospace, in 8pt inner boxes
//     with a neutral square copy button. Only the heart is orange.
//
// Nested radius: 24 outer / 16 padding / 8 inner; capsule pills 11.
// The old license line ("about.license") and the Soar / btb.onl rows
// are no longer shown here.

import SwiftUI

public struct AboutView: View {
    @EnvironmentObject private var loc: LocalizationManager
    @State private var donationExpanded = false
    @State private var copiedToast = false

    private let websiteURL = "https://unbar.cc"
    private let telegramURL = "https://t.me/Unbarapp"
    private let sourceURL = "https://github.com/viahamed/unbar"
    private let usdtAddress = "0x46f872b46BFa471607ad0F0042bdFFCB2B9c702b"
    private let tonAddress = "UQBdKaKX61k56IaJMbjTTMvXd7fskpbJnzGUPlQAyZT6RJn5"

    public init() {}

    public var body: some View {
        ZStack(alignment: .bottom) {
            ScrollView {
                VStack(spacing: 14) {
                    heroCard
                    linksCard
                    donationCard
                    Spacer(minLength: 96)
                }
                .padding(.horizontal, 16)
                .padding(.top, 16)
            }
            if copiedToast {
                Text(loc.tr("common.copied"))
                    .font(.subheadline.weight(.semibold))
                    .foregroundColor(.white)
                    .padding(.horizontal, 16)
                    .padding(.vertical, 8)
                    .background(Color.black.opacity(0.75))
                    .clipShape(Capsule())
                    .padding(.bottom, 110)
                    .transition(.opacity)
            }
        }
        // Page background (Cloud: light #F2F6FB, dark #101722).
        .background(Color("AppBackground").edgesIgnoringSafeArea(.all))
        .navigationBarTitle(loc.tr("about.title"), displayMode: .inline)
    }

    // MARK: Hero

    // (1.0.5) Hero "C2" (approved 2026-12-02), matching Android: the
    // approved logo lockup ("Logo": wordmark + "by Break The Barriers")
    // on the card surface with the BTB mark at the trailing end, the
    // tagline in a blue band, then a three-column facts strip
    // (app version / Soar core / license). Replaces the two logo tiles,
    // the white wordmark, the "by" line and the chips.
    private var heroCard: some View {
        VStack(spacing: 0) {
            // Logo row keeps LTR order in RTL too (Unbar first, then BTB).
            // (1.0.5-beta53 iOS, Android beta48) "Divider" layout: a
            // smaller lockup (54pt), a thin 1 x 76pt vertical rule with
            // 18pt either side, then a larger BTB mark (76pt light, 66pt
            // on its white tile in dark) — both about 76pt tall.
            HStack(spacing: 0) {
                Image("Logo")
                    .resizable()
                    .scaledToFit()
                    .frame(height: 54)
                    .accessibility(label: Text("Unbar"))
                Spacer(minLength: 0)
                Rectangle()
                    .fill(Color("Outline"))
                    .frame(width: 1, height: 76)
                    .padding(.horizontal, 18)
                HeroBTBMark()
            }
            .environment(\.layoutDirection, .leftToRight)
            .padding(.horizontal, 20)
            .padding(.vertical, 16)
            // (Android AboutScreen) The hero lines, then the tagline
            // under them, smaller and lighter (#CFE0F0).
            VStack(alignment: .leading, spacing: 12) {
                Text(loc.tr("about.line2"))
                    .font(.system(size: 15, weight: .medium))
                    .lineSpacing(4)
                    .foregroundColor(.white)
                Text(loc.tr("about.line3"))
                    .font(.system(size: 13))
                    .lineSpacing(3)
                    .foregroundColor(Color(red: 0xCF / 255, green: 0xE0 / 255, blue: 0xF0 / 255))
            }
            .multilineTextAlignment(.leading)
            .frame(maxWidth: .infinity, alignment: .leading)
            .fixedSize(horizontal: false, vertical: true)
            .padding(.horizontal, 20)
            .padding(.vertical, 16)
            .background(Color("HeroBlue"))
            HStack(spacing: 0) {
                heroStat(appVersion(), loc.tr("about.stat_app"))
                Rectangle().fill(Color("Outline")).frame(width: 1)
                heroStat("v0.2.6", loc.tr("about.stat_core"))
                Rectangle().fill(Color("Outline")).frame(width: 1)
                heroStat("GPL-3.0", loc.tr("about.stat_license"))
            }
            .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity)
        .background(Color("Surface"))
        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.hero, style: .continuous))
    }

    private func heroStat(_ value: String, _ label: String) -> some View {
        VStack(spacing: 2) {
            // Version strings are Latin: LRI…PDI keeps them LTR.
            Text("\u{2066}\(value)\u{2069}")
                .font(.system(size: 15, weight: .bold))
                .foregroundColor(Color("Ink"))
            Text(label)
                .font(.system(size: 11.5))
                .foregroundColor(Color("Muted"))
        }
        .multilineTextAlignment(.center)
        .frame(maxWidth: .infinity)
        .padding(.vertical, 12)
        .padding(.horizontal, 6)
    }

    // MARK: Links

    private var linksCard: some View {
        VStack(spacing: 0) {
            Button(action: { openURL(websiteURL) }) {
                AboutLinkRow(icon: Image(systemName: "globe"),
                             title: loc.tr("about.link_website"),
                             detail: "unbar.cc")
            }
            .buttonStyle(ScaleOnPressStyle())
            Rectangle().fill(Color("Outline")).frame(height: 1).padding(.vertical, 10)
            Button(action: { openURL(telegramURL) }) {
                AboutLinkRow(icon: Image(systemName: "paperplane.fill"),
                             title: loc.tr("about.link_telegram"),
                             detail: "@Unbarapp")
            }
            .buttonStyle(ScaleOnPressStyle())
            Rectangle().fill(Color("Outline")).frame(height: 1).padding(.vertical, 10)
            Button(action: { openURL(sourceURL) }) {
                AboutLinkRow(icon: Image(systemName: "chevron.left.slash.chevron.right"),
                             title: loc.tr("about.source"),
                             detail: "github.com/viahamed/unbar")
            }
            .buttonStyle(ScaleOnPressStyle())
        }
        .padding(UnbarRadius.cardPadding)
        .background(Color("Surface"))
        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
    }

    // MARK: Donation

    private var donationCard: some View {
        VStack(alignment: .leading, spacing: 0) {
            Button(action: {
                withAnimation(.easeInOut(duration: 0.2)) { donationExpanded.toggle() }
            }) {
                HStack(alignment: .center, spacing: 8) {
                    Image(systemName: "heart.fill")
                        .font(.system(size: 20))
                        .foregroundColor(Color("BrandOrange"))
                    Text(loc.tr("about.donate_title"))
                        .font(.system(size: 15, weight: .bold))
                        .foregroundColor(Color("Ink"))
                    Spacer()
                    Image(systemName: donationExpanded ? "chevron.up" : "chevron.down")
                        .font(.system(size: 16, weight: .semibold))
                        .foregroundColor(Color("Muted"))
                }
                .contentShape(Rectangle())
            }
            .buttonStyle(ScaleOnPressStyle())
            if donationExpanded {
                Text(loc.tr("about.donate_text"))
                    .font(.system(size: 13))
                    .lineSpacing(3)
                    .foregroundColor(Color("Muted"))
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, 12)
                donationAddress(label: loc.tr("about.donate_usdt"), address: usdtAddress)
                donationAddress(label: loc.tr("about.donate_ton"), address: tonAddress)
            }
        }
        .padding(UnbarRadius.cardPadding)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color("Surface"))
        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.outer, style: .continuous))
    }

    private func donationAddress(label: String, address: String) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label)
                .font(.system(size: 12, weight: .bold))
                .foregroundColor(Color("Muted"))
            // Address + copy button stay LTR in Persian too.
            HStack(alignment: .center, spacing: 8) {
                Text(address)
                    .font(.system(size: 12, design: .monospaced))
                    .foregroundColor(Color("Ink"))
                    .lineSpacing(3)
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 10)
                    .background(Color("SurfaceVariant"))
                    .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.inner, style: .continuous))
                Button(action: { copy(address) }) {
                    Image(systemName: "doc.on.doc")
                        .font(.system(size: 15))
                        .foregroundColor(Color("Ink"))
                        .frame(width: 44, height: 44)
                        .background(Color("SurfaceVariant"))
                        .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.inner, style: .continuous))
                }
                .buttonStyle(ScaleOnPressStyle())
                .accessibility(label: Text(loc.tr("common.copy")))
            }
            .environment(\.layoutDirection, .leftToRight)
        }
        .padding(.top, 12)
    }

    private func copy(_ address: String) {
        UIPasteboard.general.string = address
        withAnimation { copiedToast = true }
        DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) {
            withAnimation { copiedToast = false }
        }
    }

    private func openURL(_ string: String) {
        if let url = URL(string: string) {
            UIApplication.shared.open(url, options: [:], completionHandler: nil)
        }
    }

    private func appVersion() -> String {
        return Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "1.0"
    }
}

/// The Break The Barriers mark: plain on the light surface; in dark,
/// the light (blue/orange) variant on a white 8pt tile, since the mark
/// is faint on the dark surface.
private struct HeroBTBMark: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        if colorScheme == .dark {
            Image("ChannelLogo")
                .resizable()
                .scaledToFit()
                .frame(height: 66)
                .environment(\.colorScheme, .light)
                .padding(.horizontal, 7)
                .padding(.vertical, 5)
                .background(Color.white)
                .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.inner, style: .continuous))
                .accessibility(label: Text("Break The Barriers"))
        } else {
            Image("ChannelLogo")
                .resizable()
                .scaledToFit()
                .frame(height: 76)
                .accessibility(label: Text("Break The Barriers"))
        }
    }
}

private struct AboutLinkRow: View {
    var icon: Image
    var title: String
    var detail: String
    @Environment(\.layoutDirection) private var layoutDirection

    var body: some View {
        HStack(alignment: .center, spacing: 10) {
            icon
                .font(.system(size: 17, weight: .semibold))
                .foregroundColor(Color("BrandBlue"))
                .frame(width: 36, height: 36)
                .background(Color("SurfaceVariant"))
                .clipShape(RoundedRectangle(cornerRadius: UnbarRadius.inner, style: .continuous))
            VStack(alignment: .leading, spacing: 2) {
                Text(title)
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(Color("Ink"))
                // Handles/URLs are Latin: wrapped in LRI…PDI so they
                // read LTR, start-aligned in the screen's direction.
                Text("\u{2066}\(detail)\u{2069}")
                    .font(.system(size: 12))
                    .foregroundColor(Color("Muted"))
            }
            Spacer()
            Image(systemName: layoutDirection == .rightToLeft ? "chevron.left" : "chevron.right")
                .font(.system(size: 13, weight: .semibold))
                .foregroundColor(Color("Muted"))
        }
        .contentShape(Rectangle())
    }
}
