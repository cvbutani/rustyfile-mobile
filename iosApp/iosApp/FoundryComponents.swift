import SwiftUI
import UIKit
import Shared

// MARK: - File kinds and action targets

/// Visual + behavioural classification of a file for Foundry type tiles and actions.
enum FoundryFileKind: String {
    case folder
    case text
    case image
    case video
    case audio
    case archive
    case file

    private static let textMimeParts = ["json", "xml", "javascript", "yaml", "toml"]
    private static let textExtensions: Set<String> = [
        "txt", "md", "markdown", "toml", "json", "yaml", "yml", "xml", "js", "mjs", "cjs",
        "ts", "tsx", "jsx", "css", "scss", "html", "htm", "csv", "tsv", "log", "ini", "cfg",
        "conf", "env", "sh", "bash", "zsh", "bat", "ps1", "rs", "kt", "kts", "swift", "py",
        "rb", "go", "java", "c", "h", "cpp", "hpp", "sql",
    ]
    private static let imageExtensions: Set<String> = [
        "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "tif", "tiff",
    ]
    private static let videoExtensions: Set<String> = ["mp4", "mov", "m4v", "webm", "mkv", "avi"]
    private static let audioExtensions: Set<String> = ["mp3", "m4a", "wav", "aac", "flac", "ogg", "opus", "aiff"]
    private static let archiveExtensions: Set<String> = ["zip", "tar", "gz", "tgz", "bz2", "xz", "7z", "rar"]

    /// Mirrors the shared `FileKinds` heuristics (text → image → video → audio) and then
    /// falls back to the file extension when the server omits a MIME type.
    static func classify(name: String, isDir: Bool, mimeType: String?) -> FoundryFileKind {
        if isDir { return .folder }
        let mime = (mimeType ?? "").lowercased()
        if !mime.isEmpty {
            if mime.hasPrefix("text/") || textMimeParts.contains(where: { mime.contains($0) }) { return .text }
            if mime.hasPrefix("image/") { return .image }
            if mime.hasPrefix("video/") { return .video }
            if mime.hasPrefix("audio/") { return .audio }
            if isArchiveMime(mime) || isExtractableArchiveName(name) || hasArchiveExtension(name) { return .archive }
        }
        let ext = fileExtension(name)
        if textExtensions.contains(ext) { return .text }
        if imageExtensions.contains(ext) { return .image }
        if videoExtensions.contains(ext) { return .video }
        if audioExtensions.contains(ext) { return .audio }
        if isExtractableArchiveName(name) || hasArchiveExtension(name) { return .archive }
        return .file
    }

    static func isExtractableArchiveName(_ name: String) -> Bool {
        let lower = name.lowercased()
        return lower.hasSuffix(".zip") || lower.hasSuffix(".tar.gz") || lower.hasSuffix(".tgz")
    }

    static func hasArchiveExtension(_ name: String) -> Bool {
        archiveExtensions.contains(fileExtension(name))
    }

    private static func isArchiveMime(_ mime: String) -> Bool {
        mime.contains("zip") || mime.contains("gzip") || mime.contains("tar") || mime.contains("compressed") || mime.contains("x-7z") || mime.contains("rar")
    }

    private static func fileExtension(_ name: String) -> String {
        guard let dot = name.lastIndex(of: "."), dot < name.index(before: name.endIndex) else { return "" }
        return String(name[name.index(after: dot)...]).lowercased()
    }

    var typeLabel: String {
        switch self {
        case .folder: return "Folder"
        case .text: return "Text"
        case .image: return "Image"
        case .video: return "Video"
        case .audio: return "Audio"
        case .archive: return "Archive"
        case .file: return "File"
        }
    }

    var symbolName: String {
        switch self {
        case .folder: return "folder"
        case .text: return "doc.text"
        case .image: return "photo"
        case .video: return "film"
        case .audio: return "music.note"
        case .archive: return "archivebox"
        case .file: return "doc"
        }
    }

    var tileForeground: Color {
        switch self {
        case .folder: return .foundryAccent
        case .image: return .foundryOk
        default: return .foundryInkSecondary
        }
    }

    var tileBackground: Color {
        switch self {
        case .folder: return .foundryAccentTint
        case .image: return .foundryOkTint
        default: return .foundrySurface
        }
    }

    var tileBorder: Color {
        switch self {
        case .folder, .image: return .clear
        default: return .foundryRule
        }
    }
}

/// Value snapshot of a row that the action sheet can act on.
struct FileActionTarget: Identifiable, Equatable {
    let name: String
    let path: String
    let isDir: Bool
    let size: Int64
    let mimeType: String?
    let modified: String

    var id: String { path }

    init(name: String, path: String, isDir: Bool, size: Int64, mimeType: String?, modified: String) {
        self.name = name
        self.path = path
        self.isDir = isDir
        self.size = size
        self.mimeType = mimeType
        self.modified = modified
    }

    init(entry: FileEntryDto) {
        self.init(
            name: entry.name,
            path: entry.path,
            isDir: entry.isDir,
            size: entry.size,
            mimeType: entry.mimeType,
            modified: entry.modified
        )
    }

    init(hit: SearchHitDto) {
        self.init(
            name: hit.name,
            path: hit.path,
            isDir: hit.isDir,
            size: hit.size,
            mimeType: hit.mimeType,
            modified: hit.modified
        )
    }

    var kind: FoundryFileKind {
        FoundryFileKind.classify(name: name, isDir: isDir, mimeType: mimeType)
    }

    var isExtractable: Bool {
        !isDir && FoundryFileKind.isExtractableArchiveName(name)
    }

    /// Office/PDF documents that Quick Look can preview (or another app can open).
    var isDocument: Bool {
        guard !isDir else { return false }
        guard let dot = name.lastIndex(of: "."), dot < name.index(before: name.endIndex) else {
            return false
        }
        let ext = String(name[name.index(after: dot)...]).lowercased()
        return [
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "odt", "ods", "odp", "rtf", "pages", "numbers", "key",
        ].contains(ext)
    }

    var typeLabel: String { kind.typeLabel }

    /// `size · type · modified` for files, `Folder · modified` (or `Empty folder`) for folders.
    var metaLine: String {
        if isDir {
            return modified.isEmpty ? "Folder" : "Folder · \(modified)"
        }
        let sizeText = formatBytes(size)
        return modified.isEmpty ? "\(sizeText) · \(typeLabel)" : "\(sizeText) · \(typeLabel) · \(modified)"
    }

    /// Metadata line used in search results: `size · path` (folders: `Folder · path`).
    var searchMetaLine: String {
        if isDir {
            return "Folder · \(path)"
        }
        return "\(formatBytes(size)) · \(path)"
    }
}

// MARK: - Brand emblem and wordmark

/// Clipped-square emblem with a bottom-right cut corner (DESIGN.md §4).
struct FoundryEmblemShape: Shape {
    var cornerRatio: CGFloat = 0.16
    var cutRatio: CGFloat = 0.28

    func path(in rect: CGRect) -> Path {
        let w = rect.width
        let h = rect.height
        let radius = min(w, h) * cornerRatio
        let points: [CGPoint] = [
            CGPoint(x: rect.minX, y: rect.minY),
            CGPoint(x: rect.maxX, y: rect.minY),
            CGPoint(x: rect.maxX, y: rect.maxY - h * cutRatio),
            CGPoint(x: rect.maxX - w * cutRatio, y: rect.maxY),
            CGPoint(x: rect.minX, y: rect.maxY),
        ]
        var path = Path()
        let start = CGPoint(x: (points[4].x + points[0].x) / 2, y: (points[4].y + points[0].y) / 2)
        path.move(to: start)
        for index in 0..<points.count {
            let current = points[index]
            let next = points[(index + 1) % points.count]
            path.addArc(tangent1End: current, tangent2End: next, radius: radius)
        }
        path.closeSubpath()
        return path
    }
}

struct FoundryEmblem: View {
    var size: CGFloat = 28

    var body: some View {
        ZStack {
            FoundryEmblemShape()
                .fill(Color.foundryAccent)
            Text("R")
                .font(Font(FoundryType.displayUIFont(size: size * 0.64, weight: .bold, textStyle: .headline, maxScale: 1.0)))
                .foregroundStyle(Color.foundryOnAccent)
                .offset(y: -size * 0.02)
            Circle()
                .fill(Color.foundryOnAccent.opacity(0.92))
                .frame(width: max(2, size * 0.1), height: max(2, size * 0.1))
                .position(x: size * 0.76, y: size * 0.24)
        }
        .frame(width: size, height: size)
        .accessibilityHidden(true)
    }
}

struct FoundryWordmark: View {
    var size: CGFloat = 27
    var color: Color = .foundryInk

    var body: some View {
        Text("RUSTYFILES")
            .font(Font(FoundryType.displayUIFont(size: size, weight: .bold, textStyle: .headline, maxScale: 1.2)))
            .tracking(size * 0.045)
            .foregroundStyle(color)
            .lineLimit(1)
            .accessibilityLabel("RustyFiles")
    }
}

// MARK: - Rules and type tiles

struct FoundryRule: View {
    var color: Color = .foundryRule

    var body: some View {
        Rectangle()
            .fill(color)
            .frame(height: 1)
    }
}

struct FoundryTypeTile: View {
    let kind: FoundryFileKind
    var size: CGFloat = FoundryMetrics.tileSize

    private var radius: CGFloat {
        size * (FoundryMetrics.tileRadius / FoundryMetrics.tileSize)
    }

    private var iconSize: CGFloat {
        size * (FoundryMetrics.tileIconSize / FoundryMetrics.tileSize)
    }

    var body: some View {
        RoundedRectangle(cornerRadius: radius, style: .continuous)
            .fill(kind.tileBackground)
            .frame(width: size, height: size)
            .overlay(
                RoundedRectangle(cornerRadius: radius, style: .continuous)
                    .stroke(kind.tileBorder, lineWidth: 1)
            )
            .overlay(
                Image(systemName: kind.symbolName)
                    .font(.system(size: iconSize, weight: .regular))
                    .foregroundStyle(kind.tileForeground)
                    .symbolRenderingMode(.hierarchical)
            )
            .accessibilityHidden(true)
    }
}

// MARK: - Button styles

/// Press feedback for rows, icon buttons and action rows (120 ms, disabled under Reduce Motion).
struct FoundryPressStyle: ButtonStyle {
    var pressedBackground: Color = .foundrySurfaceRaised
    var cornerRadius: CGFloat = 8
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .background(
                RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
                    .fill(configuration.isPressed ? pressedBackground : Color.clear)
            )
            .scaleEffect(configuration.isPressed && !reduceMotion ? 0.992 : 1)
            .animation(reduceMotion ? nil : .easeOut(duration: 0.12), value: configuration.isPressed)
    }
}

/// Tactile feedback for filled/outlined Foundry buttons.
struct FoundryTactileButtonStyle: ButtonStyle {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed && !reduceMotion ? 0.975 : 1)
            .opacity(configuration.isPressed ? 0.88 : 1)
            .animation(reduceMotion ? nil : .easeOut(duration: 0.12), value: configuration.isPressed)
    }
}

struct FoundryIconButton: View {
    let systemImage: String
    let accessibilityLabel: String
    var tint: Color = .foundryInkTertiary
    var size: CGFloat = FoundryMetrics.tap
    var iconSize: CGFloat = 16
    var pressedBackground: Color = .foundrySurfaceRaised
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Image(systemName: systemImage)
                .font(.system(size: iconSize, weight: .medium))
                .foregroundStyle(tint)
                .frame(width: size, height: size)
                .contentShape(Rectangle())
        }
        .buttonStyle(FoundryPressStyle(pressedBackground: pressedBackground, cornerRadius: size / 2))
        .accessibilityLabel(accessibilityLabel)
    }
}

/// Foundry filled / outlined / tonal / text button.
struct FoundryButton: View {
    enum Variant {
        case primary
        case secondary
        case tonal
        case text
        case dangerText
        case mattePrimary
        case matteSecondary
    }

    let title: String
    var systemImage: String? = nil
    var variant: Variant = .primary
    var isLoading: Bool = false
    var fullWidth: Bool = false
    var minHeight: CGFloat = 48
    var horizontalPadding: CGFloat = 20
    let action: () -> Void

    @Environment(\.isEnabled) private var isEnabled

    var body: some View {
        Button(action: action) {
            HStack(spacing: 8) {
                if isLoading {
                    ProgressView()
                        .progressViewStyle(.circular)
                        .tint(foreground)
                } else if let systemImage {
                    Image(systemName: systemImage)
                        .font(.system(size: 14, weight: .semibold))
                }
                Text(title)
                    .font(.callout.weight(.semibold))
                    .lineLimit(1)
                    .minimumScaleFactor(0.85)
            }
            .foregroundStyle(foreground)
            .frame(maxWidth: fullWidth ? .infinity : nil)
            .frame(minHeight: minHeight)
            .padding(.horizontal, horizontalPadding)
            .background(background)
            .overlay(border)
            .contentShape(RoundedRectangle(cornerRadius: FoundryMetrics.buttonRadius, style: .continuous))
            .opacity(isEnabled ? 1 : 0.42)
        }
        .buttonStyle(FoundryTactileButtonStyle())
        .accessibilityLabel(title)
    }

    @ViewBuilder
    private var background: some View {
        switch variant {
        case .primary:
            RoundedRectangle(cornerRadius: FoundryMetrics.buttonRadius, style: .continuous)
                .fill(Color.foundryAccent)
        case .secondary:
            RoundedRectangle(cornerRadius: FoundryMetrics.buttonRadius, style: .continuous)
                .fill(Color.clear)
        case .tonal:
            RoundedRectangle(cornerRadius: FoundryMetrics.buttonRadius, style: .continuous)
                .fill(Color.foundryAccentTint)
        case .text, .dangerText:
            Color.clear
        case .mattePrimary:
            RoundedRectangle(cornerRadius: FoundryMetrics.buttonRadius, style: .continuous)
                .fill(Color.foundryMatteAccent)
        case .matteSecondary:
            RoundedRectangle(cornerRadius: FoundryMetrics.buttonRadius, style: .continuous)
                .fill(Color.clear)
        }
    }

    @ViewBuilder
    private var border: some View {
        switch variant {
        case .secondary:
            RoundedRectangle(cornerRadius: FoundryMetrics.buttonRadius, style: .continuous)
                .stroke(Color.foundryRuleStrong, lineWidth: 1)
        case .matteSecondary:
            RoundedRectangle(cornerRadius: FoundryMetrics.buttonRadius, style: .continuous)
                .stroke(Color.foundryMatteRim, lineWidth: 1)
        default:
            EmptyView()
        }
    }

    private var foreground: Color {
        switch variant {
        case .primary: return .foundryOnAccent
        case .secondary: return .foundryInk
        case .tonal: return .foundryAccent
        case .text: return .foundryInkSecondary
        case .dangerText: return .foundryDanger
        case .mattePrimary: return .foundryMatteOnAccent
        case .matteSecondary: return .foundryMatteInk
        }
    }
}

// MARK: - Solid field style (content layer — never glassed)

struct FoundryFieldStyle: ViewModifier {
    let focused: Bool
    var minHeight: CGFloat = FoundryMetrics.searchHeight
    var radius: CGFloat = FoundryMetrics.fieldRadius

    func body(content: Content) -> some View {
        content
            .padding(.horizontal, 10)
            .frame(minHeight: minHeight)
            .background(
                RoundedRectangle(cornerRadius: radius, style: .continuous)
                    .fill(Color.foundrySurface)
            )
            .overlay(
                RoundedRectangle(cornerRadius: radius, style: .continuous)
                    .stroke(focused ? Color.foundryAccent : Color.foundryRule, lineWidth: focused ? 1.5 : 1)
            )
            .background(
                RoundedRectangle(cornerRadius: radius + 3, style: .continuous)
                    .stroke(Color.foundryAccentTint, lineWidth: focused ? 3 : 0)
                    .padding(.horizontal, -3)
                    .padding(.vertical, -3)
            )
            .contentShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
    }
}

extension View {
    func foundryField(focused: Bool, minHeight: CGFloat = FoundryMetrics.searchHeight, radius: CGFloat = FoundryMetrics.fieldRadius) -> some View {
        modifier(FoundryFieldStyle(focused: focused, minHeight: minHeight, radius: radius))
    }
}

// MARK: - Ledger header and rows

struct FoundryLedgerHeader: View {
    let label: String
    var trailing: String? = nil
    var leadingInset: CGFloat = FoundryMetrics.gutter
    var trailingInset: CGFloat = FoundryMetrics.gutter

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 10) {
            Text(label)
                .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                .tracking(0.9)
                .textCase(.uppercase)
                .foregroundStyle(Color.foundryInkSecondary)
                .lineLimit(1)
            Spacer(minLength: 8)
            if let trailing {
                Text(trailing)
                    .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                    .tracking(0.9)
                    .textCase(.uppercase)
                    .foregroundStyle(Color.foundryInkTertiary)
                    .lineLimit(1)
                    .truncationMode(.middle)
            }
        }
        .padding(.leading, leadingInset)
        .padding(.trailing, trailingInset)
        .padding(.top, 12)
        .padding(.bottom, 6)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }
}

/// Files ledger row: type tile, basename, metadata, favourite pip, folder chevron, row menu.
struct FoundryLedgerRow: View {
    let kind: FoundryFileKind
    let name: String
    let meta: String
    var highlightQuery: String = ""
    /// Matched content excerpt shown under the metadata line.
    var snippet: AttributedString? = nil
    var thumbnail: ThumbnailRequest? = nil
    var isFavourite: Bool = false
    var showsChevron: Bool = false
    var minHeight: CGFloat = FoundryMetrics.rowMinHeightPhone
    var leadingInset: CGFloat = FoundryMetrics.gutter
    var trailingInset: CGFloat = 2
    /// Non-nil while selecting: shows a checkmark and hides the menu.
    var selected: Bool? = nil
    let onTap: () -> Void
    let onMenu: () -> Void

    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    private var nameLineLimit: Int { dynamicTypeSize.isAccessibilitySize ? 2 : 1 }

    private var accessibilityText: String {
        var text = "\(name), \(kind.typeLabel), \(meta)"
        if isFavourite { text += ", favourite" }
        if let snippet { text += ", \(String(snippet.characters))" }
        return text
    }

    var body: some View {
        HStack(spacing: 0) {
            Button(action: onTap) {
                HStack(spacing: 11) {
                    if let selected {
                        SelectionMark(selected: selected)
                    }
                    FoundryThumbnailTile(kind: kind, size: FoundryMetrics.tileSize, request: thumbnail)
                    VStack(alignment: .leading, spacing: 3) {
                        HStack(spacing: 6) {
                            Text(foundryHighlighted(name, query: highlightQuery, baseColor: .foundryInk))
                                .font(.body.weight(.semibold))
                                .lineLimit(nameLineLimit)
                                .multilineTextAlignment(.leading)
                            if isFavourite {
                                Image(systemName: "star.fill")
                                    .font(.system(size: 11, weight: .semibold))
                                    .foregroundStyle(Color.foundryAccent)
                                    .accessibilityHidden(true)
                            }
                        }
                        Text(foundryHighlighted(meta, query: highlightQuery, baseColor: .foundryInkSecondary))
                            .font(FoundryType.mono(11, relativeTo: .caption))
                            .lineLimit(nameLineLimit)
                            .truncationMode(.middle)
                            .multilineTextAlignment(.leading)
                        if let snippet {
                            Text(snippet)
                                .font(.footnote)
                                .lineLimit(dynamicTypeSize.isAccessibilitySize ? 4 : 2)
                                .multilineTextAlignment(.leading)
                        }
                    }
                    .padding(.vertical, snippet == nil ? 0 : 6)
                    .frame(maxWidth: .infinity, alignment: .leading)

                    if showsChevron && selected == nil {
                        Image(systemName: "chevron.right")
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundStyle(Color.foundryInkTertiary)
                            .accessibilityHidden(true)
                    }
                }
                .padding(.leading, leadingInset)
                .padding(.trailing, 4)
                .frame(minHeight: minHeight)
                .contentShape(Rectangle())
            }
            .buttonStyle(FoundryPressStyle(pressedBackground: .foundrySurface, cornerRadius: 0))
            .accessibilityElement(children: .combine)
            .accessibilityLabel(accessibilityText)
            .accessibilityAddTraits(selected == true ? [.isSelected] : [])

            if selected == nil {
                Button(action: onMenu) {
                    Image(systemName: "ellipsis")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(Color.foundryInkTertiary)
                        .frame(width: FoundryMetrics.tap, height: FoundryMetrics.tap)
                        .contentShape(Rectangle())
                }
                .buttonStyle(FoundryPressStyle(pressedBackground: .foundrySurfaceRaised, cornerRadius: 22))
                .accessibilityLabel("Actions for \(name)")
                .padding(.trailing, trailingInset)
            }
        }
        .frame(minHeight: minHeight)
        .background(Color.foundryGround)
        .overlay(alignment: .bottom) {
            FoundryRule()
        }
    }
}

/// A Finder-style non-navigating row used by Library (favourites, recent, trash).
struct FoundrySimpleRow<Trailing: View>: View {
    let kind: FoundryFileKind
    let name: String
    let metaLines: [String]
    var minHeight: CGFloat = FoundryMetrics.rowMinHeightPhone
    var leadingInset: CGFloat = FoundryMetrics.gutter
    var trailingInset: CGFloat = 4
    var tappable: Bool = true
    var onTap: (() -> Void)? = nil
    @ViewBuilder var trailing: () -> Trailing

    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    private var lineLimitCount: Int { dynamicTypeSize.isAccessibilitySize ? 2 : 1 }

    var body: some View {
        HStack(spacing: 0) {
            if tappable, let onTap {
                Button(action: onTap) {
                    rowBody
                        .padding(.leading, leadingInset)
                        .padding(.trailing, 4)
                        .frame(minHeight: minHeight)
                        .contentShape(Rectangle())
                }
                .buttonStyle(FoundryPressStyle(pressedBackground: .foundrySurface, cornerRadius: 0))
                .accessibilityElement(children: .combine)
                .accessibilityLabel(accessibilityLabel)
            } else {
                rowBody
                    .padding(.leading, leadingInset)
                    .padding(.trailing, 4)
                    .frame(minHeight: minHeight)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .accessibilityElement(children: .combine)
                    .accessibilityLabel(accessibilityLabel)
            }
            trailing()
                .padding(.trailing, trailingInset)
        }
        .frame(minHeight: minHeight)
        .background(Color.foundryGround)
        .overlay(alignment: .bottom) {
            FoundryRule()
        }
    }

    private var rowBody: some View {
        HStack(spacing: 11) {
            FoundryTypeTile(kind: kind, size: FoundryMetrics.tileSize)
            VStack(alignment: .leading, spacing: 2) {
                Text(name)
                    .font(.body.weight(.semibold))
                    .foregroundStyle(Color.foundryInk)
                    .lineLimit(lineLimitCount)
                    .truncationMode(.middle)
                    .multilineTextAlignment(.leading)
                ForEach(metaLines.indices, id: \.self) { index in
                    Text(metaLines[index])
                        .font(FoundryType.mono(11, relativeTo: .caption))
                        .foregroundStyle(index == 0 ? Color.foundryInkSecondary : Color.foundryInkTertiary)
                        .lineLimit(lineLimitCount)
                        .truncationMode(.middle)
                        .multilineTextAlignment(.leading)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private var accessibilityLabel: String {
        ([name, kind.typeLabel] + metaLines).joined(separator: ", ")
    }
}

// MARK: - Skeletons

struct FoundrySkeletonList: View {
    var rows: Int = 6
    var leadingInset: CGFloat = FoundryMetrics.gutter
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var pulsing = false

    private let widths: [CGFloat] = [0.42, 0.64, 0.52, 0.64, 0.42, 0.52, 0.64]

    var body: some View {
        VStack(spacing: 0) {
            ForEach(0..<rows, id: \.self) { index in
                HStack(spacing: 12) {
                    RoundedRectangle(cornerRadius: FoundryMetrics.tileRadius, style: .continuous)
                        .fill(Color.foundrySurfaceRaised)
                        .frame(width: FoundryMetrics.tileSize, height: FoundryMetrics.tileSize)
                    GeometryReader { geometry in
                        VStack(alignment: .leading, spacing: 8) {
                            RoundedRectangle(cornerRadius: 4, style: .continuous)
                                .fill(Color.foundrySurfaceRaised)
                                .frame(width: geometry.size.width * widths[index % widths.count], height: 11)
                            RoundedRectangle(cornerRadius: 4, style: .continuous)
                                .fill(Color.foundrySurfaceRaised.opacity(0.75))
                                .frame(width: geometry.size.width * 0.30, height: 8)
                        }
                        .frame(maxHeight: .infinity, alignment: .center)
                    }
                    .frame(height: 30)
                }
                .padding(.leading, leadingInset)
                .padding(.trailing, 16)
                .frame(minHeight: FoundryMetrics.rowMinHeightPhone)
                .overlay(alignment: .bottom) {
                    FoundryRule()
                }
            }
        }
        .opacity(reduceMotion ? 0.75 : (pulsing ? 0.55 : 1))
        .animation(reduceMotion ? nil : .easeInOut(duration: 1.4).repeatForever(autoreverses: true), value: pulsing)
        .onAppear {
            if !reduceMotion { pulsing = true }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Loading")
    }
}

// MARK: - Pour Line (signature component, DESIGN.md §5)

enum FoundryPourPhase: Equatable {
    case uploading
    case failed
    case completed
}

struct FoundryPourLine: View {
    let progress: Double
    let phase: FoundryPourPhase
    var compact: Bool = false
    var accessibilityTitle: String = "Upload"

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    private var clamped: Double { max(0, min(1, progress)) }
    private var trackHeight: CGFloat { compact ? 5 : 6 }

    var body: some View {
        GeometryReader { geometry in
            let width = max(0, geometry.size.width)
            let fillWidth = max(2, width * CGFloat(clamped))
            ZStack(alignment: .leading) {
                RoundedRectangle(cornerRadius: 2, style: .continuous)
                    .fill(Color.foundrySurfaceSunken)
                    .frame(width: width, height: trackHeight)

                fill(width: fillWidth)
                    .frame(width: fillWidth, height: max(1, trackHeight - 2))
                    .clipShape(RoundedRectangle(cornerRadius: 2, style: .continuous))

                if phase == .uploading {
                    meniscus
                        .position(x: min(max(1, fillWidth), width), y: trackHeight / 2)
                }

                ticks(width: width)
            }
            .frame(width: width, height: trackHeight, alignment: .leading)
        }
        .frame(height: trackHeight)
        .animation(reduceMotion ? nil : .linear(duration: 0.45), value: clamped)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(accessibilityTitle)
        .accessibilityValue("\(Int((clamped * 100).rounded())) percent")
    }

    @ViewBuilder
    private func fill(width: CGFloat) -> some View {
        switch phase {
        case .completed:
            RoundedRectangle(cornerRadius: 2, style: .continuous)
                .fill(Color.foundryOk)
        case .failed:
            RoundedRectangle(cornerRadius: 2, style: .continuous)
                .fill(Color.foundryDanger)
        case .uploading:
            if reduceMotion {
                RoundedRectangle(cornerRadius: 2, style: .continuous)
                    .fill(Color.foundryAccent)
            } else {
                TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { timeline in
                    let period = 2.4
                    let t = timeline.date.timeIntervalSinceReferenceDate.truncatingRemainder(dividingBy: period) / period
                    let bandWidth = max(18, width * 0.45)
                    let travel = width + bandWidth
                    let offset = -bandWidth + travel * CGFloat(t)
                    ZStack(alignment: .leading) {
                        Color.foundryAccent
                        LinearGradient(
                            colors: [
                                Color.foundryPourHeat.opacity(0),
                                Color.foundryPourHeat.opacity(0.85),
                                Color.foundryPourHeat.opacity(0),
                            ],
                            startPoint: .leading,
                            endPoint: .trailing
                        )
                        .frame(width: bandWidth)
                        .offset(x: offset)
                    }
                    .frame(width: width, height: max(1, trackHeight - 2), alignment: .leading)
                    .clipped()
                }
            }
        }
    }

    private var meniscus: some View {
        RoundedRectangle(cornerRadius: 1, style: .continuous)
            .fill(Color.foundryPourMeniscus)
            .frame(width: 2, height: trackHeight + 6)
            .overlay(
                RoundedRectangle(cornerRadius: 1, style: .continuous)
                    .stroke(Color.foundryAccent, lineWidth: 1)
            )
    }

    private func ticks(width: CGFloat) -> some View {
        ZStack(alignment: .leading) {
            ForEach([0.25, 0.5, 0.75], id: \.self) { fraction in
                Rectangle()
                    .fill(Color.foundryRuleStrong.opacity(0.75))
                    .frame(width: 1, height: trackHeight + 4)
                    .offset(x: width * CGFloat(fraction) - 0.5)
            }
        }
        .frame(width: width, height: trackHeight + 4, alignment: .leading)
        .accessibilityHidden(true)
    }
}

// MARK: - Upload state helpers (derived from `String(describing:)` for SKIE safety)

enum FoundryUploadPhase: Equatable {
    case uploading
    case failed
    case completed
    case other(String)

    var pourPhase: FoundryPourPhase? {
        switch self {
        case .uploading: return .uploading
        case .failed: return .failed
        case .completed: return .completed
        case .other: return nil
        }
    }
}

func foundryUploadPhase(_ state: UploadState) -> FoundryUploadPhase {
    let raw = String(describing: state).lowercased()
    if raw.contains("uploading") || raw.contains("queued") { return .uploading }
    if raw.contains("fail") { return .failed }
    if raw.contains("completed") { return .completed }
    if raw.contains("paused") { return .other("Paused") }
    if raw.contains("cancel") { return .other("Canceled") }
    return .other(String(describing: state))
}

func foundryUploadIsQueued(_ state: UploadState) -> Bool {
    String(describing: state).lowercased().contains("queued")
}

func foundryUploadPercent(_ task: UploadTask) -> Int {
    max(0, min(100, Int((Double(task.progress) * 100).rounded())))
}

// MARK: - Download state helpers (derived from `String(describing:)` for SKIE safety)

enum FoundryDownloadPhase: Equatable {
    case active
    case failed
    case completed
}

func foundryDownloadPhase(_ state: DownloadState) -> FoundryDownloadPhase {
    let raw = String(describing: state).lowercased()
    if raw.contains("fail") { return .failed }
    if raw.contains("complete") { return .completed }
    return .active
}

func foundryDownloadIsQueued(_ task: DownloadTask) -> Bool {
    String(describing: task.state).lowercased().contains("queued")
}

// MARK: - Upload ticker (compact Pour Line on Files)

struct FoundryUploadTicker: View {
    let task: UploadTask
    let additionalCount: Int
    let onTap: () -> Void

    private var progress: Double {
        max(0, min(1, Double(task.progress)))
    }

    private var percent: Int {
        Int((progress * 100).rounded())
    }

    private var title: String {
        let extra = additionalCount > 0 ? " +\(additionalCount) more" : ""
        return "Uploading \(task.filename)\(extra)"
    }

    var body: some View {
        Button(action: onTap) {
            HStack(spacing: 10) {
                RoundedRectangle(cornerRadius: 7, style: .continuous)
                    .fill(Color.foundryAccentTint)
                    .frame(width: 30, height: 30)
                    .overlay(
                        Image(systemName: "arrow.up.to.line")
                            .font(.system(size: 13, weight: .semibold))
                            .foregroundStyle(Color.foundryAccent)
                    )
                VStack(alignment: .leading, spacing: 6) {
                    HStack(alignment: .firstTextBaseline, spacing: 8) {
                        Text(title)
                            .font(.footnote.weight(.medium))
                            .foregroundStyle(Color.foundryInk)
                            .lineLimit(1)
                            .truncationMode(.middle)
                        Spacer(minLength: 4)
                        Text("\(percent)%")
                            .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                            .foregroundStyle(Color.foundryAccent)
                    }
                    FoundryPourLine(
                        progress: progress,
                        phase: .uploading,
                        compact: true,
                        accessibilityTitle: "Uploading \(task.filename)"
                    )
                }
                Image(systemName: "chevron.right")
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundStyle(Color.foundryInkTertiary)
                    .accessibilityHidden(true)
            }
            .padding(.leading, 10)
            .padding(.trailing, 8)
            .padding(.vertical, 10)
            .background(
                RoundedRectangle(cornerRadius: 10, style: .continuous)
                    .fill(Color.foundrySurface)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 10, style: .continuous)
                    .stroke(Color.foundryRule, lineWidth: 1)
            )
            .contentShape(RoundedRectangle(cornerRadius: 10, style: .continuous))
        }
        .buttonStyle(FoundryTactileButtonStyle())
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(title), \(percent) percent. Open Transfers")
    }
}

// MARK: - Library stats strip and Transfers summary strip

struct FoundryStatsStrip: View {
    let stats: SystemStatsDto
    let trashCount: Int

    var body: some View {
        HStack(spacing: 0) {
            cell(
                label: "Files",
                value: "\(stats.files) · \(formatBytes(stats.totalBytes))",
                showDivider: true
            )
            cell(
                label: "Trash",
                value: "\(trashCount) \(trashCount == 1 ? "item" : "items") · \(formatBytes(stats.trashBytes))",
                showDivider: true
            )
            cell(
                label: "Versions",
                value: "\(stats.versionEntries) · \(formatBytes(stats.versionsBytes))",
                showDivider: false
            )
        }
        .background(Color.foundrySurface)
        .overlay(alignment: .top) { FoundryRule() }
        .overlay(alignment: .bottom) { FoundryRule() }
    }

    private func cell(label: String, value: String, showDivider: Bool) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(label)
                .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                .tracking(0.55)
                .textCase(.uppercase)
                .foregroundStyle(Color.foundryInkSecondary)
                .lineLimit(1)
            Text(value)
                .font(FoundryType.mono(13, weight: .medium, relativeTo: .footnote))
                .foregroundStyle(Color.foundryInk)
                .lineLimit(1)
                .truncationMode(.tail)
                .minimumScaleFactor(0.8)
        }
        .padding(.leading, 12)
        .padding(.trailing, 6)
        .padding(.vertical, 8)
        .frame(maxWidth: .infinity, alignment: .leading)
        // The divider overlays the cell instead of being a flexible HStack child:
        // a `.frame(maxHeight: .infinity)` rule inside a VStack made the whole
        // strip expand and swallow half the Library screen.
        .overlay(alignment: .trailing) {
            if showDivider {
                Rectangle()
                    .fill(Color.foundryRule)
                    .frame(width: 1)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(label): \(value)")
    }
}

/// Server disk usage: a ticked level plus free and total figures.
struct FoundryStorageMeter: View {
    let free: Int64
    let total: Int64

    private var usedFraction: Double {
        min(max(Double(total - free) / Double(total), 0), 1)
    }

    private var isLow: Bool { usedFraction >= 0.9 }

    private var summary: String {
        "\(formatBytes(free)) free of \(formatBytes(total))"
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack {
                Text(isLow ? "Storage · low space" : "Storage")
                    .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                    .textCase(.uppercase)
                    .foregroundStyle(isLow ? Color.foundryDanger : Color.foundryInkSecondary)
                Spacer(minLength: 8)
                Text(summary)
                    .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                    .foregroundStyle(Color.foundryInk)
                    .multilineTextAlignment(.trailing)
            }
            GeometryReader { proxy in
                ZStack(alignment: .leading) {
                    RoundedRectangle(cornerRadius: 2).fill(Color.foundrySurfaceSunken)
                    RoundedRectangle(cornerRadius: 2)
                        .fill(isLow ? Color.foundryDanger : Color.foundryAccent)
                        .frame(width: proxy.size.width * usedFraction)
                    ForEach([0.25, 0.5, 0.75], id: \.self) { tick in
                        Rectangle()
                            .fill(Color.foundryRuleStrong)
                            .frame(width: 1, height: 10)
                            .offset(x: proxy.size.width * tick)
                    }
                }
            }
            .frame(height: 6)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 8)
        .background(Color.foundrySurface)
        .overlay(alignment: .bottom) { FoundryRule() }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Storage: \(summary)\(isLow ? ", low space" : "")")
    }
}

struct FoundryTransferSummaryStrip: View {
    let active: Int
    let attention: Int
    let finished: Int

    var body: some View {
        HStack(spacing: 0) {
            cell(label: "Active", value: active, color: active > 0 ? .foundryAccent : .foundryInkTertiary, showDivider: true)
            cell(label: "Needs attention", value: attention, color: attention > 0 ? .foundryDanger : .foundryInkTertiary, showDivider: true)
            cell(label: "Finished", value: finished, color: finished > 0 ? .foundryOk : .foundryInkTertiary, showDivider: false)
        }
        .background(Color.foundrySurface)
        .overlay(alignment: .top) { FoundryRule() }
        .overlay(alignment: .bottom) { FoundryRule() }
    }

    private func cell(label: String, value: Int, color: Color, showDivider: Bool) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            Text("\(value)")
                .font(FoundryType.display(30, weight: .semibold, relativeTo: .title))
                .monospacedDigit()
                .foregroundStyle(color)
                .lineLimit(1)
            Text(label)
                .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                .tracking(0.33)
                .textCase(.uppercase)
                .foregroundStyle(Color.foundryInkSecondary)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
        }
        .padding(.leading, 14)
        .padding(.trailing, 6)
        .padding(.top, 11)
        .padding(.bottom, 12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .overlay(alignment: .trailing) {
            if showDivider {
                Rectangle()
                    .fill(Color.foundryRule)
                    .frame(width: 1)
            }
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("\(label): \(value)")
    }
}

struct FoundrySectionHeader: View {
    let title: String
    var trailing: String? = nil

    var body: some View {
        HStack(alignment: .firstTextBaseline, spacing: 10) {
            Text(title)
                .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                .tracking(0.9)
                .textCase(.uppercase)
                .foregroundStyle(Color.foundryInkSecondary)
            Spacer(minLength: 8)
            if let trailing {
                Text(trailing)
                    .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
                    .tracking(0.9)
                    .textCase(.uppercase)
                    .foregroundStyle(Color.foundryInkTertiary)
            }
        }
        .padding(.horizontal, FoundryMetrics.gutter)
        .padding(.top, 16)
        .padding(.bottom, 6)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(.isHeader)
    }
}

// MARK: - Small ledger stamps

struct FoundryCastStamp: View {
    var text: String = "CAST"

    var body: some View {
        Text(text)
            .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
            .tracking(0.85)
            .textCase(.uppercase)
            .foregroundStyle(Color.foundryOk)
            .padding(.horizontal, 5)
            .padding(.vertical, 2)
            .overlay(
                RoundedRectangle(cornerRadius: 3, style: .continuous)
                    .stroke(Color.foundryOk, lineWidth: 1)
            )
            .accessibilityLabel("Cast to server")
    }
}

struct FoundryCurrentTag: View {
    var body: some View {
        Text("Current")
            .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
            .tracking(0.75)
            .textCase(.uppercase)
            .foregroundStyle(Color.foundryAccent)
            .padding(.horizontal, 4)
            .padding(.vertical, 1)
            .overlay(
                RoundedRectangle(cornerRadius: 3, style: .continuous)
                    .stroke(Color.foundryAccent, lineWidth: 1)
            )
            .accessibilityLabel("Current version")
    }
}

struct FoundryStreamTag: View {
    let text: String

    var body: some View {
        Text(text)
            .font(FoundryType.mono(11, weight: .medium, relativeTo: .caption))
            .tracking(0.5)
            .textCase(.uppercase)
            .foregroundStyle(Color.foundryMatteInkSecondary)
            .padding(.horizontal, 6)
            .padding(.vertical, 3)
            .overlay(
                RoundedRectangle(cornerRadius: 4, style: .continuous)
                    .stroke(Color.foundryMatteRim, lineWidth: 1)
            )
            .accessibilityLabel(text == "HLS" ? "HLS stream" : "Audio stream")
    }
}

// MARK: - Banners

struct FoundryBanner: View {
    enum Tone {
        case error
        case warning
        case info
    }

    let tone: Tone
    var title: String? = nil
    let message: String
    var icon: String? = nil
    var actionTitle: String? = nil
    var action: (() -> Void)? = nil

    private var resolvedIcon: String {
        if let icon { return icon }
        switch tone {
        case .error: return "exclamationmark.circle"
        case .warning: return "exclamationmark.triangle"
        case .info: return "info.circle"
        }
    }

    private var iconColor: Color {
        switch tone {
        case .error: return .foundryDanger
        case .warning: return .foundryWarning
        case .info: return .foundryInkSecondary
        }
    }

    private var hasAction: Bool {
        actionTitle != nil && action != nil
    }

    var body: some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: resolvedIcon)
                .font(.system(size: 15, weight: .semibold))
                .foregroundStyle(iconColor)
                .padding(.top, 1)
                .accessibilityHidden(true)

            VStack(alignment: .leading, spacing: 2) {
                if let title {
                    Text(title)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(Color.foundryInk)
                        .fixedSize(horizontal: false, vertical: true)
                }
                Text(message)
                    .font(.footnote)
                    .foregroundStyle(title == nil ? Color.foundryInk : Color.foundryInkSecondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            .frame(maxWidth: .infinity, alignment: .leading)

            if let actionTitle, let action {
                Button(action: action) {
                    Text(actionTitle)
                        .font(.footnote.weight(.semibold))
                        .foregroundStyle(Color.foundryAccent)
                        .padding(.horizontal, 8)
                        .frame(minHeight: 44)
                        .contentShape(Rectangle())
                }
                .buttonStyle(FoundryPressStyle(pressedBackground: .foundryAccentTint, cornerRadius: 8))
                .accessibilityLabel(actionTitle)
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(background)
        .clipShape(RoundedRectangle(cornerRadius: FoundryMetrics.bannerRadius, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: FoundryMetrics.bannerRadius, style: .continuous)
                .stroke(tone == .info ? Color.foundryRule : Color.clear, lineWidth: 1)
        )
        .accessibilityElement(children: hasAction ? .contain : .combine)
    }

    @ViewBuilder
    private var background: some View {
        switch tone {
        case .error: Color.foundryDangerTint
        case .warning: Color.foundryWarningTint
        case .info: Color.foundrySurface
        }
    }
}

// MARK: - Empty / error states

struct FoundryEmptyState: View {
    enum Style {
        case screen
        case inline
    }

    enum Tone {
        case neutral
        case rust
        case danger
    }

    let icon: String
    var tone: Tone = .neutral
    var style: Style = .screen
    let title: String
    let message: String
    var primaryTitle: String? = nil
    var primaryIcon: String? = nil
    var primaryAction: (() -> Void)? = nil
    var secondaryTitle: String? = nil
    var secondaryAction: (() -> Void)? = nil
    var horizontalActions: Bool = false
    var matte: Bool = false

    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    private var plateSize: CGFloat { style == .inline ? 56 : 64 }

    private var plateRadius: CGFloat { style == .inline ? 14 : 16 }

    private var plateBackground: Color {
        if matte {
            return tone == .danger ? Color.foundryMatteDanger.opacity(0.16) : Color.foundryMattePlate
        }
        switch tone {
        case .neutral: return .foundrySurfaceRaised
        case .rust: return .foundryAccentTint
        case .danger: return .foundryDangerTint
        }
    }

    private var plateForeground: Color {
        if matte {
            switch tone {
            case .danger: return .foundryMatteDanger
            case .rust: return .foundryMatteAccent
            case .neutral: return .foundryMatteInk
            }
        }
        switch tone {
        case .neutral: return .foundryInkSecondary
        case .rust: return .foundryAccent
        case .danger: return .foundryDanger
        }
    }

    private var plateBorder: Color {
        if matte { return Color.foundryMatteRim.opacity(0.6) }
        return tone == .neutral ? Color.foundryRule : Color.clear
    }

    private var titleColor: Color {
        matte ? .foundryMatteInk : .foundryInk
    }

    private var messageColor: Color {
        matte ? .foundryMatteInkSecondary : .foundryInkSecondary
    }

    private var hasPrimary: Bool {
        primaryTitle != nil && primaryAction != nil
    }

    private var hasSecondary: Bool {
        secondaryTitle != nil && secondaryAction != nil
    }

    var body: some View {
        VStack(spacing: 0) {
            RoundedRectangle(cornerRadius: plateRadius, style: .continuous)
                .fill(plateBackground)
                .frame(width: plateSize, height: plateSize)
                .overlay(
                    RoundedRectangle(cornerRadius: plateRadius, style: .continuous)
                        .stroke(plateBorder, lineWidth: 1)
                )
                .overlay(
                    Image(systemName: icon)
                        .font(.system(size: plateSize * 0.44, weight: .regular))
                        .foregroundStyle(plateForeground)
                        .symbolRenderingMode(.hierarchical)
                )
                .padding(.bottom, style == .inline ? 16 : 18)
                .accessibilityHidden(true)

            Text(title)
                .font(
                    style == .screen
                        ? FoundryType.display(30, weight: .semibold, relativeTo: .title)
                        : Font.title3.weight(.semibold)
                )
                .foregroundStyle(titleColor)
                .multilineTextAlignment(.center)
                .fixedSize(horizontal: false, vertical: true)
                .padding(.bottom, style == .inline ? 6 : 8)

            Text(message)
                .font(style == .inline ? .subheadline : .callout)
                .foregroundStyle(messageColor)
                .multilineTextAlignment(.center)
                .lineSpacing(2)
                .fixedSize(horizontal: false, vertical: true)
                .frame(maxWidth: 320)

            if hasPrimary || hasSecondary {
                actionButtons
                    .padding(.top, style == .inline ? 16 : 20)
            }
        }
        .padding(.horizontal, 30)
        .padding(.top, style == .inline ? 36 : 44)
        .padding(.bottom, style == .inline ? 24 : 36)
        .frame(maxWidth: .infinity)
    }

    @ViewBuilder
    private var actionButtons: some View {
        if horizontalActions && !dynamicTypeSize.isAccessibilitySize {
            HStack(alignment: .center, spacing: 10) {
                actionButtonItems(horizontal: true)
            }
        } else {
            VStack(alignment: .center, spacing: 8) {
                actionButtonItems(horizontal: false)
            }
        }
    }

    @ViewBuilder
    private func actionButtonItems(horizontal: Bool) -> some View {
        if let primaryTitle, let primaryAction, hasPrimary {
            FoundryButton(
                title: primaryTitle,
                systemImage: primaryIcon,
                variant: primaryVariant,
                fullWidth: !horizontal,
                minHeight: style == .inline ? 44 : 48,
                horizontalPadding: style == .inline ? 16 : 20,
                action: primaryAction
            )
        }
        if let secondaryTitle, let secondaryAction, hasSecondary {
            FoundryButton(
                title: secondaryTitle,
                variant: secondaryVariant,
                fullWidth: !horizontal,
                minHeight: style == .inline ? 44 : 48,
                horizontalPadding: style == .inline ? 16 : 20,
                action: secondaryAction
            )
        }
    }

    private var primaryVariant: FoundryButton.Variant {
        if style == .inline { return matte ? .matteSecondary : .secondary }
        return matte ? .mattePrimary : .primary
    }

    private var secondaryVariant: FoundryButton.Variant {
        matte ? .matteSecondary : .secondary
    }
}

// MARK: - Action sheet rows

struct FoundryActionRow: View {
    enum Tone {
        case normal
        case primary
        case danger
    }

    let systemImage: String
    let title: String
    var subtitle: String? = nil
    var tone: Tone = .normal
    var showsChevron: Bool = false
    let action: () -> Void

    private var titleColor: Color {
        switch tone {
        case .normal: return .foundryInk
        case .primary: return .foundryAccent
        case .danger: return .foundryDanger
        }
    }

    private var plateBackground: Color {
        switch tone {
        case .normal: return .foundrySurfaceRaised
        case .primary: return .foundryAccentTint
        case .danger: return .foundryDangerTint
        }
    }

    private var plateForeground: Color {
        switch tone {
        case .normal: return .foundryInkSecondary
        case .primary: return .foundryAccent
        case .danger: return .foundryDanger
        }
    }

    private var accessibilityText: String {
        if let subtitle, !subtitle.isEmpty {
            return "\(title). \(subtitle)"
        }
        return title
    }

    var body: some View {
        Button(action: action) {
            HStack(spacing: 13) {
                RoundedRectangle(cornerRadius: 9, style: .continuous)
                    .fill(plateBackground)
                    .frame(width: 38, height: 38)
                    .overlay(
                        Image(systemName: systemImage)
                            .font(.system(size: 17, weight: .medium))
                            .foregroundStyle(plateForeground)
                    )
                    .accessibilityHidden(true)

                VStack(alignment: .leading, spacing: 1) {
                    Text(title)
                        .font(.callout.weight(tone == .primary ? .semibold : .medium))
                        .foregroundStyle(titleColor)
                        .lineLimit(2)
                        .multilineTextAlignment(.leading)
                    if let subtitle, !subtitle.isEmpty {
                        Text(subtitle)
                            .font(FoundryType.mono(11.5, relativeTo: .caption))
                            .foregroundStyle(Color.foundryInkSecondary)
                            .lineLimit(2)
                            .multilineTextAlignment(.leading)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)

                if showsChevron {
                    Image(systemName: "chevron.right")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(Color.foundryInkTertiary)
                        .accessibilityHidden(true)
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 8)
            .frame(minHeight: 58)
            .contentShape(Rectangle())
        }
        .buttonStyle(FoundryPressStyle(pressedBackground: .foundrySurfaceRaised, cornerRadius: 11))
        .accessibilityElement(children: .combine)
        .accessibilityLabel(accessibilityText)
    }
}

// MARK: - Snackbar host

struct FoundrySnackbarHost: View {
    let message: String?
    let onDismiss: () -> Void

    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        Group {
            if let message, !message.isEmpty {
                HStack(alignment: .center, spacing: 12) {
                    Image(systemName: isFailure(message) ? "exclamationmark.circle" : "checkmark.circle")
                        .font(.system(size: 15, weight: .semibold))
                        .foregroundStyle(Color.foundrySnackText)
                        .accessibilityHidden(true)
                    Text(message)
                        .font(.footnote.weight(.medium))
                        .foregroundStyle(Color.foundrySnackText)
                        .multilineTextAlignment(.leading)
                        .fixedSize(horizontal: false, vertical: true)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    Button(action: onDismiss) {
                        Text("OK")
                            .font(.caption.weight(.bold))
                            .tracking(0.6)
                            .foregroundStyle(Color.foundrySnackText)
                            .frame(minWidth: 44, minHeight: 44)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(FoundryPressStyle(pressedBackground: Color.foundrySnackText.opacity(0.12), cornerRadius: 8))
                    .accessibilityLabel("Dismiss message")
                }
                .padding(.leading, 14)
                .padding(.trailing, 4)
                .padding(.vertical, 4)
                .frame(minHeight: 48)
                .background(
                    RoundedRectangle(cornerRadius: 8, style: .continuous)
                        .fill(Color.foundrySnackBackground)
                )
                .shadow(color: Color.black.opacity(0.28), radius: 14, x: 0, y: 8)
                .padding(.horizontal, 12)
                .transition(reduceMotion ? .opacity : .move(edge: .bottom).combined(with: .opacity))
                .task(id: message) {
                    let seconds: UInt64 = message.count > 48 ? 6_000_000_000 : 3_600_000_000
                    try? await Task.sleep(nanoseconds: seconds)
                    if !Task.isCancelled {
                        onDismiss()
                    }
                }
            }
        }
        .animation(reduceMotion ? nil : .easeOut(duration: 0.22), value: message)
    }

    private func isFailure(_ text: String) -> Bool {
        let lower = text.lowercased()
        return lower.contains("fail") || lower.contains("error") || lower.contains("couldn't") || lower.contains("unable")
    }
}

// MARK: - Dark media glass (system Liquid Glass on iOS 26+, solid matte fallback)

struct FoundryMediaGlass<S: InsettableShape>: ViewModifier {
    let shape: S
    var tintOpacity: Double = 0.32

    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    @Environment(\.colorSchemeContrast) private var contrast

    @ViewBuilder
    func body(content: Content) -> some View {
        if #available(iOS 26.0, *), !reduceTransparency {
            content
                .glassEffect(.regular.tint(Color.black.opacity(tintOpacity)), in: shape)
                .overlay(
                    shape.stroke(Color.foundryMatteRim.opacity(contrast == .increased ? 1 : 0.55), lineWidth: 1)
                )
        } else {
            content
                .background(shape.fill(Color.foundryMatteControlStrong))
                .overlay(
                    shape.stroke(Color.foundryMatteRim.opacity(contrast == .increased ? 1 : 0.75), lineWidth: 1)
                )
        }
    }
}

extension View {
    /// Applies dark glass to media/image overlay controls on iOS 26+, solid dark matte on older OS.
    func foundryMediaGlass<S: InsettableShape>(_ shape: S, tintOpacity: Double = 0.32) -> some View {
        modifier(FoundryMediaGlass(shape: shape, tintOpacity: tintOpacity))
    }
}
