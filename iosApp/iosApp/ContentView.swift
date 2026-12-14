import SwiftUI

struct ContentView: View {
    @ObservedObject var viewModel: AppViewModel

    var body: some View {
        NavigationStack {
            if viewModel.session == nil {
                LoginView(viewModel: viewModel)
            } else {
                BrowseView(viewModel: viewModel)
            }
        }
    }
}

private struct LoginView: View {
    @ObservedObject var viewModel: AppViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text("RustyFile")
                .font(.largeTitle.bold())
            Text("Connect to your server")
                .font(.headline)
                .foregroundStyle(.tint)

            TextField(
                "Server URL",
                text: Binding(
                    get: { viewModel.loginState.serverUrl },
                    set: { viewModel.onServerUrlChange($0) }
                )
            )
            .textFieldStyle(.roundedBorder)
            .keyboardType(.URL)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()

            SecureField(
                "API token",
                text: Binding(
                    get: { viewModel.loginState.token },
                    set: { viewModel.onTokenChange($0) }
                )
            )
            .textFieldStyle(.roundedBorder)

            if let error = viewModel.loginState.error {
                Text(error)
                    .font(.footnote)
                    .foregroundStyle(.red)
            }

            Button {
                viewModel.connect()
            } label: {
                Text(viewModel.loginState.connecting ? "CONNECTING..." : "CONNECT")
                    .frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
            .disabled(!viewModel.loginState.canConnect)

            Text("Create a token in the RustyFile web UI: Settings → API Tokens.")
                .font(.footnote)
                .foregroundStyle(.secondary)

            Spacer()
        }
        .padding(24)
        .navigationTitle("Connect")
        .task { await viewModel.observeLoginState() }
    }
}

private struct BrowseView: View {
    @ObservedObject var viewModel: AppViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            Text("RustyFile")
                .font(.largeTitle.bold())
            Text("Browse")
                .font(.headline)
                .foregroundStyle(.tint)

            Text(viewModel.browseMessage)
                .padding(16)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(Color(uiColor: .secondarySystemBackground))
                .clipShape(RoundedRectangle(cornerRadius: 12))

            Button("Disconnect", role: .destructive) {
                viewModel.disconnect()
            }

            Spacer()
        }
        .padding(24)
        .navigationTitle("Browse")
        .task { await viewModel.observeBrowseState() }
    }
}
