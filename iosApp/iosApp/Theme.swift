import SwiftUI
import UIKit

// MARK: - Foundry semantic colour tokens
//
// Every token is a semantic colour set in Assets.xcassets (Any / Dark), matching
// DESIGN.md §2. Content surfaces are always solid Foundry tokens; system chrome
// (tab bar, sidebar, toolbars, sheets, alerts, menus, media controls) is left to
// UIKit/SwiftUI so Liquid Glass on iOS 26+ and standard materials on iOS 16–25
// are applied by the system.

extension Color {
    // Grounds and surfaces
    static let foundryGround = Color("FoundryGround")
    static let foundrySurface = Color("FoundrySurface")
    static let foundrySurfaceRaised = Color("FoundrySurfaceRaised")
    static let foundrySurfaceSunken = Color("FoundrySurfaceSunken")

    // Text and rules
    static let foundryInk = Color("FoundryInk")
    static let foundryInkSecondary = Color("FoundryInkSecondary")
    static let foundryInkTertiary = Color("FoundryInkTertiary")
    static let foundryRule = Color("FoundryRule")
    static let foundryRuleStrong = Color("FoundryRuleStrong")

    // Accent (rust)
    static let foundryAccent = Color("FoundryAccent")
    static let foundryAccentPressed = Color("FoundryAccentPressed")
    static let foundryOnAccent = Color("FoundryOnAccent")
    static let foundryAccentTint = Color("FoundryAccentTint")

    // Status
    static let foundryOk = Color("FoundryOk")
    static let foundryOkTint = Color("FoundryOkTint")
    static let foundryWarning = Color("FoundryWarning")
    static let foundryWarningTint = Color("FoundryWarningTint")
    static let foundryDanger = Color("FoundryDanger")
    static let foundryDangerTint = Color("FoundryDangerTint")

    // Overlays and inverse surfaces
    static let foundryScrim = Color("FoundryScrim")
    static let foundrySnackBackground = Color("FoundrySnackBackground")
    static let foundrySnackText = Color("FoundrySnackText")

    // Code surface and syntax palette
    static let foundryCodeSurface = Color("FoundryCodeSurface")
    static let foundryCodeHeading = Color("FoundryCodeHeading")
    static let foundryCodeKey = Color("FoundryCodeKey")
    static let foundryCodeString = Color("FoundryCodeString")
    static let foundryCodeComment = Color("FoundryCodeComment")

    // Pour Line
    static let foundryPourMeniscus = Color("FoundryPourMeniscus")
    static let foundryPourHeat = Color("FoundryPourHeat")

    // Splash — fixed rust foundry ground in both appearances
    static let foundryLaunchBackground = Color("LaunchBackground")
    static let foundryLaunchBone = Color(red: 247.0 / 255.0, green: 244.0 / 255.0, blue: 238.0 / 255.0)
    static let foundryLaunchMeniscus = Color(red: 1.0, green: 0.945, blue: 0.910)
    static let foundryLaunchHeat = Color(red: 1.0, green: 0.851, blue: 0.776)

    // Dark matte family (Image viewer / Media player) — identical in both themes
    static let foundryMatte = Color("FoundryMatte")
    static let foundryMatteInk = Color("FoundryMatteInk")
    static let foundryMatteInkSecondary = Color("FoundryMatteInkSecondary")
    static let foundryMatteAccent = Color("FoundryMatteAccent")
    static let foundryMatteAccentBright = Color("FoundryMatteAccentBright")
    static let foundryMatteOnAccent = Color("FoundryMatteOnAccent")
    static let foundryMatteControl = Color("FoundryMatteControl")
    static let foundryMatteControlStrong = Color("FoundryMatteControlStrong")
    static let foundryMatteRim = Color("FoundryMatteRim")
    static let foundryMatteRule = Color("FoundryMatteRule")
    static let foundryMattePlate = Color("FoundryMattePlate")
    static let foundryMatteDanger = Color("FoundryMatteDanger")
}

// MARK: - Layout metrics (DESIGN.md §4)

enum FoundryMetrics {
    static let gutter: CGFloat = 16
    static let tabletGutter: CGFloat = 26

    static let tap: CGFloat = 44
    static let rowMinHeightPhone: CGFloat = 66
    static let rowMinHeightTablet: CGFloat = 72

    static let tileSize: CGFloat = 36
    static let tileRadius: CGFloat = 8
    static let tileIconSize: CGFloat = 20

    static let fieldRadius: CGFloat = 11
    static let buttonRadius: CGFloat = 13
    static let searchHeight: CGFloat = 48
    static let connectFieldHeight: CGFloat = 54
    static let lookupHeight: CGFloat = 44

    static let sheetRadius: CGFloat = 16
    static let bannerRadius: CGFloat = 10
    static let popoverWidth: CGFloat = 392

    /// Readable measure for Library and Transfers on iPad / regular width.
    static let ledgerMaxWidth: CGFloat = 840
    static let contentMaxWidth: CGFloat = 860
    static let connectFormWidth: CGFloat = 440
    static let mediaStageMaxWidth: CGFloat = 920
    static let searchMaxWidth: CGFloat = 620
    static let editorGutterWidth: CGFloat = 42
    static let editorLineHeight: CGFloat = 21
}

// MARK: - Typography (DESIGN.md §3)

enum FoundryDisplayWeight {
    case semibold
    case bold
}

enum FoundryMonoWeight {
    case regular
    case medium
}

/// Typography helpers.
///
/// - Display moments (screen/state headlines, version numbers, transfer counts,
///   wordmark) use bundled **Barlow Condensed** 600/700 scaled with `UIFontMetrics`.
/// - Paths, sizes, timestamps, counts, breadcrumbs, status strips and code use bundled
///   **DM Mono** 400/500, also scaled with `UIFontMetrics`.
/// - Controls, body copy and rows use SF Pro system text styles.
///
/// If a font file fails to register, each helper falls back to the closest system
/// face (condensed system font / monospaced system font) so the app still renders.
enum FoundryType {
    static let displayPostScriptNames: Set<String> = [
        "BarlowCondensed-SemiBold",
        "BarlowCondensed-Bold",
    ]
    static let monoPostScriptNames: Set<String> = [
        "DMMono-Regular",
        "DMMono-Medium",
    ]

    static func uiTextStyle(_ style: Font.TextStyle) -> UIFont.TextStyle {
        switch style {
        case .largeTitle: return .largeTitle
        case .title: return .title1
        case .title2: return .title2
        case .title3: return .title3
        case .headline: return .headline
        case .subheadline: return .subheadline
        case .body: return .body
        case .callout: return .callout
        case .footnote: return .footnote
        case .caption: return .caption1
        case .caption2: return .caption2
        default: return .body
        }
    }

    static func displayUIFont(
        size: CGFloat,
        weight: FoundryDisplayWeight = .semibold,
        textStyle: UIFont.TextStyle = .largeTitle,
        maxScale: CGFloat = 1.4
    ) -> UIFont {
        let name = weight == .bold ? "BarlowCondensed-Bold" : "BarlowCondensed-SemiBold"
        let base: UIFont
        if let custom = UIFont(name: name, size: size) {
            base = custom
        } else {
            let systemWeight: UIFont.Weight = weight == .bold ? .bold : .semibold
            base = UIFont.systemFont(ofSize: size, weight: systemWeight, width: .condensed)
        }
        return UIFontMetrics(forTextStyle: textStyle).scaledFont(for: base, maximumPointSize: size * maxScale)
    }

    static func display(
        _ size: CGFloat,
        weight: FoundryDisplayWeight = .semibold,
        relativeTo textStyle: Font.TextStyle = .title,
        maxScale: CGFloat = 1.4
    ) -> Font {
        Font(
            displayUIFont(
                size: size,
                weight: weight,
                textStyle: uiTextStyle(textStyle),
                maxScale: maxScale
            )
        )
    }

    static func monoUIFont(
        size: CGFloat,
        weight: FoundryMonoWeight = .regular,
        textStyle: UIFont.TextStyle = .footnote,
        maxScale: CGFloat = 1.35
    ) -> UIFont {
        let name = weight == .medium ? "DMMono-Medium" : "DMMono-Regular"
        let base: UIFont
        if let custom = UIFont(name: name, size: size) {
            base = custom
        } else {
            base = UIFont.monospacedSystemFont(ofSize: size, weight: weight == .medium ? .medium : .regular)
        }
        return UIFontMetrics(forTextStyle: textStyle).scaledFont(for: base, maximumPointSize: size * maxScale)
    }

    static func mono(
        _ size: CGFloat,
        weight: FoundryMonoWeight = .regular,
        relativeTo textStyle: Font.TextStyle = .caption,
        maxScale: CGFloat = 1.35
    ) -> Font {
        Font(
            monoUIFont(
                size: size,
                weight: weight,
                textStyle: uiTextStyle(textStyle),
                maxScale: maxScale
            )
        )
    }
}

// MARK: - UIKit appearance (type only; no custom bar backgrounds)

enum FoundryAppearance {
    private static var contentSizeObserver: NSObjectProtocol?

    private static func largeTitleAttributes() -> [NSAttributedString.Key: Any] {
        let ink = UIColor(named: "FoundryInk") ?? .label
        let largeTitle = FoundryType.displayUIFont(
            size: 40,
            weight: .semibold,
            textStyle: .largeTitle,
            maxScale: 1.12
        )
        return [
            .font: largeTitle,
            .foregroundColor: ink,
        ]
    }

    /// Sets the large-title face to Barlow Condensed 600 and leaves every bar background,
    /// blur, scroll-edge effect and Liquid Glass treatment to the system. Re-applies the
    /// scaled font when Dynamic Type changes while the app is running.
    static func configure() {
        applyAppearance()
        guard contentSizeObserver == nil else { return }
        contentSizeObserver = NotificationCenter.default.addObserver(
            forName: UIContentSizeCategory.didChangeNotification,
            object: nil,
            queue: .main
        ) { _ in
            applyAppearance()
            refreshVisibleNavigationBars()
        }
    }

    private static func applyAppearance() {
        UINavigationBar.appearance().largeTitleTextAttributes = largeTitleAttributes()
    }

    /// Updates existing navigation bars without replacing their system appearance
    /// (backgrounds, blur, scroll-edge and Liquid Glass configuration stay untouched).
    private static func refreshVisibleNavigationBars() {
        for scene in UIApplication.shared.connectedScenes {
            guard let windowScene = scene as? UIWindowScene else { continue }
            for window in windowScene.windows {
                refreshNavigationBars(in: window)
            }
        }
    }

    private static func refreshNavigationBars(in view: UIView) {
        if let bar = view as? UINavigationBar {
            let attributes = largeTitleAttributes()
            let standard = bar.standardAppearance
            standard.largeTitleTextAttributes = attributes
            bar.standardAppearance = standard
            if let compact = bar.compactAppearance {
                compact.largeTitleTextAttributes = attributes
                bar.compactAppearance = compact
            }
            if let scrollEdge = bar.scrollEdgeAppearance {
                scrollEdge.largeTitleTextAttributes = attributes
                bar.scrollEdgeAppearance = scrollEdge
            }
            if let compactScrollEdge = bar.compactScrollEdgeAppearance {
                compactScrollEdge.largeTitleTextAttributes = attributes
                bar.compactScrollEdgeAppearance = compactScrollEdge
            }
            bar.setNeedsLayout()
        }
        for subview in view.subviews {
            refreshNavigationBars(in: subview)
        }
    }
}

// MARK: - Screen title presentation

extension View {
    /// The design puts the screen title and trailing tools in one row. Native large titles
    /// reserve an empty 44pt bar row above the title, which leaves a large gap at the top of
    /// Library/Transfers and pushes every title down on iPhone. `inlineLarge` keeps the
    /// large Barlow title on the leading edge of that same toolbar row on compact screens.
    @ViewBuilder
    func foundryScreenTitle() -> some View {
        modifier(FoundryScreenTitleModifier())
    }
}

private struct FoundryScreenTitleModifier: ViewModifier {
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass

    @ViewBuilder
    func body(content: Content) -> some View {
        if horizontalSizeClass == .compact {
            if #available(iOS 17.0, *) {
                content.toolbarTitleDisplayMode(.inlineLarge)
            } else {
                content.navigationBarTitleDisplayMode(.large)
            }
        } else {
            content.navigationBarTitleDisplayMode(.large)
        }
    }
}

// MARK: - Haptics (DESIGN.md §8)

enum FoundryHaptics {
    static func light() {
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
    }

    static func warning() {
        UINotificationFeedbackGenerator().notificationOccurred(.warning)
    }
}

// MARK: - Formatting helpers

/// Human byte sizes matching the prototype: `4.2 KB`, `199 KB`, `1.4 MB`.
func formatBytes(_ bytes: Int64) -> String {
    if bytes < 1024 { return "\(bytes) B" }
    let units = ["KB", "MB", "GB", "TB"]
    var value = Double(bytes)
    var unit = -1
    repeat {
        value /= 1024
        unit += 1
    } while value >= 1024 && unit < units.count - 1
    let formatted: String
    if value >= 10 {
        formatted = String(Int(value.rounded()))
    } else {
        formatted = String(format: "%.1f", value)
    }
    return "\(formatted) \(units[unit])"
}

/// Formats a Unix timestamp in seconds using the user's locale.
func formatTimestamp(_ seconds: Int64) -> String {
    let date = Date(timeIntervalSince1970: TimeInterval(seconds))
    return DateFormatter.localizedString(from: date, dateStyle: .medium, timeStyle: .short)
}

/// Truncates a fractional-seconds field to milliseconds so DateFormatter accepts variable precision.
private func truncateFraction(_ value: String) -> String {
    guard let dot = value.firstIndex(of: "."),
          let end = value[dot...].firstIndex(where: { $0 == "Z" || $0 == "+" || $0 == "-" })
    else { return value }
    let fraction = value[value.index(after: dot)..<end]
    guard !fraction.isEmpty, fraction.allSatisfy(\.isNumber) else { return value }
    let millis = String((fraction + "000").prefix(3))
    return String(value[..<dot]) + "." + millis + String(value[end...])
}

/// Parses a server modified timestamp: RFC 3339 text, bare UTC datetime, date only, or epoch number.
private func parseServerInstant(_ raw: String) -> Date? {
    let value = raw.trimmingCharacters(in: .whitespacesAndNewlines)
    if value.isEmpty { return nil }
    if let number = Int64(value) {
        return Date(timeIntervalSince1970: number < 100_000_000_000 ? TimeInterval(number) : TimeInterval(number) / 1000)
    }
    let normalized = truncateFraction(value)
    let formatter = DateFormatter()
    formatter.locale = Locale(identifier: "en_US_POSIX")
    formatter.timeZone = TimeZone(identifier: "UTC")
    for format in ["yyyy-MM-dd'T'HH:mm:ss.SSSXXXXX", "yyyy-MM-dd'T'HH:mm:ssXXXXX"] {
        formatter.dateFormat = format
        if let date = formatter.date(from: normalized) { return date }
    }
    formatter.timeZone = TimeZone(identifier: "UTC")
    for format in ["yyyy-MM-dd'T'HH:mm:ss.SSS", "yyyy-MM-dd'T'HH:mm:ss"] {
        formatter.dateFormat = format
        if let date = formatter.date(from: normalized) { return date }
    }
    formatter.timeZone = .current
    formatter.dateFormat = "yyyy-MM-dd"
    return formatter.date(from: normalized)
}

/// Relative-ish modified label matching Android: "Just now", "2h ago", "Yesterday", "5 Dec".
func formatModified(_ raw: String, now: Date = Date()) -> String {
    if raw.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return "Modified recently" }
    guard let date = parseServerInstant(raw) else { return raw }
    let diff = now.timeIntervalSince(date)
    let calendar = Calendar.current
    if diff >= 0 && diff < 60 { return "Just now" }
    if diff >= 60 && diff < 3600 { return "\(Int(diff / 60))m ago" }
    if diff >= 3600 && diff < 86400 && calendar.isDate(date, inSameDayAs: now) {
        return "\(Int(diff / 3600))h ago"
    }
    if let yesterday = calendar.date(byAdding: .day, value: -1, to: now),
       calendar.isDate(date, inSameDayAs: yesterday) {
        return "Yesterday"
    }
    let sameYear = calendar.component(.year, from: date) == calendar.component(.year, from: now)
    let formatter = DateFormatter()
    formatter.locale = Locale.current
    formatter.timeZone = .current
    formatter.dateFormat = sameYear ? "d MMM" : "d MMM yyyy"
    return formatter.string(from: date)
}

/// Last path component of a server path.
func foundryBasename(_ path: String) -> String {
    let trimmed = path.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
    if trimmed.isEmpty { return "Root" }
    return trimmed.split(separator: "/").last.map(String.init) ?? trimmed
}

/// Parent directory path, or an empty string for items in the root.
func foundryParentPath(_ path: String) -> String {
    guard let slash = path.lastIndex(of: "/") else { return "" }
    return String(path[..<slash])
}

/// `Root` for the root directory, otherwise the path with a leading slash.
func foundryDisplayPath(_ path: String) -> String {
    let trimmed = path.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
    return trimmed.isEmpty ? "Root" : "/\(trimmed)"
}

/// Path without leading or trailing slashes, for tolerant path comparisons between endpoints.
func foundryNormalizedPath(_ path: String) -> String {
    path.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
}

// MARK: - Highlighting helper (search matches)

/// Builds an `AttributedString` with case-insensitive occurrences of `query`
/// highlighted in accent text on an accent-tint background.
func foundryHighlighted(
    _ text: String,
    query: String,
    baseColor: Color = .foundryInk
) -> AttributedString {
    var result = AttributedString()
    let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
    if trimmed.isEmpty {
        var plain = AttributedString(text)
        plain.foregroundColor = baseColor
        return plain
    }

    var remainder = text[...]
    while let range = remainder.range(
        of: trimmed,
        options: [.caseInsensitive, .diacriticInsensitive],
        locale: nil
    ) {
        var lead = AttributedString(String(remainder[..<range.lowerBound]))
        lead.foregroundColor = baseColor
        result.append(lead)

        var hit = AttributedString(String(remainder[range]))
        hit.foregroundColor = Color.foundryAccent
        hit.backgroundColor = Color.foundryAccentTint
        result.append(hit)

        remainder = remainder[range.upperBound...]
        if range.isEmpty { break }
    }

    var tail = AttributedString(String(remainder))
    tail.foregroundColor = baseColor
    result.append(tail)
    return result
}
