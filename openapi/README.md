# RustyDrive OpenAPI snapshot

`openapi.json` is a verbatim copy of the RustyDrive backend contract
(`RustyDrive/tests/fixtures/openapi.json`, OpenAPI 3 document titled "RustyDrive API", version `0.1.0`).

- **Source of truth:** the RustyDrive repo. Refresh this snapshot whenever the backend contract
  changes (the contract test in Phase 1/3 will diff it against the RustyDrive fixture):

  ```powershell
  Copy-Item ..\RustyDrive\tests\fixtures\openapi.json .\openapi\openapi.json
  ```

  ```bash
  cp ../RustyDrive/tests/fixtures/openapi.json openapi/openapi.json
  ```

- **Locked decision:** Kotlin DTOs and API interfaces are **generated** from this document, not
  hand-written. Hand-written code wraps the generated client behind an `ApiClient` abstraction
  (`shared/src/commonMain/kotlin/com/sonicstarsolutions/rustyfiles/shared/network/`).

## Generating the Kotlin Multiplatform client

Phase 0 ships the snapshot only; generation is wired up in Phase 1. The planned command uses
[openapi-generator](https://openapi-generator.tech/) with the `kotlin` generator and the
`multiplatform` library (Ktor client + kotlinx.serialization):

```bash
npx @openapitools/openapi-generator-cli generate \
  -i openapi/openapi.json \
  -g kotlin \
  -o build/openapi \
  --library multiplatform \
  --additional-properties=\
library=multiplatform,\
serializationLibrary=kotlinx_serialization,\
dateLibrary=kotlinx-datetime,\
packageName=com.sonicstarsolutions.rustyfiles.shared.network.generated,\
modelPackage=com.sonicstarsolutions.rustyfiles.shared.network.generated.model,\
apiPackage=com.sonicstarsolutions.rustyfiles.shared.network.generated.api,\
sourceFolder=src/commonMain/kotlin,\
groupId=com.sonicstarsolutions.rustyfiles,\
artifactId=rustydrive-api,\
version=0.1.0
```

(On Windows `cmd.exe`, put the command on one line; in PowerShell use backticks instead of `\`.)

Then, in Phase 1:

1. Copy the generated `src/commonMain/kotlin/com/sonicstarsolutions/rustyfiles/shared/network/generated`
   tree into `shared/src/commonMain/kotlin/...` (or add `build/openapi/src/commonMain/kotlin` as a
   generated source directory via `androidComponents`/`kotlin.sourceSets`), **not** the generated
   `build.gradle.kts`.
2. Add any dependencies the generated code needs that are not already in
   `shared/build.gradle.kts` (for example `kotlinx-datetime`, and `ktor-client-*` artifacts for
   multipart/auth if required).
3. Check the generator version's supported options with
   `npx @openapitools/openapi-generator-cli config-help -g kotlin`; option names occasionally
   change between generator releases.
4. Add the contract test that parses this `openapi.json` and asserts every endpoint/DTO used by the
   client still exists with the expected method, path, and schema.
