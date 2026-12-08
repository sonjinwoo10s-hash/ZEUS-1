## Summary
Describe the changes forged in this PR.

## Checklist
- [ ] `appVersionCode` (and `appVersionName` if releasing) bumped in `gradle/libs.versions.toml`
- [ ] `CHANGELOG.md` updated
- [ ] `./tools/verify_build.sh` passes locally (`ktlintCheck`, `detekt`, `testDebugUnitTest`, `assembleDebug`)
- [ ] No hardcoded API keys, keystores, or secrets added
- [ ] English and Arabic (`values-ar`) strings updated if UI text changed
