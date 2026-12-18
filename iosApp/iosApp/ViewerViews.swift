import AVKit
import Combine
import Foundation
import QuickLook
import Shared
import SwiftUI
import UIKit

// MARK: - Document preview and external open (Quick Look / share sheet)

private final class FoundryPreviewItem: NSObject, QLPreviewItem {
    let previewItemURL: URL?
    let previewItemTitle: String?

    init(url: URL, title: String) {
        self.previewItemURL = url
        self.previewItemTitle = title
    }
}

final class FoundryDocumentPreviewController: QLPreviewController, QLPreviewControllerDataSource {
    private let item: FoundryPreviewItem

    init(url: URL, title: String) {
        self.item = FoundryPreviewItem(url: url, title: title)
        super.init(nibName: nil, bundle: nil)
        self.dataSource = self
    }

    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    func numberOfPreviewItems(in controller: QLPreviewController) -> Int { 1 }

    func previewController(_ controller: QLPreviewController, previewItemAt index: Int) -> QLPreviewItem {
        item
    }
}

@MainActor
private func foundryTopViewController() -> UIViewController? {
    let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
    let window = scenes.flatMap { $0.windows }.first(where: { $0.isKeyWindow })
        ?? scenes.first?.windows.first
    var top = window?.rootViewController
    while let presented = top?.presentedViewController, !presented.isBeingDismissed {
        top = presented
    }
    return top
}

@MainActor
func foundryPresentDocumentPreview(url: URL, title: String) {
    Task { @MainActor in
        // Give a dismissing file-action sheet time to leave the hierarchy before presenting.
        try? await Task.sleep(nanoseconds: 350_000_000)
        guard let top = foundryTopViewController() else { return }
        let preview = FoundryDocumentPreviewController(url: url, title: title)
        top.present(preview, animated: true)
    }
}

@MainActor
func foundryPresentShareSheet(url: URL) {
    Task { @MainActor in
        try? await Task.sleep(nanoseconds: 350_000_000)
        guard let top = foundryTopViewController() else { return }
        let activity = UIActivityViewController(activityItems: [url], applicationActivities: nil)
        if let popover = activity.popoverPresentationController {
            popover.sourceView = top.view
            popover.sourceRect = CGRect(
                x: top.view.bounds.midX,
                y: top.view.bounds.midY,
                width: 0,
                height: 0
            )
            popover.permittedArrowDirections = []
        }
        top.present(activity, animated: true)
    }
}

// MARK: - Editor

struct EditorView: View {
    @ObservedObject var viewModel: AppViewModel
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @State private var showDiscardConfirm = false

    private var editor: EditorScreenState? { viewModel.editor }
    private var isRegular: Bool { horizontalSizeClass == .regular }

    var body: some View {
        NavigationStack {
            ZStack {
                Color.foundryCodeSurface.ignoresSafeArea()
                VStack(spacing: 0) {
                    if let editor {
                        bannerArea(editor)
                        editorBody(editor)
                    }
                }
            }
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .navigationBarLeading) {
                    Button {
                        attemptClose()
                    } label: {
                        Image(systemName: "chevron.left")
                            .font(.system(size: 16, weight: .semibold))
                            .frame(width: 44, height: 44)
                            .contentShape(Rectangle())
                    }
                    .accessibilityLabel("Back to files")
                }
                ToolbarItem(placement: .principal) {
                    VStack(spacing: 1) {
                        Text(editor?.filename ?? "Editor")
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(Color.foundryInk)
                            .lineLimit(1)
                            .truncationMode(.middle)
                        Text(editor?.path ?? "")
                            .font(FoundryType.mono(11, relativeTo: .caption))
                            .foregroundStyle(Color.foundryInkSecondary)
                            .lineLimit(1)
                            .truncationMode(.middle)
                    }
                    .frame(maxWidth: 220)
                    .accessibilityElement(children: .combine)
                    .accessibilityLabel("\(editor?.filename ?? "Editor"), \(editor?.path ?? "")")
                }
                ToolbarItem(placement: .navigationBarTrailing) {
                    Button {
                        viewModel.saveEditor()
                    } label: {
                        if editor?.saving == true {
                            HStack(spacing: 6) {
                                ProgressView().controlSize(.small)
                                Text("Saving…")
                            }
                        } else {
                            Text("Save")
                                .font(.body.weight(.semibold))
                        }
                    }
                    .disabled(!(editor?.canSave ?? false))
                    .accessibilityLabel(editor?.saving == true ? "Saving" : "Save file")
                }
            }
        }
        .tint(Color.foundryAccent)
        .interactiveDismissDisabled(editor?.isDirty == true || editor?.saving == true)
        .overlay(alignment: .bottom) {
            FoundrySnackbarHost(message: viewModel.notice, onDismiss: { viewModel.clearNotice() })
                .padding(.bottom, 52)
        }
        .alert("Discard changes?", isPresented: $showDiscardConfirm) {
            Button("Discard", role: .destructive) {
                viewModel.closeEditor()
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("Your edits to this file have not been saved. Leaving now will lose them.")
        }
    }

    private func attemptClose() {
        if editor?.isDirty == true {
            showDiscardConfirm = true
        } else {
            viewModel.closeEditor()
        }
    }

    @ViewBuilder
    private func bannerArea(_ editor: EditorScreenState) -> some View {
        if editor.conflict {
            FoundryBanner(
                tone: .error,
                title: "File changed on the server.",
                message: "Reopen it to load the latest version before saving.",
                actionTitle: "Reload",
                action: { viewModel.reloadEditor() }
            )
            .padding(.horizontal, isRegular ? FoundryMetrics.tabletGutter : FoundryMetrics.gutter)
            .padding(.top, 8)
            .padding(.bottom, 8)
        } else if let error = editor.error, !editor.loading, editor.loaded {
            FoundryBanner(
                tone: .error,
                title: "Couldn't save changes.",
                message: error,
                actionTitle: "Dismiss",
                action: { viewModel.dismissEditorError() }
            )
            .padding(.horizontal, isRegular ? FoundryMetrics.tabletGutter : FoundryMetrics.gutter)
            .padding(.top, 8)
            .padding(.bottom, 8)
        }
    }

    @ViewBuilder
    private func editorBody(_ editor: EditorScreenState) -> some View {
        if editor.loading {
            VStack(spacing: 12) {
                ProgressView()
                    .tint(Color.foundryAccent)
                Text("Loading \(editor.filename)…")
                    .font(.footnote)
                    .foregroundStyle(Color.foundryInkSecondary)
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .accessibilityElement(children: .combine)
        } else if !editor.loaded {
            FoundryEmptyState(
                icon: "exclamationmark.triangle",
                tone: .danger,
                style: .screen,
                title: "Couldn't open this file",
                message: editor.error ?? "Check your connection or server, then try again.",
                primaryTitle: "Try again",
                primaryAction: { viewModel.reloadEditor() }
            )
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else {
            VStack(spacing: 0) {
                FoundryCodeEditor(
                    text: Binding(
                        get: { viewModel.editor?.content ?? editor.content },
                        set: { viewModel.updateEditorContent($0) }
                    ),
                    path: editor.path
                )
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                editorStatusStrip(editor)
            }
        }
    }

    private func editorStatusStrip(_ editor: EditorScreenState) -> some View {
        let lines = lineCount(of: editor.content)
        let stateText: String
        let dotColor: Color
        if editor.conflict {
            stateText = "Conflict"
            dotColor = .foundryDanger
        } else if editor.saving {
            stateText = "Saving"
            dotColor = .foundryAccent
        } else if editor.isDirty {
            stateText = "Unsaved"
            dotColor = .foundryAccent
        } else {
            stateText = "Saved"
            dotColor = .foundryOk
        }
        return HStack(spacing: 10) {
            HStack(spacing: 6) {
                Circle()
                    .fill(dotColor)
                    .frame(width: 6, height: 6)
                Text("\(stateText) · \(lines) \(lines == 1 ? "line" : "lines")")
                    .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                    .tracking(0.6)
                    .textCase(.uppercase)
                    .foregroundStyle(Color.foundryInkSecondary)
            }
            Spacer(minLength: 8)
            Text("UTF-8 · LF")
                .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                .tracking(0.6)
                .foregroundStyle(Color.foundryInkSecondary)
        }
        .padding(.horizontal, 16)
        .padding(.top, 8)
        .padding(.bottom, 12)
        .background(Color.foundryCodeSurface)
        .overlay(alignment: .top) {
            FoundryRule()
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(stateText), \(lines) lines, UTF-8, LF line endings")
    }

    private func lineCount(of text: String) -> Int {
        max(1, text.reduce(1) { $1 == "\n" ? $0 + 1 : $0 })
    }
}

// MARK: - Code editor surface (UITextView: DM Mono, no-wrap, synced line-number gutter)

struct FoundryCodeEditor: UIViewRepresentable {
    @Binding var text: String
    let path: String

    func makeUIView(context: Context) -> FoundryCodeEditorView {
        let view = FoundryCodeEditorView(frame: .zero)
        view.onTextChange = { newValue in
            if text != newValue {
                text = newValue
            }
        }
        view.sync(text: text, path: path)
        return view
    }

    func updateUIView(_ uiView: FoundryCodeEditorView, context: Context) {
        uiView.onTextChange = { newValue in
            if text != newValue {
                text = newValue
            }
        }
        uiView.sync(text: text, path: path)
    }
}

/// Monospaced code surface: DM Mono 13/21, line-number gutter, no-wrap horizontal scrolling,
/// rust caret, tab inserts two spaces, and a light markdown/TOML syntax palette.
final class FoundryCodeEditorView: UIView, UITextViewDelegate {
    private let textView = UITextView()
    private let gutterContainer = UIView()
    private let gutterLabel = UILabel()
    private let ruleView = UIView()

    var onTextChange: ((String) -> Void)?

    private var path: String = ""
    private var isProgrammatic = false

    private var editorFont: UIFont = UIFont.monospacedSystemFont(ofSize: 13, weight: .regular)
    private var gutterFont: UIFont = UIFont.monospacedSystemFont(ofSize: 13, weight: .regular)
    private var lineHeight: CGFloat = 21
    private let topInset: CGFloat = 14
    private let bottomInset: CGFloat = 60
    private let leftInset: CGFloat = 12
    private let rightInset: CGFloat = 16

    private var lastLineCount: Int = 0
    private var lastStyle: UIUserInterfaceStyle = .unspecified
    private var lastContrast: UIAccessibilityContrast = .normal
    private var typographyToken: NSObjectProtocol?

    override init(frame: CGRect) {
        super.init(frame: frame)
        setup()
    }

    required init?(coder: NSCoder) {
        fatalError("init(coder:) has not been implemented")
    }

    deinit {
        if let typographyToken {
            NotificationCenter.default.removeObserver(typographyToken)
        }
    }

    // MARK: Setup

    private func setup() {
        clipsToBounds = true
        backgroundColor = UIColor(named: "FoundryCodeSurface") ?? .systemBackground

        gutterContainer.clipsToBounds = true
        gutterContainer.isUserInteractionEnabled = false
        gutterContainer.backgroundColor = .clear
        addSubview(gutterContainer)

        gutterLabel.numberOfLines = 0
        gutterLabel.textAlignment = .right
        gutterLabel.backgroundColor = .clear
        gutterLabel.isAccessibilityElement = false
        gutterContainer.addSubview(gutterLabel)

        ruleView.backgroundColor = UIColor(named: "FoundryRule") ?? .separator
        addSubview(ruleView)

        textView.delegate = self
        textView.backgroundColor = .clear
        textView.isScrollEnabled = true
        textView.alwaysBounceVertical = true
        textView.keyboardDismissMode = .interactive
        textView.autocorrectionType = .no
        textView.autocapitalizationType = .none
        textView.spellCheckingType = .no
        textView.smartQuotesType = .no
        textView.smartDashesType = .no
        textView.smartInsertDeleteType = .no
        textView.contentInsetAdjustmentBehavior = .never
        textView.textContainer.lineFragmentPadding = 0
        textView.textContainer.widthTracksTextView = false
        textView.textContainer.maximumNumberOfLines = 0
        textView.tintColor = UIColor(named: "FoundryAccent") ?? .systemOrange
        textView.accessibilityLabel = "File contents"
        addSubview(textView)

        let token = NotificationCenter.default.addObserver(
            forName: UIContentSizeCategory.didChangeNotification,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            self?.applyTypography()
        }
        typographyToken = token
        applyTypography(forceAppearance: true)
    }

    // MARK: Public sync

    var currentText: String {
        textView.text ?? ""
    }

    func sync(text value: String, path newPath: String) {
        let pathChanged = newPath != path
        path = newPath
        if currentText != value {
            setText(value)
        } else if pathChanged {
            applyHighlightPreservingSelection()
            updateLineNumbers()
            recalcContainerWidth()
        }
    }

    private func setText(_ value: String) {
        let saved = textView.selectedRange
        isProgrammatic = true
        textView.text = value
        applyHighlightPreservingSelection(range: saved)
        isProgrammatic = false
        updateLineNumbers()
        recalcContainerWidth()
        setNeedsLayout()
    }

    // MARK: Typography and appearance

    private func applyTypography(forceAppearance: Bool = false) {
        editorFont = FoundryType.monoUIFont(size: 13, weight: .regular, textStyle: .footnote, maxScale: 1.35)
        gutterFont = FoundryType.monoUIFont(size: 13, weight: .regular, textStyle: .footnote, maxScale: 1.35)
        lineHeight = (editorFont.lineHeight + 4).rounded(.up)
        textView.font = editorFont
        textView.textContainerInset = UIEdgeInsets(
            top: topInset,
            left: leftInset,
            bottom: bottomInset,
            right: rightInset
        )
        textView.typingAttributes = baseAttributes()
        lastLineCount = 0
        refreshAppearanceIfNeeded(force: forceAppearance)
        applyHighlightPreservingSelection()
        setNeedsLayout()
    }

    private func refreshAppearanceIfNeeded(force: Bool = false) {
        let style = traitCollection.userInterfaceStyle
        let contrast = traitCollection.accessibilityContrast
        guard force || style != lastStyle || contrast != lastContrast else { return }
        lastStyle = style
        lastContrast = contrast
        backgroundColor = UIColor(named: "FoundryCodeSurface") ?? .systemBackground
        ruleView.backgroundColor = UIColor(named: "FoundryRule") ?? .separator
        textView.tintColor = UIColor(named: "FoundryAccent") ?? .systemOrange
        applyHighlightPreservingSelection()
        updateLineNumbers()
    }

    private func baseParagraphStyle(alignment: NSTextAlignment = .natural) -> NSParagraphStyle {
        let style = NSMutableParagraphStyle()
        style.minimumLineHeight = lineHeight
        style.maximumLineHeight = lineHeight
        style.alignment = alignment
        style.lineBreakMode = .byWordWrapping
        style.tabStops = []
        style.defaultTabInterval = lineHeight * 2
        return style
    }

    private func baseAttributes() -> [NSAttributedString.Key: Any] {
        [
            .font: editorFont,
            .foregroundColor: UIColor(named: "FoundryInk") ?? .label,
            .paragraphStyle: baseParagraphStyle(),
        ]
    }

    // MARK: Highlighting

    private func applyHighlightPreservingSelection(range: NSRange? = nil) {
        let storage = textView.textStorage
        let saved = range ?? textView.selectedRange
        let length = storage.length
        if length == 0 {
            textView.typingAttributes = baseAttributes()
            return
        }
        let full = NSRange(location: 0, length: length)
        let text = storage.string
        storage.beginEditing()
        storage.setAttributes(baseAttributes(), range: full)
        if length <= 200_000 {
            let nsText = text as NSString
            for (regex, colorName) in syntaxRules(for: path) {
                let color = UIColor(named: colorName) ?? (UIColor(named: "FoundryInk") ?? .label)
                regex.enumerateMatches(in: text, options: [], range: full) { result, _, _ in
                    guard let matchRange = result?.range,
                          matchRange.location != NSNotFound,
                          NSMaxRange(matchRange) <= nsText.length else { return }
                    storage.addAttribute(.foregroundColor, value: color, range: matchRange)
                }
            }
        }
        storage.endEditing()
        textView.typingAttributes = baseAttributes()
        let location = min(max(0, saved.location), length)
        let selectedLength = min(max(0, saved.length), length - location)
        textView.selectedRange = NSRange(location: location, length: selectedLength)
    }

    private func syntaxRules(for path: String) -> [(NSRegularExpression, String)] {
        let lower = path.lowercased()
        var patterns: [(String, String)] = []
        if lower.hasSuffix(".md") || lower.hasSuffix(".markdown") {
            patterns = [
                ("(?m)^#{1,6}[^\\n]*$", "FoundryCodeHeading"),
                ("`[^`\\n]+`", "FoundryCodeString"),
                ("\\[([^\\]\\n]+)\\]\\(([^)\\n]+)\\)", "FoundryCodeString"),
                ("(?m)^[ \\t]*([-*+]|\\d+\\.)[ \\t]", "FoundryCodeKey"),
                ("(?m)^[ \\t]*>.*$", "FoundryCodeComment"),
            ]
        } else if lower.hasSuffix(".toml") {
            patterns = [
                ("(?m)^[ \\t]*#.*$", "FoundryCodeComment"),
                ("(?m)^[ \\t]*\\[+[^\\]\\n]+\\]+[ \\t]*$", "FoundryCodeHeading"),
                ("(?m)^[ \\t]*[A-Za-z0-9_.-]+(?=[ \\t]*=)", "FoundryCodeKey"),
                ("\"(?:[^\"\\\\\\n]|\\\\.)*\"|'[^'\\n]*'", "FoundryCodeString"),
            ]
        } else {
            return []
        }
        var compiled: [(NSRegularExpression, String)] = []
        for (pattern, color) in patterns {
            if let regex = try? NSRegularExpression(pattern: pattern, options: []) {
                compiled.append((regex, color))
            }
        }
        return compiled
    }

    // MARK: Gutter and layout

    private func lineCount() -> Int {
        var count = 1
        for character in textView.text ?? "" where character == "\n" {
            count += 1
        }
        return count
    }

    private func updateLineNumbers() {
        let count = lineCount()
        let style = NSMutableParagraphStyle()
        style.minimumLineHeight = lineHeight
        style.maximumLineHeight = lineHeight
        style.alignment = .right
        let attributes: [NSAttributedString.Key: Any] = [
            .font: gutterFont,
            .foregroundColor: UIColor(named: "FoundryInkTertiary") ?? .secondaryLabel,
            .paragraphStyle: style,
        ]
        let numbers = (1...count).map(String.init).joined(separator: "\n")
        gutterLabel.attributedText = NSAttributedString(string: numbers, attributes: attributes)
        lastLineCount = count
        positionGutter()
    }

    private func positionGutter() {
        let count = max(1, lastLineCount)
        let width = max(0, gutterContainer.bounds.width - 8)
        let height = ceil(CGFloat(count) * lineHeight) + 8
        gutterLabel.frame = CGRect(
            x: 0,
            y: topInset - textView.contentOffset.y,
            width: width,
            height: height
        )
    }

    private func recalcContainerWidth() {
        let available = max(1, textView.bounds.width - leftInset - rightInset)
        let storage = textView.textStorage
        var needed = available
        if storage.length > 0, storage.length <= 400_000 {
            let rect = storage.boundingRect(
                with: CGSize(width: CGFloat.greatestFiniteMagnitude, height: CGFloat.greatestFiniteMagnitude),
                options: [.usesLineFragmentOrigin, .usesFontLeading],
                context: nil
            )
            needed = max(available, min(ceil(rect.width) + 8, 12_000))
        }
        let width = max(1, needed)
        if abs(textView.textContainer.size.width - width) > 0.5 {
            textView.textContainer.size = CGSize(width: width, height: CGFloat.greatestFiniteMagnitude)
        }
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        refreshAppearanceIfNeeded()
        let count = lineCount()
        let digitWidth = ("0" as NSString).size(withAttributes: [.font: gutterFont]).width
        let digits = CGFloat(String(max(count, 1)).count)
        let gutterWidth = max(42, ceil(digitWidth * digits) + 18)
        gutterContainer.frame = CGRect(x: 0, y: 0, width: gutterWidth, height: bounds.height)
        ruleView.frame = CGRect(x: gutterWidth, y: 0, width: 1, height: bounds.height)
        let textX = gutterWidth + 1
        let textWidth = max(0, bounds.width - textX)
        if abs(textView.frame.width - textWidth) > 0.5
            || abs(textView.frame.minX - textX) > 0.5
            || abs(textView.frame.height - bounds.height) > 0.5 {
            textView.frame = CGRect(x: textX, y: 0, width: textWidth, height: bounds.height)
            recalcContainerWidth()
        }
        if count != lastLineCount {
            updateLineNumbers()
        } else {
            positionGutter()
        }
    }

    // MARK: UITextViewDelegate

    func textViewDidChange(_ textView: UITextView) {
        guard !isProgrammatic else { return }
        let value = textView.text ?? ""
        updateLineNumbers()
        recalcContainerWidth()
        if textView.markedTextRange == nil {
            applyHighlightPreservingSelection()
        }
        onTextChange?(value)
    }

    func scrollViewDidScroll(_ scrollView: UIScrollView) {
        positionGutter()
    }

    func textView(_ textView: UITextView, shouldChangeTextIn range: NSRange, replacementText text: String) -> Bool {
        if text == "\t" {
            if let start = textView.position(from: textView.beginningOfDocument, offset: range.location),
               let end = textView.position(from: start, offset: range.length),
               let textRange = textView.textRange(from: start, to: end) {
                textView.replace(textRange, withText: "  ")
            }
            return false
        }
        return true
    }
}

// MARK: - Image preview (always dark matte)

struct ImagePreviewView: View {
    @ObservedObject var viewModel: AppViewModel
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    private var isRegular: Bool { horizontalSizeClass == .regular }

    var body: some View {
        ZStack {
            Color.foundryMatte.ignoresSafeArea()
            if let preview = viewModel.imagePreview {
                VStack(spacing: 0) {
                    topBar(preview)
                    stage(preview)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                    metaBar(preview)
                        .frame(maxWidth: isRegular ? 760 : .infinity)
                        .padding(.horizontal, 12)
                        .padding(.bottom, 12)
                }
            }
        }
        .overlay(alignment: .bottom) {
            FoundrySnackbarHost(message: viewModel.notice, onDismiss: { viewModel.clearNotice() })
                .padding(.bottom, 92)
        }
        .preferredColorScheme(.dark)
    }

    private func topBar(_ preview: ImagePreviewScreenState) -> some View {
        let isFav = viewModel.libraryState.favorites.contains(preview.path)
        return ZStack {
            Text(preview.filename)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(Color.foundryMatteInk)
                .lineLimit(1)
                .truncationMode(.middle)
                .padding(.horizontal, 106)
                .accessibilityAddTraits(.isHeader)

            HStack(spacing: 6) {
                matteTopButton(systemImage: "arrow.left", label: "Back to files") {
                    viewModel.closeImagePreview()
                }
                Spacer(minLength: 8)
                matteTopButton(
                    systemImage: isFav ? "star.fill" : "star",
                    label: isFav ? "Remove from favourites" : "Add to favourites",
                    tint: isFav ? .foundryMatteAccentBright : .foundryMatteInk
                ) {
                    viewModel.toggleFavorite(path: preview.path)
                }
                matteTopButton(systemImage: "arrow.down.to.line", label: "Download \(preview.filename)") {
                    viewModel.download(path: preview.path)
                }
            }
        }
        .padding(.horizontal, 12)
        .padding(.top, 6)
        .padding(.bottom, 6)
    }

    @ViewBuilder
    private func stage(_ preview: ImagePreviewScreenState) -> some View {
        if let error = preview.error, !preview.loading {
            FoundryEmptyState(
                icon: "exclamationmark.triangle",
                tone: .danger,
                style: .screen,
                title: "Couldn't load this image",
                message: "\(error)\nCheck your connection and try again.",
                primaryTitle: "Try again",
                primaryAction: { viewModel.retryImagePreview() },
                matte: true
            )
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if preview.loading {
            VStack(spacing: 14) {
                ProgressView()
                    .progressViewStyle(.circular)
                    .tint(Color.foundryMatteAccent)
                    .scaleEffect(1.2)
                Text("Loading image")
                    .font(FoundryType.display(30, weight: .semibold, relativeTo: .title))
                    .foregroundStyle(Color.foundryMatteInk)
                Text("Fetching \(preview.filename)…")
                    .font(.subheadline)
                    .foregroundStyle(Color.foundryMatteInkSecondary)
                    .multilineTextAlignment(.center)
            }
            .padding(.horizontal, 24)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .accessibilityElement(children: .combine)
            .accessibilityLabel("Loading image, \(preview.filename)")
        } else if let data = preview.data, let image = UIImage(data: data) {
            Image(uiImage: image)
                .resizable()
                .scaledToFit()
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .accessibilityLabel("Image preview of \(preview.filename)")
        } else {
            FoundryEmptyState(
                icon: "exclamationmark.triangle",
                tone: .danger,
                style: .screen,
                title: "Couldn't load this image",
                message: "The image data could not be decoded. Try loading it again.",
                primaryTitle: "Try again",
                primaryAction: { viewModel.retryImagePreview() },
                matte: true
            )
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }

    private func metaBar(_ preview: ImagePreviewScreenState) -> some View {
        let image = preview.data.flatMap { UIImage(data: $0) }
        let pixelWidth = Int(((image?.size.width ?? 0) * (image?.scale ?? 1)).rounded())
        let pixelHeight = Int(((image?.size.height ?? 0) * (image?.scale ?? 1)).rounded())
        var parts: [String] = [imageTypeLabel(preview)]
        if pixelWidth > 0, pixelHeight > 0 {
            parts.append("\(pixelWidth) × \(pixelHeight)")
        }
        if let bytes = preview.sizeBytes ?? preview.data.map({ Int64($0.count) }) {
            parts.append(formatBytes(bytes))
        }
        return HStack(alignment: .center, spacing: 12) {
            VStack(alignment: .leading, spacing: 2) {
                Text(preview.filename)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(Color.foundryMatteInk)
                    .lineLimit(1)
                    .truncationMode(.middle)
                Text(parts.joined(separator: " · "))
                    .font(FoundryType.mono(11, relativeTo: .caption))
                    .tracking(0.1)
                    .foregroundStyle(Color.foundryMatteInkSecondary)
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
            }
            Spacer(minLength: 8)
            Image(systemName: "photo")
                .font(.system(size: 15, weight: .medium))
                .foregroundStyle(Color.foundryMatteInkSecondary)
                .accessibilityHidden(true)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .foundryMediaGlass(RoundedRectangle(cornerRadius: 20, style: .continuous), tintOpacity: 0.4)
        .accessibilityElement(children: .combine)
    }

    private func imageTypeLabel(_ preview: ImagePreviewScreenState) -> String {
        if let mime = preview.mimeType, let sub = mime.split(separator: "/").last.map(String.init)?.lowercased(), !sub.isEmpty {
            return FoundryImageLabel.from(subtype: sub)
        }
        let name = preview.filename
        if let dot = name.lastIndex(of: "."), dot < name.index(before: name.endIndex) {
            return FoundryImageLabel.from(subtype: String(name[name.index(after: dot)...]).lowercased())
        }
        return "IMAGE"
    }
}

enum FoundryImageLabel {
    static func from(subtype: String) -> String {
        switch subtype {
        case "jpeg", "jpg": return "JPEG"
        case "png": return "PNG"
        case "gif": return "GIF"
        case "webp": return "WEBP"
        case "heic", "heif": return "HEIC"
        case "tiff", "tif": return "TIFF"
        case "bmp": return "BMP"
        case "svg+xml", "svg": return "SVG"
        default: return subtype.uppercased()
        }
    }
}

// MARK: - Media player (AVPlayerViewController stage + design transport bar)

struct MediaPlayerView: View {
    @ObservedObject var viewModel: AppViewModel
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @StateObject private var playback = MediaPlaybackModel()

    private var isRegular: Bool { horizontalSizeClass == .regular }

    var body: some View {
        ZStack {
            Color.foundryMatte.ignoresSafeArea()
            if let media = viewModel.mediaPlayer {
                VStack(spacing: 0) {
                    topBar(media)
                    stage(media)
                        .frame(maxWidth: .infinity, maxHeight: .infinity)
                    if viewModel.activePlayer != nil {
                        MediaControlsBar(media: media, playback: playback)
                            .frame(maxWidth: isRegular ? 760 : .infinity)
                            .padding(.horizontal, isRegular ? 0 : 12)
                            .padding(.bottom, isRegular ? 22 : 14)
                    }
                }
            }
        }
        .overlay(alignment: .bottom) {
            FoundrySnackbarHost(message: viewModel.notice, onDismiss: { viewModel.clearNotice() })
                .padding(.bottom, 24)
        }
        .preferredColorScheme(.dark)
        .onAppear { applyPlayback(player: viewModel.activePlayer) }
        .onReceive(viewModel.$activePlayer) { player in applyPlayback(player: player) }
        .onDisappear {
            playback.detach()
            viewModel.cleanupMediaPlayerOnDismiss()
        }
    }

    private func applyPlayback(player: AVPlayer?) {
        // Read the emitted value rather than `viewModel.activePlayer`: `@Published`
        // notifies in `willSet`, so the property still holds the previous player here.
        if let player {
            playback.attach(to: player, isVideo: viewModel.mediaPlayer?.isVideo ?? false)
        } else {
            playback.detach()
        }
    }

    private func topBar(_ media: MediaScreenState) -> some View {
        HStack(spacing: 6) {
            matteTopButton(systemImage: "arrow.left", label: "Back to files") {
                viewModel.closeMediaPlayer()
            }
            Text(media.filename)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(Color.foundryMatteInk)
                .lineLimit(1)
                .truncationMode(.middle)
                .frame(maxWidth: .infinity, alignment: .center)
                .padding(.horizontal, 2)
                .accessibilityAddTraits(.isHeader)
            FoundryStreamTag(text: media.isVideo ? "HLS" : "AUDIO")
            matteTopButton(systemImage: "arrow.down.to.line", label: "Download \(media.filename)") {
                viewModel.download(path: media.path)
            }
        }
        .padding(.horizontal, 12)
        .padding(.top, 6)
        .padding(.bottom, 6)
    }

    @ViewBuilder
    private func stage(_ media: MediaScreenState) -> some View {
        if let error = media.error, !media.loading {
            FoundryEmptyState(
                icon: "exclamationmark.triangle",
                tone: .danger,
                style: .screen,
                title: "Couldn't start playback",
                message: "\(error)\nCheck your connection or server, then try again.",
                primaryTitle: "Try again",
                primaryAction: { viewModel.retryMediaPlayer() },
                matte: true
            )
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        } else if media.loading || media.url == nil {
            VStack(spacing: 14) {
                ProgressView()
                    .progressViewStyle(.circular)
                    .tint(Color.foundryMatteAccent)
                    .scaleEffect(1.2)
                Text("Preparing playback")
                    .font(FoundryType.display(30, weight: .semibold, relativeTo: .title))
                    .foregroundStyle(Color.foundryMatteInk)
                Text(
                    media.isVideo
                        ? "Requesting a signed HLS playlist for \(media.filename)."
                        : "Requesting a signed media URL for \(media.filename)."
                )
                .font(.subheadline)
                .foregroundStyle(Color.foundryMatteInkSecondary)
                .multilineTextAlignment(.center)
                .frame(maxWidth: 300)
            }
            .padding(.horizontal, 24)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .accessibilityElement(children: .combine)
            .accessibilityLabel("Preparing playback for \(media.filename)")
        } else if let player = viewModel.activePlayer {
            if media.isVideo {
                videoStage(player: player)
            } else {
                audioPlate(media)
                    .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        } else {
            FoundryEmptyState(
                icon: "exclamationmark.triangle",
                tone: .danger,
                style: .screen,
                title: "Couldn't start playback",
                message: "The player is unavailable. Close this screen and try again.",
                primaryTitle: "Try again",
                primaryAction: { viewModel.retryMediaPlayer() },
                matte: true
            )
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
    }

    private func videoStage(player: AVPlayer) -> some View {
        VStack(spacing: 0) {
            Spacer(minLength: 0)
            ZStack {
                AVPlayerViewControllerRepresentable(player: player)
                    .aspectRatio(16.0 / 9.0, contentMode: .fit)
                if playback.isPaused {
                    Button {
                        playback.togglePlay()
                    } label: {
                        Image(systemName: "play.fill")
                            .font(.system(size: 28, weight: .semibold))
                            .foregroundStyle(Color.foundryMatteInk)
                            .frame(width: 66, height: 66)
                            .contentShape(Circle())
                            .foundryMediaGlass(Circle(), tintOpacity: 0.32)
                    }
                    .buttonStyle(FoundryTactileButtonStyle())
                    .accessibilityLabel("Play video")
                }
            }
            .frame(maxWidth: isRegular ? FoundryMetrics.mediaStageMaxWidth : .infinity)
            .clipShape(RoundedRectangle(cornerRadius: isRegular ? 12 : 0, style: .continuous))
            .padding(.horizontal, isRegular ? 24 : 0)
            .padding(.vertical, isRegular ? 12 : 0)
            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }

    private func audioPlate(_ media: MediaScreenState) -> some View {
        VStack(spacing: 10) {
            RoundedRectangle(cornerRadius: 26, style: .continuous)
                .fill(Color.foundryMatteInk.opacity(0.07))
                .overlay(
                    RoundedRectangle(cornerRadius: 26, style: .continuous)
                        .stroke(Color.foundryMatteRim.opacity(0.55), lineWidth: 1)
                )
                .frame(width: 112, height: 112)
                .overlay(
                    Image(systemName: "music.note")
                        .font(.system(size: 46, weight: .medium))
                        .foregroundStyle(Color.foundryMatteAccent)
                )
                .padding(.bottom, 6)
                .accessibilityHidden(true)
            Text(audioTitle(media))
                .font(FoundryType.display(32, weight: .semibold, relativeTo: .title))
                .foregroundStyle(Color.foundryMatteInk)
                .multilineTextAlignment(.center)
                .lineLimit(2)
                .minimumScaleFactor(0.7)
            Text(audioMeta(media))
                .font(FoundryType.mono(11.5, relativeTo: .caption))
                .tracking(0.1)
                .foregroundStyle(Color.foundryMatteInkSecondary)
        }
        .padding(20)
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(audioTitle(media)), \(audioMeta(media))")
    }

    private func audioTitle(_ media: MediaScreenState) -> String {
        let raw = media.filename as NSString
        let base = raw.deletingPathExtension
        return base.isEmpty ? media.filename : base
    }

    private func audioMeta(_ media: MediaScreenState) -> String {
        let ext = (media.filename as NSString).pathExtension.uppercased()
        return ext.isEmpty ? "Audio" : "\(ext) · Audio"
    }
}

// MARK: - Playback state + bottom transport bar

final class MediaPlaybackModel: ObservableObject {
    @Published private(set) var currentTime: Double = 0
    @Published private(set) var duration: Double = 0
    @Published private(set) var isPlaying = false
    @Published private(set) var isPaused = false
    @Published private(set) var streamMeta = ""

    private weak var player: AVPlayer?
    private var timeObserver: Any?
    private var statusObservation: NSKeyValueObservation?
    private var durationObservation: NSKeyValueObservation?
    private var endObserver: NSObjectProtocol?
    private var itemIdentity: ObjectIdentifier?

    deinit {
        teardownObservers()
    }

    func attach(to newPlayer: AVPlayer, isVideo: Bool) {
        if player === newPlayer { return }
        detach()
        player = newPlayer
        streamMeta = isVideo ? "HLS" : "Audio"

        let interval = CMTime(seconds: 0.25, preferredTimescale: 600)
        timeObserver = newPlayer.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] time in
            self?.updateTime(time)
        }
        statusObservation = newPlayer.observe(\.timeControlStatus, options: [.new]) { [weak self] player, _ in
            let playing = player.timeControlStatus == .playing
            let paused = player.timeControlStatus == .paused
            DispatchQueue.main.async {
                self?.isPlaying = playing
                self?.isPaused = paused
            }
        }
        if let item = newPlayer.currentItem {
            observeDuration(of: item)
            loadStreamMetadata(for: item, isVideo: isVideo)
            endObserver = NotificationCenter.default.addObserver(
                forName: .AVPlayerItemDidPlayToEndTime,
                object: item,
                queue: .main
            ) { [weak self] _ in
                self?.isPlaying = false
                self?.isPaused = true
            }
        }
    }

    func togglePlay() {
        guard let player else { return }
        if player.timeControlStatus == .playing {
            player.pause()
        } else {
            if duration > 0, currentTime >= duration - 0.15 {
                seek(to: 0)
            }
            player.play()
        }
    }

    func skip(by delta: Double) {
        guard duration > 0 else { return }
        seek(to: min(max(currentTime + delta, 0), duration))
    }

    func seek(to seconds: Double) {
        guard let player else { return }
        let upper = duration > 0 ? duration : max(seconds, 0)
        let clamped = min(max(seconds, 0), upper)
        currentTime = clamped
        let time = CMTime(seconds: clamped, preferredTimescale: 600)
        player.seek(to: time, toleranceBefore: .zero, toleranceAfter: .zero)
    }

    func detach() {
        teardownObservers()
        player = nil
        itemIdentity = nil
        currentTime = 0
        duration = 0
        isPlaying = false
        isPaused = false
        streamMeta = ""
    }

    private func updateTime(_ time: CMTime) {
        let seconds = CMTimeGetSeconds(time)
        guard seconds.isFinite, seconds >= 0 else { return }
        currentTime = seconds
        if duration <= 0, let item = player?.currentItem {
            let itemDuration = CMTimeGetSeconds(item.duration)
            if itemDuration.isFinite, itemDuration > 0 {
                duration = itemDuration
            }
        }
    }

    private func observeDuration(of item: AVPlayerItem) {
        durationObservation?.invalidate()
        let id = ObjectIdentifier(item)
        itemIdentity = id
        let seconds = CMTimeGetSeconds(item.duration)
        if seconds.isFinite, seconds > 0 {
            duration = seconds
        }
        durationObservation = item.observe(\.duration, options: [.new]) { [weak self] item, _ in
            let value = CMTimeGetSeconds(item.duration)
            DispatchQueue.main.async {
                guard let self, self.itemIdentity == id, value.isFinite, value > 0 else { return }
                self.duration = value
            }
        }
    }

    private func loadStreamMetadata(for item: AVPlayerItem, isVideo: Bool) {
        let itemIdentifier = ObjectIdentifier(item)
        let asset = item.asset
        Task { [weak self] in
            if isVideo {
                let tracks = (try? await asset.loadTracks(withMediaType: .video)) ?? []
                if let track = tracks.first,
                   let size = try? await track.load(.naturalSize),
                   let transform = try? await track.load(.preferredTransform) {
                    let displayed = size.applying(transform)
                    let shortSide = Int(min(abs(displayed.width), abs(displayed.height)).rounded())
                    if shortSide > 0 {
                        let text = "HLS · \(shortSide)p"
                        DispatchQueue.main.async {
                            guard let self, self.itemIdentity == itemIdentifier else { return }
                            self.streamMeta = text
                        }
                    }
                }
            } else {
                let tracks = (try? await asset.loadTracks(withMediaType: .audio)) ?? []
                if let track = tracks.first,
                   let rate = try? await track.load(.estimatedDataRate),
                   rate > 0 {
                    let kbps = Int((rate / 1000).rounded())
                    if kbps > 0 {
                        let text = "Audio · \(kbps) kbps"
                        DispatchQueue.main.async {
                            guard let self, self.itemIdentity == itemIdentifier else { return }
                            self.streamMeta = text
                        }
                    }
                }
            }
        }
    }

    private func teardownObservers() {
        if let timeObserver, let player {
            player.removeTimeObserver(timeObserver)
        }
        timeObserver = nil
        statusObservation?.invalidate()
        statusObservation = nil
        durationObservation?.invalidate()
        durationObservation = nil
        if let endObserver {
            NotificationCenter.default.removeObserver(endObserver)
        }
        endObserver = nil
    }
}

struct MediaControlsBar: View {
    let media: MediaScreenState
    @ObservedObject var playback: MediaPlaybackModel
    @State private var scrubFraction: Double?

    private var metaText: String {
        playback.streamMeta.isEmpty ? (media.isVideo ? "HLS" : "Audio") : playback.streamMeta
    }

    private var progressFraction: Double {
        guard playback.duration > 0 else { return 0 }
        return min(max(playback.currentTime / playback.duration, 0), 1)
    }

    private var displayedTime: Double {
        if let scrubFraction, playback.duration > 0 {
            return scrubFraction * playback.duration
        }
        return playback.currentTime
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack(alignment: .firstTextBaseline, spacing: 12) {
                Text(media.filename)
                    .font(.system(size: 14.5, weight: .semibold))
                    .foregroundStyle(Color.foundryMatteInk)
                    .lineLimit(1)
                    .truncationMode(.middle)
                Spacer(minLength: 8)
                Text(metaText)
                    .font(FoundryType.mono(11, weight: .regular, relativeTo: .caption))
                    .foregroundStyle(Color.foundryMatteInkSecondary)
                    .lineLimit(1)
            }
            .padding(.bottom, 10)

            HStack(spacing: 10) {
                Text(formatPlaybackTime(displayedTime))
                    .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                    .foregroundStyle(Color.foundryMatteInkSecondary)
                    .monospacedDigit()
                scrubTrack
                Text(formatPlaybackTime(playback.duration))
                    .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                    .foregroundStyle(Color.foundryMatteInkSecondary)
                    .monospacedDigit()
            }

            HStack(spacing: 18) {
                skipButton(delta: -10)
                playPauseButton
                skipButton(delta: 10)
            }
            .padding(.top, 8)
        }
        .padding(.horizontal, 14)
        .padding(.vertical, 12)
        .foundryMediaGlass(RoundedRectangle(cornerRadius: 22, style: .continuous), tintOpacity: 0.5)
    }

    private var scrubTrack: some View {
        GeometryReader { geometry in
            let width = max(geometry.size.width, 1)
            let fraction = scrubFraction ?? progressFraction
            let knobX = min(max(6, width * fraction), max(width - 6, 6))
            ZStack(alignment: .leading) {
                Capsule()
                    .fill(Color.foundryMatteInk.opacity(0.20))
                    .frame(height: 6)
                Capsule()
                    .fill(Color.foundryMatteAccent)
                    .frame(width: max(width * fraction, 0), height: 6)
                Circle()
                    .fill(Color.foundryMatteInk)
                    .frame(width: 12, height: 12)
                    .position(x: knobX, y: geometry.size.height / 2)
                    .shadow(color: .black.opacity(0.45), radius: 2, x: 0, y: 1)
            }
            .frame(maxHeight: .infinity)
            .contentShape(Rectangle())
            .gesture(
                DragGesture(minimumDistance: 0)
                    .onChanged { value in
                        guard playback.duration > 0 else { return }
                        scrubFraction = min(max(Double(value.location.x / width), 0), 1)
                    }
                    .onEnded { value in
                        guard playback.duration > 0 else {
                            scrubFraction = nil
                            return
                        }
                        let fraction = min(max(Double(value.location.x / width), 0), 1)
                        scrubFraction = nil
                        playback.seek(to: fraction * playback.duration)
                    }
            )
        }
        .frame(height: 28)
        .accessibilityElement()
        .accessibilityLabel("Playback position")
        .accessibilityValue("\(formatPlaybackTime(displayedTime)) of \(formatPlaybackTime(playback.duration))")
        .accessibilityAdjustableAction { direction in
            switch direction {
            case .increment: playback.skip(by: 10)
            case .decrement: playback.skip(by: -10)
            @unknown default: break
            }
        }
    }

    private func skipButton(delta: Double) -> some View {
        let isBack = delta < 0
        return Button {
            playback.skip(by: delta)
        } label: {
            Image(systemName: isBack ? "gobackward.10" : "goforward.10")
                .font(.system(size: 20, weight: .medium))
                .foregroundStyle(Color.foundryMatteInk)
                .frame(width: 44, height: 44)
                .contentShape(Circle())
        }
        .buttonStyle(FoundryTactileButtonStyle())
        .accessibilityLabel(isBack ? "Back 10 seconds" : "Forward 10 seconds")
    }

    private var playPauseButton: some View {
        Button {
            playback.togglePlay()
        } label: {
            Image(systemName: playback.isPlaying ? "pause.fill" : "play.fill")
                .font(.system(size: 22, weight: .semibold))
                .foregroundStyle(Color.foundryMatteOnAccent)
                .frame(width: 52, height: 52)
                .background(Circle().fill(Color.foundryMatteAccent))
                .shadow(color: .black.opacity(0.3), radius: 6, x: 0, y: 4)
        }
        .buttonStyle(FoundryTactileButtonStyle())
        .accessibilityLabel(playback.isPlaying ? "Pause" : "Play")
    }
}

private func formatPlaybackTime(_ seconds: Double) -> String {
    guard seconds.isFinite, seconds > 0 else { return "0:00" }
    let total = Int(seconds.rounded(.down))
    let hours = total / 3600
    let minutes = (total % 3600) / 60
    let secs = total % 60
    if hours > 0 {
        return String(format: "%d:%02d:%02d", hours, minutes, secs)
    }
    return String(format: "%d:%02d", minutes, secs)
}

/// Wraps `AVPlayerViewController` so playback uses the system player for rendering,
/// Picture-in-Picture and rotation while the app supplies the visible transport bar.
struct AVPlayerViewControllerRepresentable: UIViewControllerRepresentable {
    let player: AVPlayer

    func makeUIViewController(context: Context) -> AVPlayerViewController {
        let controller = AVPlayerViewController()
        controller.player = player
        controller.showsPlaybackControls = false
        controller.allowsPictureInPicturePlayback = true
        controller.canStartPictureInPictureAutomaticallyFromInline = true
        controller.updatesNowPlayingInfoCenter = true
        controller.videoGravity = .resizeAspect
        controller.view.backgroundColor = UIColor(named: "FoundryMatte") ?? .black
        return controller
    }

    func updateUIViewController(_ uiViewController: AVPlayerViewController, context: Context) {
        if uiViewController.player !== player {
            uiViewController.player = player
        }
    }
}

// MARK: - Shared dark matte button

private func matteTopButton(
    systemImage: String,
    label: String,
    tint: Color = .foundryMatteInk,
    action: @escaping () -> Void
) -> some View {
    Button(action: action) {
        Image(systemName: systemImage)
            .font(.system(size: 16, weight: .semibold))
            .foregroundStyle(tint)
            .frame(width: 44, height: 44)
            .contentShape(Circle())
            .foundryMediaGlass(Circle())
    }
    .buttonStyle(FoundryTactileButtonStyle())
    .accessibilityLabel(label)
}
