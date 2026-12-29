import Foundation
import Shared
import SwiftUI
import UIKit

/// Settings pushed from the Files toolbar gear. Foundry ledger rows on the warm graphite
/// ground: server session, appearance override, local cache controls and app version.
struct SettingsView: View {
    @ObservedObject var viewModel: AppViewModel
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL
    @State private var showingDisconnectConfirm = false
    @State private var showingClearCacheConfirm = false

    private var isRegular: Bool { horizontalSizeClass == .regular }
    private var rowInset: CGFloat { isRegular ? FoundryMetrics.tabletGutter : FoundryMetrics.gutter }

    var body: some View {
        VStack(spacing: 0) {
            settingsHeader
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    serverSection
                    appearanceSection
                    storageSection
                    aboutSection
                }
                .frame(maxWidth: FoundryMetrics.ledgerMaxWidth)
                .frame(maxWidth: .infinity)
                .padding(.bottom, 28)
            }
        }
        .background(Color.foundryGround.ignoresSafeArea())
        .toolbar(.hidden, for: .navigationBar)
        .task {
            viewModel.refreshAccount()
            await viewModel.refreshCacheUsage()
            await viewModel.refreshServerHealth()
        }
    }

    // MARK: - Header (same chevron back button as Files inside a folder)

    private var settingsHeader: some View {
        HStack(spacing: 6) {
            Button {
                dismiss()
            } label: {
                Image(systemName: "chevron.left")
                    .font(.system(size: 18, weight: .semibold))
                    .foregroundStyle(Color.foundryAccent)
                    .frame(width: 44, height: 44)
                    .background(
                        RoundedRectangle(cornerRadius: 13, style: .continuous)
                            .fill(Color.foundryAccentTint)
                    )
                    .contentShape(RoundedRectangle(cornerRadius: 13, style: .continuous))
            }
            .buttonStyle(
                FoundryPressStyle(
                    pressedBackground: Color.foundryAccentTint.opacity(0.75),
                    cornerRadius: 13
                )
            )
            .accessibilityLabel("Back")

            Text("Settings")
                .font(FoundryType.display(40, weight: .semibold, relativeTo: .largeTitle, maxScale: 1.12))
                .foregroundStyle(Color.foundryInk)
                .lineLimit(1)
                .minimumScaleFactor(0.75)
                .accessibilityAddTraits(.isHeader)

            Spacer(minLength: 8)
        }
        .padding(.leading, rowInset)
        .padding(.trailing, rowInset)
        .padding(.top, isRegular ? 4 : 0)
        .padding(.bottom, 2)
    }

    // MARK: - Server

    private var serverSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            sectionHeader("Server")
            serverURLRow
            serverHealthRow
            serverVersionRow
            if let update = viewModel.serverUpdate, update.isAvailable {
                serverUpdateRow(update)
            }
            if let account = viewModel.account {
                accountRow(account)
            }
            repositoryRow
            disconnectRow
        }
    }

    private var serverURLRow: some View {
        let url = viewModel.serverURL
        let displayURL = url.isEmpty ? "Not connected" : url
        return staticRow {
            HStack(alignment: .center, spacing: 12) {
                iconPlate("server.rack")
                VStack(alignment: .leading, spacing: 3) {
                    Text("Server URL")
                        .font(.callout.weight(.semibold))
                        .foregroundStyle(Color.foundryInk)
                    Text(displayURL)
                        .font(FoundryType.mono(11.5, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(2)
                        .truncationMode(.middle)
                        .fixedSize(horizontal: false, vertical: true)
                        .textSelection(.enabled)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .accessibilityElement(children: .combine)
                .accessibilityLabel("Server URL, \(displayURL)")
                if !url.isEmpty {
                    Button {
                        UIPasteboard.general.string = url
                        viewModel.postNotice("Server URL copied")
                    } label: {
                        Image(systemName: "doc.on.doc")
                            .font(.system(size: 15, weight: .medium))
                            .foregroundStyle(Color.foundryInkSecondary)
                            .frame(width: 44, height: 44)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(FoundryPressStyle(pressedBackground: .foundrySurface, cornerRadius: 22))
                    .accessibilityLabel("Copy server URL")
                }
            }
        }
    }

    private var serverHealthRow: some View {
        let loading = viewModel.serverHealthLoading
        let healthy = viewModel.serverHealth?.status.lowercased() == "ok"
        let foreground: Color = loading
            ? .foundryInkSecondary
            : (healthy ? .foundryOk : .foundryDanger)
        let background: Color = loading
            ? .foundrySurfaceRaised
            : (healthy ? .foundryOkTint : .foundryDangerTint)
        let icon: String = loading
            ? "waveform.path.ecg"
            : (healthy ? "checkmark.circle" : "exclamationmark.triangle")
        let value = serverHealthText
        return staticRow {
            HStack(alignment: .center, spacing: 12) {
                iconPlate(icon, foreground: foreground, background: background)
                VStack(alignment: .leading, spacing: 3) {
                    Text("Server health")
                        .font(.callout.weight(.semibold))
                        .foregroundStyle(Color.foundryInk)
                    Text(value)
                        .font(FoundryType.mono(11.5, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(2)
                        .truncationMode(.middle)
                        .fixedSize(horizontal: false, vertical: true)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Server health, \(value)")
    }

    private var serverHealthText: String {
        if viewModel.serverHealthLoading { return "Checking…" }
        if let error = viewModel.serverHealthError {
            let trimmed = error.trimmingCharacters(in: .whitespacesAndNewlines)
            return trimmed.isEmpty ? "Unavailable" : "Unavailable · \(trimmed)"
        }
        if let health = viewModel.serverHealth {
            return ServerHealthWording.shared.summary(status: health.status, db: health.db)
        }
        return "Checking…"
    }

    private var serverVersionRow: some View {
        let value = serverVersionText
        return staticRow {
            HStack(alignment: .center, spacing: 12) {
                iconPlate("info.circle")
                VStack(alignment: .leading, spacing: 3) {
                    Text("Server version")
                        .font(.callout.weight(.semibold))
                        .foregroundStyle(Color.foundryInk)
                    Text(value)
                        .font(FoundryType.mono(11.5, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(2)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Server version, \(value)")
    }

    private var serverVersionText: String {
        if viewModel.serverHealthLoading { return "Checking…" }
        if viewModel.serverHealthError != nil { return "Unavailable" }
        if let health = viewModel.serverHealth {
            return ServerHealthWording.shared.version(version: health.version)
        }
        return "Checking…"
    }

    private func serverUpdateRow(_ update: ServerUpdate) -> some View {
        tappableRow(action: {
            if let url = URL(string: update.releaseUrl) {
                openURL(url)
            }
        }) {
            HStack(alignment: .center, spacing: 12) {
                iconPlate(
                    "arrow.down.circle",
                    foreground: .foundryAccent,
                    background: .foundryAccentTint
                )
                VStack(alignment: .leading, spacing: 3) {
                    Text("Server update available")
                        .font(.callout.weight(.semibold))
                        .foregroundStyle(Color.foundryAccent)
                    Text("\(update.label) · View release")
                        .font(FoundryType.mono(11.5, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                Image(systemName: "arrow.up.right")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(Color.foundryInkSecondary)
                    .accessibilityHidden(true)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Server update available, \(update.label), view release")
    }

    private var repositoryRow: some View {
        tappableRow(action: {
            if let url = URL(string: "https://github.com/cvbutani/RustyDrive") {
                openURL(url)
            }
        }) {
            HStack(alignment: .center, spacing: 12) {
                iconPlate("book")
                VStack(alignment: .leading, spacing: 3) {
                    Text("Server repository")
                        .font(.callout.weight(.semibold))
                        .foregroundStyle(Color.foundryInk)
                    Text("github.com/cvbutani/RustyDrive")
                        .font(FoundryType.mono(11.5, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(2)
                        .truncationMode(.middle)
                        .multilineTextAlignment(.leading)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                Image(systemName: "arrow.up.right")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(Color.foundryInkSecondary)
                    .accessibilityHidden(true)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Server repository, github.com/cvbutani/RustyDrive")
    }

    private func accountRow(_ account: Account) -> some View {
        staticRow {
            HStack(alignment: .center, spacing: 12) {
                iconPlate("person.crop.circle")
                VStack(alignment: .leading, spacing: 3) {
                    Text("Signed in as")
                        .font(.callout.weight(.semibold))
                        .foregroundStyle(Color.foundryInk)
                    Text("\(account.username) · \(account.role)")
                        .font(FoundryType.mono(11.5, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(2)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .accessibilityElement(children: .combine)
    }

    private var disconnectRow: some View {
        tappableRow(action: { showingDisconnectConfirm = true }) {
            HStack(alignment: .center, spacing: 12) {
                iconPlate(
                    "rectangle.portrait.and.arrow.right",
                    foreground: .foundryDanger,
                    background: .foundryDangerTint
                )
                VStack(alignment: .leading, spacing: 3) {
                    Text("Disconnect server")
                        .font(.callout.weight(.semibold))
                        .foregroundStyle(Color.foundryDanger)
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)
                    Text("Remove the stored token and clear offline data")
                        .font(FoundryType.mono(11.5, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Disconnect server, remove the stored token and clear offline data")
        .alert("Disconnect server?", isPresented: $showingDisconnectConfirm) {
            Button("Disconnect", role: .destructive) {
                viewModel.disconnect()
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("The stored token will be removed from this device. Cached listings, temporary files, transfer history and pending transfers will be cleared. Downloaded files stay on this device, and files on the server are not changed.")
        }
    }

    // MARK: - Appearance

    private var appearanceSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            sectionHeader("Appearance")
            appearanceRow(
                .system,
                title: "System",
                detail: "Follow the device appearance",
                systemImage: "circle.lefthalf.filled"
            )
            appearanceRow(
                .light,
                title: "Light",
                detail: "Bone and graphite",
                systemImage: "sun.max"
            )
            appearanceRow(
                .dark,
                title: "Dark",
                detail: "Night shift",
                systemImage: "moon"
            )
        }
    }

    private func appearanceRow(
        _ mode: ThemeMode,
        title: String,
        detail: String,
        systemImage: String
    ) -> some View {
        let selected = viewModel.themeMode == mode
        return tappableRow(action: { viewModel.setThemeMode(mode) }) {
            HStack(alignment: .center, spacing: 12) {
                iconPlate(
                    systemImage,
                    foreground: selected ? Color.foundryAccent : Color.foundryInkSecondary,
                    background: selected ? Color.foundryAccentTint : Color.foundrySurfaceRaised
                )
                VStack(alignment: .leading, spacing: 3) {
                    Text(title)
                        .font(.callout.weight(selected ? .semibold : .medium))
                        .foregroundStyle(Color.foundryInk)
                    Text(detail)
                        .font(FoundryType.mono(11.5, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                if selected {
                    Image(systemName: "checkmark")
                        .font(.system(size: 14, weight: .semibold))
                        .foregroundStyle(Color.foundryAccent)
                        .accessibilityHidden(true)
                }
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(title), \(detail)")
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }

    // MARK: - Storage

    private var storageSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            sectionHeader("Storage")
            cacheSizeRow
            clearCacheRow
        }
    }

    private var cacheItemText: String {
        guard let usage = viewModel.cacheUsage else { return "Measuring…" }
        let count = Int(max(0, usage.cachedItems))
        return count == 1 ? "1 cached item" : "\(count) cached items"
    }

    private var cacheSizeRow: some View {
        let measuring = viewModel.cacheUsage == nil
        let sizeText = viewModel.cacheUsage.map { formatBytes($0.bytes) } ?? "Measuring…"
        let itemText = cacheItemText
        return staticRow {
            HStack(alignment: .center, spacing: 12) {
                iconPlate("internaldrive")
                VStack(alignment: .leading, spacing: 3) {
                    Text("Cache size")
                        .font(.callout.weight(.semibold))
                        .foregroundStyle(Color.foundryInk)
                    Text(itemText)
                        .font(FoundryType.mono(11.5, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(2)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                Text(sizeText)
                    .font(FoundryType.mono(12, weight: .medium, relativeTo: .footnote))
                    .foregroundStyle(measuring ? Color.foundryInkSecondary : Color.foundryInk)
                    .lineLimit(1)
                    .monospacedDigit()
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Cache size, \(sizeText), \(itemText)")
    }

    private var clearCacheRow: some View {
        let clearing = viewModel.clearingCache
        let usage = viewModel.cacheUsage
        let nothingToClear = usage?.isEmpty ?? false
        let unavailable = clearing || usage == nil || nothingToClear
        let opacity: Double = clearing ? 0.6 : (unavailable ? 0.55 : 1)
        let label: String = {
            if clearing { return "Clearing cache" }
            if usage == nil { return "Clear cache, measuring cache" }
            if nothingToClear { return "Clear cache, nothing to clear" }
            return "Clear cache, cached items, temporary files and finished transfers"
        }()
        return tappableRow(action: { showingClearCacheConfirm = true }) {
            HStack(alignment: .center, spacing: 12) {
                iconPlate("trash")
                VStack(alignment: .leading, spacing: 3) {
                    Text("Clear cache")
                        .font(.callout.weight(.semibold))
                        .foregroundStyle(Color.foundryInk)
                    Text("Cached items, temporary files and finished transfers")
                        .font(FoundryType.mono(11.5, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                if clearing {
                    ProgressView()
                        .controlSize(.small)
                        .tint(Color.foundryAccent)
                        .accessibilityHidden(true)
                }
            }
        }
        .disabled(unavailable)
        .opacity(opacity)
        .accessibilityElement(children: .combine)
        .accessibilityLabel(label)
        .alert("Clear cache?", isPresented: $showingClearCacheConfirm) {
            Button("Clear cache") {
                Task { await viewModel.clearCache() }
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text(clearCacheMessage)
        }
    }

    private var clearCacheMessage: String {
        guard let usage = viewModel.cacheUsage else {
            return "Cached items, temporary files and finished transfer history will be removed. Pending transfers are kept. Offline browsing will rebuild on the next sync."
        }
        let items = Int(max(0, usage.cachedItems))
        let itemText = "\(items) cached \(items == 1 ? "item" : "items")"
        let finishedCount = Int(max(0, usage.finishedTransfers))
        let finished = finishedCount > 0
            ? " and \(finishedCount) finished \(finishedCount == 1 ? "transfer" : "transfers")"
            : ""
        return "This will remove \(formatBytes(usage.bytes)) of temporary files, \(itemText)\(finished). Pending transfers are kept. Offline browsing will rebuild on the next sync."
    }

    // MARK: - About

    private var aboutSection: some View {
        VStack(alignment: .leading, spacing: 0) {
            sectionHeader("About")
            aboutRow
            reportIssueRow
        }
    }

    private var aboutRow: some View {
        let version = appVersionText
        return staticRow {
            HStack(alignment: .center, spacing: 12) {
                FoundryEmblem(size: 38)
                VStack(alignment: .leading, spacing: 3) {
                    Text("RustyDrive")
                        .font(.callout.weight(.semibold))
                        .foregroundStyle(Color.foundryInk)
                    Text(version)
                        .font(FoundryType.mono(11.5, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(2)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("RustyDrive, \(version)")
    }

    private var reportIssueRow: some View {
        tappableRow(action: {
            if let url = URL(string: "https://github.com/cvbutani/rustyfile-mobile/issues") {
                openURL(url)
            }
        }) {
            HStack(alignment: .center, spacing: 12) {
                iconPlate("ladybug")
                VStack(alignment: .leading, spacing: 3) {
                    Text("Report an issue")
                        .font(.callout.weight(.semibold))
                        .foregroundStyle(Color.foundryInk)
                    Text("github.com/cvbutani/rustyfile-mobile/issues")
                        .font(FoundryType.mono(11.5, relativeTo: .caption))
                        .foregroundStyle(Color.foundryInkSecondary)
                        .lineLimit(2)
                        .truncationMode(.middle)
                        .multilineTextAlignment(.leading)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                Image(systemName: "arrow.up.right")
                    .font(.system(size: 13, weight: .semibold))
                    .foregroundStyle(Color.foundryInkSecondary)
                    .accessibilityHidden(true)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Report an issue, github.com/cvbutani/rustyfile-mobile/issues")
    }

    private var appVersionText: String {
        let short = (Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let build = (Bundle.main.object(forInfoDictionaryKey: "CFBundleVersion") as? String)?
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if !short.isEmpty && !build.isEmpty {
            return "Version \(short) (\(build))"
        }
        if !short.isEmpty {
            return "Version \(short)"
        }
        if !build.isEmpty {
            return "Build \(build)"
        }
        return "Version unavailable"
    }

    // MARK: - Row scaffolding

    private func sectionHeader(_ title: String) -> some View {
        FoundryLedgerHeader(label: title, leadingInset: rowInset, trailingInset: rowInset)
            .accessibilityAddTraits(.isHeader)
    }

    private func rowContainer<Content: View>(@ViewBuilder content: () -> Content) -> some View {
        content()
            .padding(.leading, rowInset)
            .padding(.trailing, rowInset)
            .frame(maxWidth: .infinity, minHeight: FoundryMetrics.rowMinHeightPhone, alignment: .leading)
            .contentShape(Rectangle())
    }

    private func staticRow<Content: View>(@ViewBuilder content: () -> Content) -> some View {
        rowContainer(content: content)
            .background(Color.foundryGround)
            .overlay(alignment: .bottom) {
                FoundryRule()
            }
    }

    private func tappableRow<Content: View>(
        action: @escaping () -> Void,
        @ViewBuilder content: () -> Content
    ) -> some View {
        Button(action: action) {
            rowContainer(content: content)
        }
        .buttonStyle(FoundryPressStyle(pressedBackground: .foundrySurface, cornerRadius: 0))
        .background(Color.foundryGround)
        .overlay(alignment: .bottom) {
            FoundryRule()
        }
    }

    private func iconPlate(
        _ systemName: String,
        foreground: Color = .foundryInkSecondary,
        background: Color = .foundrySurfaceRaised
    ) -> some View {
        RoundedRectangle(cornerRadius: 9, style: .continuous)
            .fill(background)
            .frame(width: 38, height: 38)
            .overlay(
                Image(systemName: systemName)
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(foreground)
            )
            .accessibilityHidden(true)
    }
}
