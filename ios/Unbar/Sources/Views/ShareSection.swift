// ShareSection.swift — (1.0.5-beta53 iOS, ports Android SettingsScreen
// ShareSection + ShareProxyDialog) "Share connection" in Settings: share
// the Unbar connection with other devices on the phone's Personal Hotspot
// or Wi-Fi (SOCKS5 and HTTP on one port, default 8090). The proxy runs in
// the tunnel extension while Unbar is connected (ShareController).
//
// Same rows as Android, in the same order: the share switch; the status
// line; each LAN address (kind + ip:port) with a QR button; "Require
// username & password" with the no-password warning; username and
// password (password in clear on purpose: it is typed into other devices
// and is in the QR anyway; copy icon); the port. Username, password and
// port autosave 5 s after typing stops, like Android. With the password
// switch off the stored pair stays saved (Android keeps it too), so
// turning it back on needs no retyping.

import SwiftUI

struct ShareSection: View {
    @EnvironmentObject private var loc: LocalizationManager
    @EnvironmentObject private var vpn: VPNManager

    @State private var config = ShareConfig.load()
    @State private var state = ShareState.load()
    @State private var userText = ShareConfig.load().username
    @State private var passText = ShareKeychain.password()
    @State private var portText = "\(ShareConfig.load().port)"
    @State private var passCopied = false
    @State private var qrFor: ShareAddress?
    @State private var saveWork: DispatchWorkItem?
    @State private var portWork: DispatchWorkItem?
    @State private var timer = Timer.publish(every: 2, on: .main, in: .common).autoconnect()

    private var userOk: Bool { ShareCredentials.validUsername(userText) }
    private var passOk: Bool { ShareCredentials.validPassword(passText) }

    var body: some View {
        Section(header: Text(loc.tr("share.section"))) {
            TCPModeSwitchRow(label: loc.tr("share.enable"),
                             subtitle: loc.tr("share.enable_sub"),
                             isOn: enabledBinding)
            if config.enabled {
                Text(statusText)
                    .font(.footnote)
                    .foregroundColor(state.error != nil ? Color("BrandOrange") : .secondary)
                    .fixedSize(horizontal: false, vertical: true)
                if isRunning {
                    ForEach(state.addresses, id: \.ip) { a in
                        addressRow(a)
                    }
                }
                TCPModeSwitchRow(label: loc.tr("share.require_auth"),
                                 subtitle: loc.tr("share.require_auth_sub"),
                                 isOn: requireAuthBinding)
                if !config.requireAuth {
                    warningCard
                        .transition(.opacity)
                }
                if config.requireAuth {
                    credentialFields
                        .transition(.opacity)
                }
                VStack(alignment: .leading, spacing: 4) {
                    Text(loc.tr("share.port"))
                        .font(.footnote)
                        .foregroundColor(.secondary)
                    TextField("8090", text: portBinding, onEditingChanged: { editing in
                        if !editing { normalizePort() }
                    })
                    .keyboardType(.numberPad)
                }
            }
        }
        .onReceive(timer) { _ in
            state = ShareState.load()
        }
        .onAppear {
            config = ShareConfig.load()
            state = ShareState.load()
        }
        .sheet(item: $qrFor) { a in
            ShareProxySheet(config: config, password: passText, address: a)
                .environmentObject(loc)
        }
    }

    // MARK: - Status

    /// Android: the share runs only while the tunnel is connected, so
    /// "running" also needs the VPN up (a stale state file from a
    /// session that ended reads as not running).
    private var isRunning: Bool {
        return state.running && vpn.isConnected
    }

    private var statusText: String {
        if let e = state.error, vpn.isConnected {
            return loc.tr("share.error", e)
        }
        if !isRunning { return loc.tr("share.waiting_connect") }
        if state.addresses.isEmpty { return loc.tr("share.no_lan") }
        return loc.tr("share.running", state.clients)
    }

    private func addressRow(_ a: ShareAddress) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(loc.tr(a.kind.titleKey))
                    .font(.caption)
                    .foregroundColor(.secondary)
                Text("\u{200E}\(a.ip):\(config.port)")
                    .font(.system(.body, design: .monospaced))
            }
            Spacer()
            Button(action: { qrFor = a }) {
                Text(loc.tr("share.show_qr"))
                    .font(.system(size: 15))
                    .padding(.horizontal, 16)
                    .frame(height: 34, alignment: .center)
                    .foregroundColor(Color("BrandBlue"))
                    .overlay(Capsule().stroke(Color("BrandBlue"), lineWidth: 1))
                    .contentShape(Capsule())
            }
            .buttonStyle(ScaleOnPressStyle())
        }
    }

    private var warningCard: some View {
        HStack(spacing: 8) {
            Image(systemName: "exclamationmark.triangle")
                .font(.system(size: 18))
                .foregroundColor(Color("BrandOrange"))
                .frame(width: 20, height: 20, alignment: .center)
            Text(loc.tr("share.no_auth_warning"))
                .font(.footnote)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(RoundedRectangle(cornerRadius: 8, style: .continuous)
            .fill(Color("BrandOrange").opacity(0.12)))
    }

    private var credentialFields: some View {
        VStack(alignment: .leading, spacing: 8) {
            VStack(alignment: .leading, spacing: 4) {
                Text(loc.tr("share.username"))
                    .font(.footnote)
                    .foregroundColor(userOk ? .secondary : Color("BrandOrange"))
                TextField(loc.tr("share.username"), text: userBinding)
                    .autocapitalization(.none)
                    .disableAutocorrection(true)
                    .keyboardType(.asciiCapable)
                if !userOk {
                    Text(loc.tr("share.username_invalid"))
                        .font(.caption)
                        .foregroundColor(Color("BrandOrange"))
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
            VStack(alignment: .leading, spacing: 4) {
                Text(loc.tr("share.password"))
                    .font(.footnote)
                    .foregroundColor(passOk ? .secondary : Color("BrandOrange"))
                HStack {
                    TextField(loc.tr("share.password"), text: passBinding)
                        .autocapitalization(.none)
                        .disableAutocorrection(true)
                        .keyboardType(.asciiCapable)
                        .font(.system(.body, design: .monospaced))
                    Button(action: {
                        UIPasteboard.general.string = passText
                        passCopied = true
                    }) {
                        Image(systemName: "doc.on.doc")
                            .font(.system(size: 18))
                            .foregroundColor(passCopied ? Color("BrandBlue") : .secondary)
                            .frame(width: 32, height: 32, alignment: .center)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(ScaleOnPressStyle(pressedScale: 0.85))
                    .accessibility(label: Text(loc.tr("common.copy")))
                }
                if !passOk {
                    Text(loc.tr("share.password_invalid", ShareCredentials.minPassword))
                        .font(.caption)
                        .foregroundColor(Color("BrandOrange"))
                        .fixedSize(horizontal: false, vertical: true)
                }
            }
        }
    }

    // MARK: - Bindings

    private var enabledBinding: Binding<Bool> {
        Binding(get: { config.enabled }, set: { on in
            // Turning it on makes a password if there is none yet, so
            // the QR code always carries one (Android setShareEnabled).
            if on { ShareKeychain.ensurePassword(); passText = ShareKeychain.password() }
            withAnimation(.easeInOut(duration: 0.25)) { config.enabled = on }
            persist()
        })
    }

    private var requireAuthBinding: Binding<Bool> {
        Binding(get: { config.requireAuth }, set: { on in
            withAnimation(.easeInOut(duration: 0.25)) { config.requireAuth = on }
            persist()
        })
    }

    private var userBinding: Binding<String> {
        Binding(get: { userText }, set: { v in
            userText = String(v.trimmingCharacters(in: .whitespaces).prefix(ShareCredentials.maxLen))
            scheduleCredentialSave()
        })
    }

    private var passBinding: Binding<String> {
        Binding(get: { passText }, set: { v in
            passText = String(v.filter { !$0.isWhitespace }.prefix(ShareCredentials.maxLen))
            passCopied = false
            scheduleCredentialSave()
        })
    }

    private var portBinding: Binding<String> {
        Binding(get: { portText }, set: { v in
            portText = String(v.filter { $0.isNumber }.prefix(5))
            portWork?.cancel()
            let work = DispatchWorkItem { savePort() }
            portWork = work
            DispatchQueue.main.asyncAfter(deadline: .now() + 5, execute: work)
        })
    }

    // MARK: - Saving (5 s after typing stops, like Android)

    private func scheduleCredentialSave() {
        saveWork?.cancel()
        let work = DispatchWorkItem {
            // An invalid value is never stored: the proxy keeps the
            // last good pair.
            guard userOk, passOk else { return }
            let storedPass = ShareKeychain.password()
            guard userText != config.username || passText != storedPass else { return }
            if ShareKeychain.setPassword(passText) {
                config.username = userText
                persist()
            }
        }
        saveWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + 5, execute: work)
    }

    private func savePort() {
        guard let p = Int(portText) else { return }
        let port = min(65535, max(1024, p))
        if port != config.port {
            config.port = port
            persist()
        }
    }

    private func normalizePort() {
        let port = Int(portText).map { min(65535, max(1024, $0)) } ?? config.port
        if "\(port)" != portText { portText = "\(port)" }
        savePort()
    }

    private func persist() {
        config.save()
        // Apply at once in the extension (it re-reads every 5 s anyway).
        if vpn.isConnected {
            vpn.sendNetTestMessage(ShareMessage.apply) { _ in }
        }
    }
}

extension ShareAddress: Identifiable {
    public var id: String { return ip }
}

/// (Android ShareProxyDialog) Connect another device: a QR for Telegram
/// (its own proxy link), one for SOCKS5 apps (socks5:// URI, which
/// v2rayNG, NekoBox and Shadowrocket import), and the plain settings to
/// type by hand.
struct ShareProxySheet: View {
    @EnvironmentObject private var loc: LocalizationManager
    @Environment(\.presentationMode) private var presentationMode
    let config: ShareConfig
    let password: String
    let address: ShareAddress
    @State private var tab = 0
    @State private var copied = false

    private var content: String? {
        switch tab {
        case 0:
            return ShareLinks.telegram(ip: address.ip, port: config.port, requireAuth: config.requireAuth,
                                       username: config.username, password: password)
        case 1:
            return ShareLinks.socks(ip: address.ip, port: config.port, requireAuth: config.requireAuth,
                                    username: config.username, password: password)
        default:
            return nil
        }
    }

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(spacing: 12) {
                    HStack(spacing: 8) {
                        chip(loc.tr("share.qr_telegram"), 0)
                        chip(loc.tr("share.qr_socks"), 1)
                        chip(loc.tr("share.qr_manual"), 2)
                    }
                    if let content = content {
                        // 210pt white box, 10pt padding, 8pt corners
                        // (Android InnerPanelRadius), QR 190pt.
                        Image(uiImage: QRCodeView.makeImage(from: content) ?? UIImage())
                            .interpolation(.none)
                            .resizable()
                            .scaledToFit()
                            .frame(width: 190, height: 190)
                            .padding(10)
                            .background(Color.white)
                            .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                            .accessibility(label: Text(loc.tr("share.qr_title")))
                        Text(content)
                            .font(.system(.caption, design: .monospaced))
                            .foregroundColor(.secondary)
                            .lineLimit(3)
                            .multilineTextAlignment(.center)
                            .padding(.horizontal)
                        Button(action: {
                            UIPasteboard.general.string = content
                            copied = true
                        }) {
                            Text(copied ? "✓ " + loc.tr("common.copy") : loc.tr("common.copy"))
                                .padding(.horizontal, 24)
                                .frame(height: 40)
                                .background(Capsule().fill(Color("BrandBlue")))
                                .foregroundColor(.white)
                        }
                        .buttonStyle(ScaleOnPressStyle())
                    } else {
                        VStack(alignment: .leading, spacing: 6) {
                            manualLine(loc.tr("share.manual_type"), "SOCKS5 / HTTP")
                            manualLine(loc.tr("share.manual_server"), address.ip)
                            manualLine(loc.tr("share.port"), "\(config.port)")
                            if config.requireAuth {
                                manualLine(loc.tr("share.username"), config.username)
                                manualLine(loc.tr("share.password"), password)
                            }
                            Text(loc.tr("share.manual_note"))
                                .font(.caption)
                                .foregroundColor(.secondary)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                        .padding(.horizontal)
                    }
                }
                .padding(.top, 24)
            }
            .navigationBarTitle(loc.tr("share.qr_title"), displayMode: .inline)
            .navigationBarItems(trailing: Button(loc.tr("common.close")) {
                presentationMode.wrappedValue.dismiss()
            })
        }
        .environment(\.layoutDirection, loc.isRTL ? .rightToLeft : .leftToRight)
    }

    private func chip(_ title: String, _ index: Int) -> some View {
        let selected = tab == index
        return Button(action: { tab = index; copied = false }) {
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

    private func manualLine(_ label: String, _ value: String) -> some View {
        HStack {
            Text(label).foregroundColor(.secondary)
            Spacer()
            Text("\u{200E}" + value).font(.system(.body, design: .monospaced))
        }
    }
}
