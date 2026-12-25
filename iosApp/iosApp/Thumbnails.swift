import Foundation
import Shared
import SwiftUI
import UIKit

/// What a row or grid cell needs to show a server-rendered thumbnail.
struct ThumbnailRequest {
    let entry: FileEntryDto
    let loader: ThumbnailLoader
}

/// The type tile, replaced by the image or video thumbnail once it arrives. The load is tied to the
/// view's `.task`, so it is cancelled when the row scrolls away. Any failure (including the
/// server's rate limit) leaves the icon in place.
struct FoundryThumbnailTile: View {
    let kind: FoundryFileKind
    var size: CGFloat = FoundryMetrics.tileSize
    var request: ThumbnailRequest?
    /// Requested longest edge in pixels.
    var pixels: Int32 = 128

    @State private var image: UIImage?
    @State private var loadedKey = ""

    private var key: String {
        guard kind == .image || kind == .video, let entry = request?.entry else { return "" }
        return "\(entry.path)|\(entry.modified)|\(entry.size)|\(pixels)"
    }

    var body: some View {
        Group {
            if let image, loadedKey == key {
                Image(uiImage: image)
                    .resizable()
                    .scaledToFill()
                    .frame(width: size, height: size)
                    .clipShape(RoundedRectangle(cornerRadius: 8, style: .continuous))
                    .accessibilityHidden(true)
            } else {
                FoundryTypeTile(kind: kind, size: size)
            }
        }
        .task(id: key) { await load() }
    }

    @MainActor
    private func load() async {
        let wanted = key
        guard !wanted.isEmpty, wanted != loadedKey, let request else { return }
        // Rows flung past never reach the server, which limits thumbnail requests.
        try? await Task.sleep(nanoseconds: 150_000_000)
        guard !Task.isCancelled else { return }
        guard let data = try? await request.loader.loadData(entry: request.entry, size: pixels),
              let decoded = UIImage(data: data as Data),
              !Task.isCancelled else { return }
        image = decoded
        loadedKey = wanted
    }
}

extension FileActionTarget {
    /// The shared DTO for this target, as the thumbnail loader and file mover expect it.
    var fileEntry: FileEntryDto {
        let ext: String? = {
            guard !isDir, let dot = name.lastIndex(of: "."), dot != name.startIndex else { return nil }
            return String(name[name.index(after: dot)...])
        }()
        return FileEntryDto(
            name: name,
            path: path,
            isDir: isDir,
            size: size,
            modified: modified,
            mimeType: mimeType,
            extension: ext
        )
    }
}
