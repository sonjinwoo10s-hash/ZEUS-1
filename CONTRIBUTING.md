# Contributing to ZEUS

Thank you for helping forge ZEUS!

## Development Flow
1. Fork or branch from `main` (`feat/<topic>` or `fix/<topic>`).
2. Keep all UI/domain models `@Immutable` and keep provider API logic strictly inside `:core:network`.
3. Never commit secrets, `.jks`/`.keystore` files, or `keystore.properties`.
4. Run local verification before opening a PR:
   ```bash
   ./tools/verify_build.sh
   ```
5. When submitting code changes in a PR, bump `appVersionCode` (and `appVersionName` if releasing) in `gradle/libs.versions.toml` — CI enforces this automatically via `pr-check.yml`.

## Code Style
- Follow `.editorconfig` and Kotlin official style (`ktlintCheck` + `detekt`).
- Add `Modifier.testTag(...)` to new interactive Compose controls.
- Keep English (`res/values/strings.xml`) and Arabic (`res/values-ar/strings.xml`) strings in sync.
