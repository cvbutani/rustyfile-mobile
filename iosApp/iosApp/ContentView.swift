import SwiftUI

struct ContentView: View {
    @ObservedObject var viewModel: BrowseViewModel

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 16) {
                Text("RustyFile")
                    .font(.largeTitle.bold())
                Text("Browse")
                    .font(.headline)
                    .foregroundStyle(Color.accentColor)
                Text(viewModel.message)
                    .font(.body)
                    .padding(16)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color(uiColor: .secondarySystemBackground))
                    .clipShape(RoundedRectangle(cornerRadius: 12))
                Spacer()
            }
            .padding(24)
            .navigationTitle("Browse")
        }
        .task {
            await viewModel.observeState()
        }
    }
}
