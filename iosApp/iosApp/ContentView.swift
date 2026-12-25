import Foundation
import Shared
import SwiftUI
import UIKit

// MARK: - Root

struct ContentView: View {
    @ObservedObject var viewModel: AppViewModel
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var splashVisible = true
    @State private var splashOpacity: Double = 1

    var body: some View {
        ZStack {
            Group {
                if viewModel.session == nil {
                    LoginView(viewModel: viewModel)
                } else {
                    MainShellView(viewModel: viewModel)
                }
            }
            .tint(Color.foundryAccent)
            .allowsHitTesting(!splashVisible)
            .accessibilityHidden(splashVisible)

            if splashVisible {
                FoundrySplashView()
                    .opacity(splashOpacity)
                    .zIndex(1)
                    .accessibilityElement(children: .ignore)
                    .accessibilityLabel("RustyDrive is starting")
            }
        }
        .task { await holdSplash() }
    }

    @MainActor
    private func holdSplash() async {
        let started = DispatchTime.now().uptimeNanoseconds
        while !viewModel.startupReady {
            try? await Task.sleep(nanoseconds: 16_000_000)
        }
        let elapsedMs = (DispatchTime.now().uptimeNanoseconds - started) / 1_000_000
        if elapsedMs < 950 {
            try? await Task.sleep(nanoseconds: (950 - elapsedMs) * 1_000_000)
        }
        if reduceMotion {
            splashOpacity = 0
            splashVisible = false
        } else {
            withAnimation(.easeOut(duration: 0.24)) {
                splashOpacity = 0
            }
            try? await Task.sleep(nanoseconds: 260_000_000)
            splashVisible = false
        }
    }
}

// MARK: - Splash

private struct FoundrySplashView: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var detailsVisible = false
    @State private var pourStart = Date()

    var body: some View {
        GeometryReader { proxy in
            ZStack {
                Color.foundryLaunchBackground.ignoresSafeArea()
                VStack(spacing: 0) {
                    Image("LaunchLockup")
                        .resizable()
                        .interpolation(.high)
                        .frame(width: 200, height: 215)
                    Spacer().frame(height: 4)
                    Text("PRIVATE FILE SERVER")
                        .font(Font(FoundryType.monoUIFont(
                            size: 10.5,
                            weight: .medium,
                            textStyle: .caption2,
                            maxScale: 1.0
                        )))
                        .tracking(1.8)
                        .foregroundStyle(Color.foundryLaunchBone.opacity(0.82))
                        .lineLimit(1)
                        .frame(height: 13)
                        .opacity(detailsVisible ? 1 : 0)
                    Spacer().frame(height: 24)
                    SplashPourLine(startDate: pourStart)
                        .frame(width: 176, height: 14)
                        .opacity(detailsVisible ? 1 : 0)
                }
                // Keeps the lockup centred on screen while the caption and Pour Line sit below.
                .offset(y: 27.5)
                .frame(width: proxy.size.width, height: proxy.size.height)
            }
        }
        .ignoresSafeArea()
        .onAppear {
            pourStart = Date()
            if reduceMotion {
                detailsVisible = true
            } else {
                withAnimation(.easeOut(duration: 0.24).delay(0.04)) {
                    detailsVisible = true
                }
            }
        }
    }
}

private struct SplashPourLine: View {
    let startDate: Date
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        TimelineView(.animation(minimumInterval: 1.0 / 60.0, paused: reduceMotion)) { timeline in
            let progress: CGFloat = reduceMotion ? 0.78 : {
                let elapsed = timeline.date.timeIntervalSince(startDate)
                return CGFloat(min(max((elapsed - 0.08) / 0.82, 0.0), 1.0))
            }()
            Canvas { context, size in
                let padY: CGFloat = 3
                let trackH = size.height - padY * 2
                let trackRect = CGRect(x: 0, y: padY, width: size.width, height: trackH)
                context.fill(
                    Path(roundedRect: trackRect, cornerRadius: 2),
                    with: .color(Color.foundryLaunchBone.opacity(0.22))
                )
                let clamped = min(max(progress, 0), 1)
                let fillW = size.width * clamped
                if fillW > 0 {
                    let inset: CGFloat = 1
                    let fillH = max(trackH - inset * 2, 1)
                    let fillRect = CGRect(x: 0, y: padY + inset, width: fillW, height: fillH)
                    context.fill(
                        Path(roundedRect: fillRect, cornerRadius: 2),
                        with: .color(Color.foundryLaunchBone)
                    )
                    if clamped < 0.995 {
                        let band = size.width * 0.16
                        let start = max(fillW - band, 0)
                        if fillW > start {
                            let heatRect = CGRect(x: start, y: padY + inset, width: fillW - start, height: fillH)
                            context.fill(
                                Path(roundedRect: heatRect, cornerRadius: 2),
                                with: .linearGradient(
                                    Gradient(colors: [
                                        Color.clear,
                                        Color.foundryLaunchHeat.opacity(0.55),
                                        Color.clear,
                                    ]),
                                    startPoint: CGPoint(x: start, y: 0),
                                    endPoint: CGPoint(x: fillW, y: 0)
                                )
                            )
                        }
                    }
                    if clamped < 0.999 {
                        let mW: CGFloat = 2
                        let mH = trackH + 6
                        let mLeft = min(max(fillW - mW / 2, 0), size.width - mW)
                        let mTop = (size.height - mH) / 2
                        let mRect = CGRect(x: mLeft, y: mTop, width: mW, height: mH)
                        context.fill(
                            Path(roundedRect: mRect, cornerRadius: 1),
                            with: .color(Color.foundryLaunchBone)
                        )
                        context.stroke(
                            Path(roundedRect: mRect, cornerRadius: 1),
                            with: .color(Color.foundryLaunchMeniscus),
                            lineWidth: 1
                        )
                    }
                }
                for t in [0.25, 0.5, 0.75] {
                    let x = min(max(size.width * t, 0.5), size.width - 0.5)
                    var path = Path()
                    path.move(to: CGPoint(x: x, y: padY - 1.5))
                    path.addLine(to: CGPoint(x: x, y: padY + trackH + 1.5))
                    context.stroke(
                        path,
                        with: .color(Color.foundryLaunchBone.opacity(0.55)),
                        lineWidth: 1
                    )
                }
            }
        }
    }
}

// MARK: - Authenticated shell (Files | Library | Transfers)

private struct MainShellView: View {
    @ObservedObject var viewModel: AppViewModel
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    var body: some View {
        ZStack {
            shell
                .background(Color.foundryGround.ignoresSafeArea())
                .overlay(alignment: .bottom) {
                    FoundrySnackbarHost(message: viewModel.notice, onDismiss: { viewModel.clearNotice() })
                        .padding(.bottom, horizontalSizeClass == .compact ? 118 : 24)
                }
                .task { await viewModel.observeBrowseState() }
                .task { await viewModel.observeLibraryState() }
                .sheet(item: $viewModel.editor) { _ in
                    EditorView(viewModel: viewModel)
                }
                .fullScreenCover(item: $viewModel.imagePreview) { _ in
                    ImagePreviewView(viewModel: viewModel)
                }
                .fullScreenCover(item: $viewModel.mediaPlayer) { _ in
                    MediaPlayerView(viewModel: viewModel)
                }
                .alert(namePromptTitle, isPresented: namePromptBinding) {
                    TextField(viewModel.namePrompt?.fieldLabel ?? "Name", text: $viewModel.namePromptText)
                    Button(viewModel.namePrompt?.confirmTitle ?? "OK") {
                        viewModel.confirmNamePrompt()
                    }
                    .disabled(!viewModel.isNamePromptValid)
                    Button("Cancel", role: .cancel) {
                        viewModel.cancelNamePrompt()
                    }
                } message: {
                    Text(viewModel.namePromptMessage)
                }
        }
        // Held back while the upload conflict sheet is up: only one sheet can show.
        .background(
            Color.clear.sheet(item: bulkReportBinding) { report in
                BulkReportSheet(viewModel: viewModel, report: report)
            }
        )
        .overlay(alignment: .top) {
            if let busy = viewModel.bulkBusy {
                HStack(spacing: 10) {
                    ProgressView()
                    Text(busy)
                        .font(.footnote.weight(.semibold))
                        .foregroundStyle(Color.foundryInk)
                        .lineLimit(1)
                        .truncationMode(.middle)
                }
                .padding(.horizontal, 14)
                .padding(.vertical, 10)
                .background(Capsule().fill(Color.foundrySurfaceRaised))
                .padding(.horizontal, 16)
                .allowsHitTesting(false)
            }
        }
        // On the outer container so it does not compete with the sheets on `shell`.
        .sheet(isPresented: uploadConflictBinding) {
            UploadConflictSheet(viewModel: viewModel)
        }
    }

    private var bulkReportBinding: Binding<BulkReport?> {
        Binding(
            get: { viewModel.uploadConflicts.isEmpty ? viewModel.bulkReport : nil },
            set: { report in
                // A dismissal forced by the conflict sheet must not lose the report.
                if viewModel.uploadConflicts.isEmpty { viewModel.bulkReport = report }
            }
        )
    }

    private var uploadConflictBinding: Binding<Bool> {
        Binding(
            get: { !viewModel.uploadConflicts.isEmpty },
            set: { isPresented in
                if !isPresented {
                    viewModel.cancelUploadConflicts()
                }
            }
        )
    }

    private var tabs: some View {
        TabView(selection: $viewModel.selectedTab) {
            NavigationStack {
                // SwiftUI only honours one alert modifier per view, so the delete and library
                // confirmations each live on their own screen instead of piling up on `shell`.
                FilesView(viewModel: viewModel)
                    .alert(item: $viewModel.deletePrompt) { prompt in
                        Alert(
                            title: Text("Move to trash?"),
                            message: Text("“\(prompt.path)” can be restored from Library → Trash."),
                            primaryButton: .destructive(Text("Move to trash")) {
                                viewModel.confirmDeletePrompt(prompt)
                            },
                            secondaryButton: .cancel(Text("Cancel")) {
                                viewModel.cancelDeletePrompt()
                            }
                        )
                    }
            }
            .tabItem {
                Label("Files", systemImage: "folder")
            }
            .tag(AppTab.files)

            NavigationStack {
                LibraryView(viewModel: viewModel)
                    .alert(item: $viewModel.libraryPrompt) { prompt in
                        libraryAlert(for: prompt)
                    }
            }
            .tabItem {
                Label("Library", systemImage: "bookmark")
            }
            .tag(AppTab.library)

            NavigationStack {
                TransfersView(viewModel: viewModel)
            }
            .tabItem {
                Label("Transfers", systemImage: "arrow.up.arrow.down")
            }
            .badge(viewModel.transferBadgeCount)
            .tag(AppTab.transfers)
        }
    }

    /// iPhone tab bar ↔ iPad sidebar via `.sidebarAdaptable` (iOS 18+). On iOS 16–17 the
    /// standard tab bar is used on both idioms. On iOS 26+ the tab bar minimizes on scroll.
    /// No custom bar backgrounds: system Liquid Glass / materials and scroll-edge effects apply.
    @ViewBuilder
    private var shell: some View {
        if #available(iOS 26.0, *) {
            tabs
                .tabViewStyle(.sidebarAdaptable)
                .tabBarMinimizeBehavior(.onScrollDown)
        } else if #available(iOS 18.0, *) {
            tabs
                .tabViewStyle(.sidebarAdaptable)
        } else {
            tabs
        }
    }

    private var namePromptTitle: String {
        viewModel.namePrompt?.title ?? ""
    }

    private var namePromptBinding: Binding<Bool> {
        Binding(
            get: { viewModel.namePrompt != nil },
            set: { isPresented in
                if !isPresented {
                    viewModel.cancelNamePrompt()
                }
            }
        )
    }

    private func libraryAlert(for prompt: LibraryPrompt) -> Alert {
        let confirmAction = { viewModel.confirmLibraryPrompt(prompt) }
        let primary: Alert.Button = prompt.confirmIsDestructive
            ? Alert.Button.destructive(Text(prompt.confirmTitle), action: confirmAction)
            : Alert.Button.default(Text(prompt.confirmTitle), action: confirmAction)
        return Alert(
            title: Text(prompt.title),
            message: Text(prompt.message),
            primaryButton: primary,
            secondaryButton: .cancel(Text("Cancel")) {
                viewModel.cancelLibraryPrompt()
            }
        )
    }
}

// MARK: - Connect / Login

private struct LoginView: View {
    @ObservedObject var viewModel: AppViewModel
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @State private var showToken = false
    @State private var showingHelp = false
    @FocusState private var focusedField: Field?

    private enum Field: Hashable {
        case server
        case token
    }

    private var isRegular: Bool { horizontalSizeClass == .regular }
    private var loginState: LoginUiState { viewModel.loginState }

    private var serverBinding: Binding<String> {
        Binding(
            get: { viewModel.loginState.serverUrl },
            set: { viewModel.onServerUrlChange($0) }
        )
    }

    private var tokenBinding: Binding<String> {
        Binding(
            get: { viewModel.loginState.token },
            set: { viewModel.onTokenChange($0) }
        )
    }

    var body: some View {
        ZStack {
            Color.foundryGround.ignoresSafeArea()
            if isRegular {
                regularLayout
            } else {
                compactLayout
            }
        }
        .task { await viewModel.observeLoginState() }
        .sheet(isPresented: $showingHelp) {
            TokenHelpSheet(onDismiss: { showingHelp = false })
        }
        .alert("Connect without encryption?", isPresented: insecureConfirmBinding) {
            Button("Cancel", role: .cancel) { viewModel.cancelInsecureConnect() }
            Button("Connect anyway", role: .destructive) { viewModel.confirmInsecureConnect() }
        } message: {
            Text("This address does not use HTTPS. Others on the network could read your API token and files.")
        }
    }

    // Dismissal is handled by the buttons: clearing the flag here could run before the
    // confirm action and drop the connect.
    private var insecureConfirmBinding: Binding<Bool> {
        Binding(
            get: { viewModel.loginState.confirmInsecure },
            set: { _ in }
        )
    }

    private var compactLayout: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                brandRow
                    .padding(.bottom, 34)
                titleBlock(isTablet: false)
                connectForm
                    .padding(.top, 6)
                Spacer(minLength: 16)
            }
            .padding(.horizontal, 24)
            .padding(.top, 14)
            .padding(.bottom, 22)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private var regularLayout: some View {
        GeometryReader { proxy in
            ScrollView {
                HStack(alignment: .center, spacing: 56) {
                    VStack(alignment: .leading, spacing: 0) {
                        brandRow
                            .padding(.bottom, 34)
                        titleBlock(isTablet: true)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)

                    formPanel
                        .frame(maxWidth: FoundryMetrics.connectFormWidth)
                }
                .padding(.horizontal, 64)
                .padding(.vertical, 28)
                .frame(minHeight: proxy.size.height, alignment: .center)
            }
        }
    }

    private var brandRow: some View {
        HStack(spacing: 11) {
            FoundryEmblem(size: 46)
            FoundryWordmark(size: 27)
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("RustyDrive")
    }

    private func titleBlock(isTablet: Bool) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text("Connect\nyour server")
                .font(FoundryType.display(isTablet ? 68 : 54, weight: .semibold, relativeTo: .largeTitle, maxScale: 1.2))
                .tracking(0.1)
                .foregroundStyle(Color.foundryInk)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.bottom, isTablet ? 16 : 12)
                .accessibilityAddTraits(.isHeader)
            Text("Point RustyDrive at the server you run. Your token is checked once, then stored on this device.")
                .font(isTablet ? .callout : .subheadline)
                .foregroundStyle(Color.foundryInkSecondary)
                .lineSpacing(3)
                .fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: isTablet ? 380 : 320, alignment: .leading)
            Link(destination: URL(string: "https://github.com/cvbutani/RustyDrive")!) {
                Text("No server yet? Get RustyDrive on GitHub")
                    .font(.footnote.weight(.semibold))
                    .foregroundStyle(Color.foundryAccent)
                    .underline()
                    .frame(minHeight: 44, alignment: .leading)
                    .contentShape(Rectangle())
            }
        }
    }

    private var formPanel: some View {
        VStack(alignment: .leading, spacing: 0) {
            connectForm
        }
        .padding(.horizontal, 26)
        .padding(.top, 26)
        .padding(.bottom, 22)
        .background(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .fill(Color.foundrySurface)
        )
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(Color.foundryRule, lineWidth: 1)
        )
    }

    @ViewBuilder
    private var connectForm: some View {
        if let notice = loginState.notice, !notice.isEmpty {
            FoundryBanner(
                tone: .warning,
                title: "Session ended.",
                message: notice
            )
            .padding(.bottom, 14)
        }
        if let error = loginState.error, !error.isEmpty {
            FoundryBanner(
                tone: .error,
                title: "Couldn't reach that server.",
                message: "\(error)\nCheck the address and that RustyDrive is running, then try again."
            )
            .padding(.bottom, 14)
        }

        fieldLabel("Server URL")
            .padding(.bottom, 7)

        HStack(spacing: 10) {
            Image(systemName: "server.rack")
                .font(.system(size: 15, weight: .medium))
                .foregroundStyle(focusedField == .server ? Color.foundryAccent : Color.foundryInkTertiary)
                .frame(width: 20)
                .accessibilityHidden(true)
            TextField(
                "",
                text: serverBinding,
                prompt: Text("http://192.168.1.50:8080").foregroundColor(Color.foundryInkTertiary)
            )
            .font(.callout)
            .foregroundStyle(Color.foundryInk)
            .keyboardType(.URL)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            .textContentType(.URL)
            .submitLabel(.next)
            .focused($focusedField, equals: .server)
            .onSubmit { focusedField = .token }
            .disabled(loginState.connecting)
            .accessibilityLabel("Server URL")
        }
        .foundryField(focused: focusedField == .server, minHeight: FoundryMetrics.connectFieldHeight)
        .padding(.bottom, 14)

        fieldLabel("API token")
            .padding(.bottom, 7)

        HStack(spacing: 6) {
            Image(systemName: "lock")
                .font(.system(size: 15, weight: .medium))
                .foregroundStyle(focusedField == .token ? Color.foundryAccent : Color.foundryInkTertiary)
                .frame(width: 20)
                .accessibilityHidden(true)
            Group {
                if showToken {
                    TextField(
                        "",
                        text: tokenBinding,
                        prompt: Text("rf_...").foregroundColor(Color.foundryInkTertiary)
                    )
                } else {
                    SecureField(
                        "",
                        text: tokenBinding,
                        prompt: Text("rf_...").foregroundColor(Color.foundryInkTertiary)
                    )
                }
            }
            .font(.callout)
            .foregroundStyle(Color.foundryInk)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            // The token is not a website password and is already stored in the Keychain;
            // `.oneTimeCode` keeps iOS from offering its “Save Password?” prompt.
            .textContentType(.oneTimeCode)
            .submitLabel(.go)
            .focused($focusedField, equals: .token)
            .onSubmit { submitConnect() }
            .disabled(loginState.connecting)
            .accessibilityLabel("API token")

            Button {
                showToken.toggle()
            } label: {
                Image(systemName: showToken ? "eye.slash" : "eye")
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(Color.foundryInkSecondary)
                    .frame(width: 44, height: 44)
                    .contentShape(Rectangle())
            }
            .buttonStyle(FoundryPressStyle(pressedBackground: .foundryAccentTint, cornerRadius: 22))
            .accessibilityLabel(showToken ? "Hide token" : "Show token")
        }
        .foundryField(focused: focusedField == .token, minHeight: FoundryMetrics.connectFieldHeight)
        .padding(.bottom, 4)

        helpLine
            .padding(.bottom, 16)

        FoundryButton(
            title: loginState.connecting ? "Checking server…" : "Connect",
            systemImage: loginState.connecting ? nil : "arrow.right",
            variant: .primary,
            isLoading: loginState.connecting,
            fullWidth: true,
            minHeight: FoundryMetrics.connectFieldHeight,
            action: submitConnect
        )
        .disabled(!loginState.canConnect && !loginState.connecting)

        securityNote
    }

    private func fieldLabel(_ text: String) -> some View {
        Text(text)
            .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
            .tracking(0.7)
            .textCase(.uppercase)
            .foregroundStyle(Color.foundryInkSecondary)
            .padding(.leading, 2)
            .frame(maxWidth: .infinity, alignment: .leading)
            .accessibilityHidden(true)
    }

    private var helpLine: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .firstTextBaseline, spacing: 7) {
                Image(systemName: "info.circle")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundStyle(Color.foundryInkTertiary)
                    .accessibilityHidden(true)
                Text("Create a token in the RustyDrive web UI:")
                    .font(.footnote)
                    .foregroundStyle(Color.foundryInkSecondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Button {
                showingHelp = true
            } label: {
                Text("Settings → API Tokens")
                    .font(.footnote.weight(.semibold))
                    .foregroundStyle(Color.foundryAccent)
                    .underline()
                    .frame(minHeight: 44, alignment: .leading)
                    .contentShape(Rectangle())
            }
            .buttonStyle(.plain)
            .padding(.leading, 19)
            .accessibilityLabel("How to create an API token")
        }
    }

    private var securityNote: some View {
        HStack(alignment: .top, spacing: 8) {
            Image(systemName: "lock.fill")
                .font(.system(size: 11, weight: .regular))
                .foregroundStyle(Color.foundryInkTertiary)
                .padding(.top, 2)
                .accessibilityHidden(true)
            Text("Token stored in the iOS Keychain once verified. Nothing is saved while the check fails.")
                .font(FoundryType.mono(11.5, relativeTo: .footnote))
                .foregroundStyle(Color.foundryInkSecondary)
                .lineSpacing(3)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.top, 16)
        .overlay(alignment: .top) {
            FoundryRule()
        }
        .padding(.top, 18)
    }

    private func submitConnect() {
        guard loginState.canConnect else { return }
        focusedField = nil
        viewModel.connect()
    }
}

// MARK: - Token help sheet

private struct TokenHelpSheet: View {
    let onDismiss: () -> Void

    private let steps: [(title: String, detail: String)] = [
        ("Open the RustyDrive web UI", "Sign in to the same server address you entered here."),
        ("Go to Settings → API Tokens", "Create a new token and copy the value that starts with rf_."),
        ("Paste it here and connect",
         "The app checks the token once, then stores it securely on this device."),
        ("Allow local network access if asked",
         "iOS asks the first time you connect to a server on Wi-Fi or Ethernet. VPN connections do not need it."),
    ]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text("Create an API token")
                    .font(FoundryType.display(34, weight: .semibold, relativeTo: .title))
                    .foregroundStyle(Color.foundryInk)
                    .padding(.top, 26)
                    .accessibilityAddTraits(.isHeader)
                Text("Tokens are created on the server. They are revoked if the password or two-factor settings change.")
                    .font(.subheadline)
                    .foregroundStyle(Color.foundryInkSecondary)
                    .lineSpacing(2)
                    .fixedSize(horizontal: false, vertical: true)
                    .padding(.top, 8)
                    .padding(.bottom, 20)
                VStack(alignment: .leading, spacing: 16) {
                    ForEach(steps.indices, id: \.self) { index in
                        let step = steps[index]
                        HStack(alignment: .top, spacing: 12) {
                            Text("\(index + 1)")
                                .font(FoundryType.mono(12, weight: .medium, relativeTo: .caption))
                                .foregroundStyle(Color.foundryAccent)
                                .frame(width: 26, height: 26)
                                .background(Circle().fill(Color.foundryAccentTint))
                            VStack(alignment: .leading, spacing: 2) {
                                Text(step.title)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(Color.foundryInk)
                                Text(step.detail)
                                    .font(.footnote)
                                    .foregroundStyle(Color.foundryInkSecondary)
                                    .fixedSize(horizontal: false, vertical: true)
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        .accessibilityElement(children: .combine)
                        .accessibilityLabel("Step \(index + 1): \(step.title). \(step.detail)")
                    }
                }
                FoundryButton(
                    title: "Got it",
                    variant: .primary,
                    fullWidth: true,
                    minHeight: 54,
                    action: onDismiss
                )
                .padding(.top, 26)
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 24)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .background(Color.foundrySurface.ignoresSafeArea())
        .presentationDetents([.medium, .large])
        .presentationDragIndicator(.visible)
    }
}
