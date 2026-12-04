# RemiHub Android Agent Instructions

## Repository role

This repository is the Android/Kotlin client for RemiHub. After the repository-normalization milestone, GitHub `Remmy14/RemiHub-App` is the canonical Android source. Human and agent checkouts must be synchronized from an exact reviewed commit rather than copied silently between machines.

The project currently has one Gradle module:

- `:app`
- Application ID and namespace: `com.alex.remihub`
- UI: Jetpack Compose
- Navigation: Navigation Compose
- HTTP: Retrofit, OkHttp, and Gson
- Local settings: DataStore Preferences
- Authentication: Firebase email/password with Firebase ID tokens
- Notifications: Firebase Cloud Messaging
- Minimum Android SDK: 26
- Compile and target SDK: 34
- Java/Kotlin JVM target: 17

Feature code is grouped below `app/src/main/java/com/alex/remihub/`. Each feature generally owns its screen, Retrofit service interface, data models, and local state. Shared Retrofit construction currently lives in `common/RetrofitClient.kt`.

## Required toolchain

- JDK 17
- Gradle wrapper 8.2.1
- Android Gradle Plugin 8.2.2
- Kotlin 1.9.22
- Android SDK platform 34
- Repository-provided Gradle wrapper

Do not replace the wrapper, Gradle version, Android Gradle Plugin, Kotlin version, SDK level, or dependencies unless the approved card explicitly requires it. New Gradle dependencies require explicit human approval.

## Version inputs

Every Gradle invocation must supply:

- `RELEASE_VERSION_CODE`
- `RELEASE_VERSION_MAJOR`
- `RELEASE_VERSION_MINOR`
- `RELEASE_VERSION_PATCH`

Example non-publishing validation:

```bash
RELEASE_VERSION_CODE=1 \
RELEASE_VERSION_MAJOR=0 \
RELEASE_VERSION_MINOR=0 \
RELEASE_VERSION_PATCH=0 \
./gradlew --offline --no-daemon --console=plain \
  :app:testDebugUnitTest \
  :app:lintDebug \
  :app:assembleDebug
```

The Android release system will eventually allocate `versionCode` centrally. Agent workers must not invent or publish release version numbers.

## Normal validation commands

Use the repository helper:

```bash
./scripts/verify-android-baseline.sh
```

Equivalent debug tasks:

```bash
./gradlew --offline --no-daemon --console=plain \
  -PRELEASE_VERSION_CODE=1 \
  -PRELEASE_VERSION_MAJOR=0 \
  -PRELEASE_VERSION_MINOR=0 \
  -PRELEASE_VERSION_PATCH=0 \
  :app:testDebugUnitTest \
  :app:lintDebug \
  :app:assembleDebug
```

The authentication cutover adds substantive Kotlin unit-test sources. Treat `NO-SOURCE` as a validation failure for this repository state.

## API rules

- Keep API contracts in feature-specific Retrofit service interfaces.
- Reuse the configured Retrofit/OkHttp boundary rather than creating ad hoc clients.
- Preserve backward compatibility for coordinated backend-and-Android features.
- Do not log authentication headers, Firebase tokens, passwords, signing information, or complete sensitive responses.
- All non-Race RemiHub API requests must use the signed-in user's Firebase ID token through the shared OkHttp boundary.
- `/race` is the only intentionally public API prefix and must remain usable without a Firebase session for family Race Day clients.
- Never restore the legacy `X-RemiHub-Key` header or embed a static API credential in the APK.
- The Agent operator console must require an administrator Firebase ID token.

## Signing and publication boundaries

General planning, implementation, and validation workers must not receive signing keys or signing passwords.

Release signing is optional during Gradle configuration:

- `REMIHUB_KEYSTORE_PATH`
- `REMIHUB_KEYSTORE_PASSWORD`
- `REMIHUB_KEY_ALIAS` (defaults to `remihub`)
- `REMIHUB_KEY_PASSWORD`

Without the complete protected signing configuration, `assembleRelease` must produce an unsigned candidate for independent validation. A separate narrow helper will later sign only an exact approved artifact hash and atomically publish it.

Never:

- Copy, open, print, hash, or commit a keystore during ordinary implementation.
- Commit signing passwords, API keys, tokens, `local.properties`, APKs, or AABs.
- Publish an APK from an implementation worktree.
- Give Codex direct production, signing, or publication authority.
- Change the application ID or signing identity without an explicit approved migration plan.

## Source-control rules

Track source, required resources, local AAR dependencies, and the Gradle wrapper. Do not track:

- `.gradle/`
- `.idea/`
- `**/build/`
- `local.properties`
- `*.iml`
- APK/AAB files
- keystores or private-key material

Preserve executable mode on `gradlew`. Do not recursively normalize all file modes.

Before review, run:

```bash
git diff --check
./scripts/verify-android-baseline.sh
```

Report changed files, Gradle task results, warnings, generated APK metadata, and hashes. `NO-SOURCE` is not acceptable after the authentication cutover.

## Operator-authorized protected configuration maintenance

Some Android configuration files are intentionally protected from card implementation diffs. The trusted validator hashes protected build files before and after validation, and the deployment manager rejects changes to those paths. Do not weaken either guard or have a card worker edit them.

When a migration requires a protected configuration value (for example, the production `BASE_URL` in `app/build.gradle.kts`), handle that edit as a separate, explicitly authorized operator maintenance operation:

1. Obtain explicit operator authorization for the exact repository, protected setting, and intended value. A card plan or implementation approval alone does not authorize this source-maintenance step.
2. On `remillard-serv`, use the canonical `/opt/remihub-android` checkout as `alex`. Require a clean `master`, verify its current commit and GitHub `master`, and preserve the dedicated `github-remihub-app` remote. Change only the authorized setting, review the diff, commit it, and push by normal fast-forward. Verify the clean checkout and GitHub `master` resolve to the same commit. Never reset, rebase, or force-push.
3. Reconcile the Agent Android source baselines to that exact commit before producing a replacement candidate. The planning checkout is advanced from GitHub using the repository-specific SSH alias and `--ff-only`. The implementation service reads `/opt/remihub-agent/repositories/remihub-android-implementation.git`; this is a local bare source repository. Synchronize its `master` by importing a bundle made from the verified canonical `master`, as `remihub-agent`, and require a fast-forward from the expected old commit. Verify the implementation source `master`, GitHub `master`, and canonical checkout all identify the authorized commit. Preserve the existing card feature branch, frozen patches, validator artifacts, and review attempts.
4. Advance the card worktree only through its existing authorized correction lifecycle. The workspace manager's `refresh_base` path preserves tracked and untracked work in a named stash and retained `refs/remihub-preserved/*` ref, then fast-forwards and reapplies it. Verify the new implementation run reports the exact authorized base commit and that the protected configuration file matches that baseline before continuing. Do not manually edit card run metadata, replace frozen candidate artifacts, or retry review on a candidate with a stale base. If the card has no valid lifecycle transition to request the refresh, stop and investigate the execution blocker separately; do not improvise a bypass.
5. Run the normal trusted Android validator against the exact replacement candidate, obtain independent review, then use the protected signing/publishing helper only for the exact reviewed artifact. Human deployment approval remains a separate required gate.

## Agent security model

- Planning: read-only source, network denied, no signing or release authority.
- Implementation: writable only in approved card worktrees, network denied by default, no signing or publication access.
- Android validator: independently validates the exact reviewed candidate and produces an unsigned immutable artifact and manifest.
- Signing/publisher: protected fixed-purpose helper; signs and publishes only an exact approved artifact.

For cards touching both repositories, implement backward-compatible backend behavior first, validate backend health, then validate/build/sign/publish Android. Android publication failure does not automatically justify rolling back a healthy backward-compatible backend.
