# Teddy-WebApp — Release & In-App Update History

Last reconstructed: 2026-11-20.

## Release policy

- Releases are published only after explicit user approval.
- Preserve the same signing key for Android in-place updates.
- Verify the actual APK, application ID, versionCode, signing compatibility, download URL and SHA-256 before changing public update metadata.
- Never invent an APK checksum or asset size.
- Keep `minimumSupportedVersionCode` unchanged unless the user explicitly approves a mandatory-update policy change.
- Historical releases are preserved by default. A specific, explicit owner approval may authorize removal or replacement; record the approval and resulting migration here.

## v1.0.0 — first public release

- Release: https://github.com/teddypro1/Teddy-WebApp/releases/tag/v1.0.0
- APK: https://github.com/teddypro1/Teddy-WebApp/releases/download/v1.0.0/app-release.apk
- Recorded size: 8,318,017 bytes (about 8.3 MB).
- Recorded SHA-256: `a4f47c0af1b3e6a13cb788d7e2f7d0c4f7e523a49b33632de5bdd65e18e08892`.
- User reported physical-device installation test successful.
- Product limitation: v1.0.0 predates the in-app updater, Admin Panel and push notifications. An installed v1.0.0 binary cannot be expected to show an in-app update prompt for v1.0.1 when the updater code was not included in that binary. Users on that version need an appropriate manual upgrade path.

## v1.0.1 — second public release

- VersionName: `1.0.1`; VersionCode: `2`.
- Config source: `app/module.toml`.
- Main version bump merge commit: `706f9d13cf94a4547899b66c790b191391520015` (PR #4).
- Metadata publication commit: `ffa9e12e05afcc06abc99aae1f190968425a3bb7`.
- Release tag: v1.0.1 (user-published).
- User-reported test: download, SHA-256 verification, Android Package Installer prompt and installation/update all succeeded.
- A screenshot showed approximately 9.3 MB download; exact size and checksum should be fetched from live release/update.json rather than copied from an estimate.

## In-app update client requirements

- Check on every app launch regardless of authentication state.
- If offline or the check fails, allow normal app use.
- Optional update: show Later; suppress repeat prompt no more than once per calendar day per version; no Skip option.
- Mandatory update: when installed versionCode is below `minimumSupportedVersionCode`, block use until update.
- Download APK in-app with progress and total size.
- Verify SHA-256 before invoking Android Package Installer.
- APK hosted on GitHub Releases; metadata hosted in root `update.json` on main.
- No Supabase database change is required for the update metadata feature.

## In-app update implementation Builds 15–21

| Build | Main implementation | Commit / merge | Status |
|---|---|---|---|
| 15 | Account-independent update checker, Settings status and metadata model/repository | `2ec4f75f8b` | User-confirmed Build |
| 16 | Optional/mandatory prompts and initial download action | `289733cbe2` | User-confirmed Build |
| 17 | Kotlin warning/null-check cleanup | `0e5ef6a0ff` | User-confirmed Build |
| 18 | In-app APK download, progress, SHA-256, Package Installer, FileProvider | `0ebcc18313`, `8124b59bb8`, `725bcdaf1e`, `de4cd01fda` | User-confirmed Build and reported working |
| 19 | Production metadata URL points to raw main/update.json | `6f5621ac45` (PR #3 merge) | Merged; verify current source when changing |
| 20 | Version bump to 1.0.1 / code 2 | `706f9d13cf` (PR #4 merge) | User-confirmed Build |
| 21 | Manual Settings check bypasses Later suppression, visible loading and fade transition | `15826afa4f`, `e2e1c5d43e` | **User-confirmed successful Build and completed tests (2026-11-20)** |

## Current live update metadata (verified 2026-11-20)

Fetched from `main/update.json`:
- `enabled`: true
- `latestVersionName`: `1.0.1`
- `latestVersionCode`: 2
- `minimumSupportedVersionCode`: 1
- `downloadUrl`: v1.0.1 GitHub Release APK
- `sha256`: current metadata contains the checksum; fetch live file before reusing or editing it.
- Production metadata URL: `https://raw.githubusercontent.com/teddypro1/Teddy-WebApp/main/update.json`.

Do not store a stale checksum in this history file; the live update.json is authoritative.

## Signing safety

Historical keystore identity (non-secret metadata only):
- File: `teddywebapprelease.jks`
- Keystore name: `TeddyWebAppRelease`
- Alias: `teddywebapp`

Never request, expose, commit or upload the keystore password, keystore file, signing credentials or private keys. Preserve a safe backup. Never publish a release or replace update metadata without explicit user approval and verified artifact details.


## 2026-12-10 — Production-signed v1.0.1 replacement preparation

- The owner explicitly approved removing the two existing public GitHub Releases (v1.0.0 and v1.0.1) and publishing the newly built Production Release APK as the first official release built with the current cloud Release workflow.
- The replacement APK is built from the current Release workflow run **48506521329** (successful). Artifact ID: **16385296263**. The artifact ZIP was downloaded and inspected; it contains one APK.
- Extracted APK filename in the workflow artifact: `TeddyWebAppCloudBuild-release.apk`.
- Extracted APK size: **11,382,263 bytes**.
- Extracted APK SHA-256: `7569b8f50c8a61462fa3240d126ad798d2ceac9dc4033db13eb964085021ae82`. This is the APK checksum, not the enclosing artifact ZIP checksum.
- APK is configured as VersionName `1.0.1`, VersionCode `2`, application ID `com.teddy.bpositive`.
- The replacement Production Release signing certificate differs from the historical v1.0.1 certificate. Existing installs signed with the old certificate cannot update in place using this APK; users must uninstall the old-signed app and install the replacement. Uninstalling may remove locally stored app data. Do not claim signing compatibility.
- The replacement should use tag `v1.0.1` and upload the extracted APK with asset filename `app-release.apk`, matching the established download URL in `update.json`.
- Owner-side GitHub UI actions remain pending: delete both old Releases and their tags, create a new `v1.0.1` Release, and upload the replacement APK as `app-release.apk`. Do not change `update.json` until the new release asset is publicly available and its download URL is verified; the existing metadata remains pointed at the still-existing old release until that point.
- The new APK checksum above is verified from the extracted APK file. The artifact ZIP checksum is a different value and must never be placed in `update.json`.


## 2026-12-10 — v1.0.1 published with the Production signing certificate (LIVE RELEASE VERIFIED)

This section is the authoritative final state and supersedes the earlier “Production-signed v1.0.1 replacement preparation” note above.

- The owner deleted the previous Releases/tags and published a fresh GitHub Release at tag `v1.0.1`.
- Live Release: https://github.com/teddypro1/Teddy-WebApp/releases/tag/v1.0.1
- Release title: `Teddy B Positive v1.0.1`; published 2026-12-10.
- Uploaded asset filename: `TeddyWebAppCloudBuild-release.apk`.
- Verified asset size: **11,382,263 bytes**.
- Verified APK SHA-256: `7569b8f50c8a61462fa3240d126ad798d2ceac9dc4033db13eb964085021ae82`.
- Verified download URL: https://github.com/teddypro1/Teddy-WebApp/releases/download/v1.0.1/TeddyWebAppCloudBuild-release.apk
- Verified package metadata: application ID `com.teddy.bpositive`, VersionName `1.0.1`, VersionCode `2`.
- Production signing certificate SHA-256 fingerprint: `78:AD:2D:DC:C3:53:CB:A0:0B:42:A1:13:F8:BA:F2:50:4D:CE:BE:95:43:6E:ED:90:76:72:C6:2F:E8:FB:60:D7`. This is public certificate fingerprint metadata only; never record or expose the private key or keystore credentials.
- The earlier CodeAssist signing certificate fingerprint was `45:B6:DB:7D:B8:58:F8:16:0E:6B:74:D0:9C:23:42:E1:07:AD:C5:86:D0:82:9D:EE:35:E2:4B:B6:52:8D:BA:48`. The certificates differ, so an APK signed with the previous certificate cannot be updated in place by this Production-signed APK.
- Installation guidance: uninstall the old-signed app, then install the new APK. Uninstalling may delete locally stored app data; communicate this before users proceed.
- Owner tested the release on two phones and reported that it works well. The old-signed installation on another phone did not receive an in-app update; this is expected because Android rejects an update whose signing certificate does not match.
- Live `main/update.json` was corrected and verified to advertise this exact asset URL and APK SHA-256. `minimumSupportedVersionCode` remains `1`; no forced-update policy change was made.
- Metadata correction commit: `58516838982e1cfc29caa06f7c6b4d908ebd9945` — “Fix v1.0.1 in-app update APK URL and SHA-256”.
- Current update metadata URL: https://raw.githubusercontent.com/teddypro1/Teddy-WebApp/main/update.json

Verification notes:
- GitHub Release API reported the asset digest as `sha256:7569b8f50c8a61462fa3240d126ad798d2ceac9dc4033db13eb964085021ae82` and the exact asset size above.
- The public `update.json` was fetched from main and its `downloadUrl` and `sha256` matched the Release asset.
- User device testing is user-reported; no additional automated end-to-end installation test is implied.


## 2026-12-10 — v1.0.2 Production Release Build verified; publication pending

- VersionName: `1.0.2`; VersionCode: `3`; application ID: `com.teddy.bpositive`.
- Version values are synchronized in `app/module.toml` and `cloud-build/build.gradle.kts`.
- Successful Production Cloud Release workflow run: **48536381915**; source commit: `a09c4b74162f8dc7959ae3d86a8d969e90b276ee`.
- Artifact ID: **16401385917**; artifact name: `teddy-webapp-release-a09c4b74162f8dc7959ae3d86a8d969e90b276ee`; contains one APK named `TeddyWebAppCloudBuild-release.apk`.
- Extracted APK size: **11,382,267 bytes**.
- Extracted APK SHA-256: `fa33740416f184b9e369b7a4e62444694d395b1f0a374645163745c4154d182f`.
- Inspected the binary Android manifest: package `com.teddy.bpositive`, VersionName `1.0.2`, VersionCode `3`, compile SDK 36.
- Extracted the APK v2 signing certificate and verified its SHA-256 fingerprint is `78:AD:2D:DC:C3:53:CB:A0:0B:42:A1:13:F8:BA:F2:50:4D:CE:BE:95:43:6E:ED:90:76:72:C6:2F:E8:FB:60:D7`, matching the currently published v1.0.1 Production signing certificate. This preserves Android signing identity for in-place update compatibility.
- GitHub Actions confirmed the Production keystore and alias validation step, `assembleRelease` success, and artifact upload success.
- Artifact retention is 7 days from creation (created 2026-12-10; expires 2026-12-17).
- GitHub Release publication is still pending explicit owner approval. Do not change `update.json` until the new public Release asset is uploaded and its exact URL is verified.
- Current public `update.json` remains on v1.0.1 / code 2 and its verified old APK URL/checksum. No public release or metadata update is claimed.


## 2026-12-18 — v1.0.3 Production Release preparation

- Current published baseline: v1.0.2 / VersionCode 3, package `com.teddy.bpositive`; live Release: https://github.com/teddypro1/Teddy-WebApp/releases/tag/v1.0.2.
- The live `main/update.json` was checked before preparation and still points to the verified v1.0.2 APK asset and SHA-256 `fa33740416f184b9e369b7a4e62444694d395b1f0a374645163745c4154d182f`; `minimumSupportedVersionCode` remains `1`.
- Prepared next version: VersionName `1.0.3`, VersionCode `4`, application ID `com.teddy.bpositive`. Synchronized in `app/module.toml` and `cloud-build/build.gradle.kts`.
- What's New draft: more reliable chat push notification delivery; persistent delivery-acknowledgement queuing and retry; strict recipient validation; improved message delivery/read synchronization; general messaging stability.
- Production Cloud Release workflow remains manually dispatched at `.github/workflows/android-cloud-release-build.yml`. Owner must run it and download the resulting `TeddyWebAppCloudBuild-release.apk` artifact.
- Production Cloud Release workflow run **50291017437** succeeded on `main` at source commit `1ed0eca81489af24273eb6808d922442cc36eb7f`; job steps confirmed Production signing configuration, Release APK assembly, and artifact upload all succeeded.
- Artifact ID: **17222509272**; artifact ZIP size: **10,789,052 bytes**; expires **2026-12-25 12:03:37 UTC**. The artifact was downloaded and its APK was byte-for-byte compared with the APK supplied by the owner; both SHA-256 hashes match.
- Verified APK asset filename: `TeddyWebAppCloudBuild-release.apk`; size **11,432,239 bytes**; SHA-256 **`ad900185c17b0fd3d80e0659b0a9031f904f59d7db374b740d66a0c7a76201db`**.
- Binary Android manifest verified: package `com.teddy.bpositive`, VersionName `1.0.3`, VersionCode `4`, compile SDK 36.
- APK v2 signing certificate fingerprint: **`78:AD:2D:DC:C3:53:CB:A0:0B:42:A1:13:F8:BA:F2:50:4D:CE:BE:95:43:6E:ED:90:76:72:C6:2F:E8:FB:60:D7`**, matching the existing Production Release certificate used for v1.0.1 and v1.0.2. The v2 signer signature over signed data was cryptographically verified.
- GitHub Release publication and `update.json` update remain pending owner publication of the APK asset. After publication, verify the public asset URL/digest and then update metadata in a separate commit; keep `minimumSupportedVersionCode` at `1`.


## 2026-12-18 — v1.0.3 published and in-app update metadata verified

- Owner-published GitHub Release: https://github.com/teddypro1/Teddy-WebApp/releases/tag/v1.0.3 (published 2026-12-18; tag `v1.0.3`, target `main`).
- Public asset: `TeddyWebAppCloudBuild-release.apk`; size **11,432,239 bytes**; GitHub asset digest **`sha256:ad900185c17b0fd3d80e0659b0a9031f904f59d7db374b740d66a0c7a76201db`**.
- Public download URL verified: https://github.com/teddypro1/Teddy-WebApp/releases/download/v1.0.3/TeddyWebAppCloudBuild-release.apk.
- GitHub asset size and digest exactly match the APK previously verified against successful Production Cloud Release workflow run **50291017437**, artifact **17222509272**.
- Updated root `update.json` on `main` to VersionName `1.0.3`, VersionCode `4`, the verified public download URL and APK SHA-256. `minimumSupportedVersionCode` remains **1**.
- Release notes in metadata describe improved push delivery reliability, persistent delivery-acknowledgement retry, recipient validation, delivery/read synchronization and general stability.
- User publishes GitHub Releases manually; this Release was verified after the owner confirmed publication. No claim of in-app installation/device testing is made here.


## 2026-12-18 — Instant composer and durable recipient ACK implementation

- Added a local Compose expansion/focus path for the chat composer; it performs no network or database work.
- Foreground Realtime messages now become ACK-eligible only after encrypted local persistence succeeds.
- FCM ACK processing verifies or fetches and durably stores the full canonical message before updating message_receipts; immediate processing is attempted and JobScheduler remains the persistent retry path.
- Added single-flight ACK processing and body/token-free latency diagnostics for incoming persistence and recipient ACK completion.
- Existing send RPC, stable client_message_id, encrypted outbox, receipt contract, Realtime schema, RLS, database triggers and Edge Function remain unchanged.
- One source/documentation commit requests Android Debug Cloud Build. Two-device/device-runtime verification is still pending; a successful build alone does not prove end-to-end delivery latency.

## 2026-12-18 — Cursor-based chat history pagination

- Added keyset pagination for older conversation history: newest 100 rows on initial load, followed by 50-row older pages near the oldest end.
- Uses the stable `(created_at, id)` cursor with descending server ordering; each page also hydrates delivery/read receipts.
- Older pages merge with the latest repository cache snapshot, retaining pending outbox rows and Realtime updates received during a fetch. Stable LazyColumn keys and reverse layout preserve the reading anchor.
- Existing encrypted SQLite history remains the offline source and persists all loaded pages.
- No send/outbox, delivery ACK, receipt, Realtime, backend schema/RPC/RLS, notification or composer changes.
- Source commit: recorded in GitHub history.
- Android Debug Cloud Build: pending. Device validation: pending.

## 2026-12-18 — Chat scrolling and rendering performance optimization
- Reduced repeated message-row work by remembering the reverse-order message view and memoizing timestamp/date formatting for stable message rows.
- Moved older-history prefetch trigger from 8 to 16 rows before the oldest edge to provide more network runway without changing the user's visible scroll anchor.
- Serialized repeated Jump to Latest button actions with a coroutine mutex while retaining Compose's native lazy-list animated scroll and virtualization.
- Existing pagination, encrypted SQLite cache, Realtime, receipts, outbox, message ordering, and scroll-position preservation remain unchanged. Device profiling/runtime verification is still pending.


## 2026-12-18 — Priority-aware immediate send path

- Newly tapped messages are durably enqueued on a dedicated executor and sent directly through a bounded fast-send executor, rather than waiting behind the general pending-outbox scan.
- The retry JobScheduler remains active for crash/offline recovery; stable client_message_id, in-flight ownership, encrypted SQLite persistence and monotonic receipt reconciliation remain intact.
- No backend contract or schema changed. Cloud Debug Build and two-device latency/failure testing remain required.


## 2026-12-18 — Dependency-first send scheduling refinement
- Reduced the send critical path to optimistic publication, encrypted durable outbox enqueue, and direct idempotent RPC dispatch; encrypted conversation-preview persistence now runs on a separate deferred executor.
- Deferred preview updates are guarded against overwriting a newer conversation preview or regressing an ACK/receipt status if the network path wins the race.
- Added executor queue-wait and deferred-preview timing diagnostics. Device latency and two-account E2E checks remain pending.
- Also removed synchronous conversation-summary SQLite persistence from the Send-button path: optimistic preview updates memory immediately, while the encrypted preview snapshot is written by the deferred executor after fast-send dispatch.


## 2026-12-23 — One-to-one audio call backend and media foundation
- Added an additive, review-pending Supabase migration for direct-chat-only call sessions and SDP/ICE signaling. Participant-only RLS, RPC-only mutations, server-derived actor identity, busy-user serialization, 45-second ringing expiry, bounded signaling payloads and validated call-state transitions are included.
- Added an audio-only WebRTC engine foundation with SDP offer/answer, ICE candidate callbacks, mute, speaker routing, Android audio focus restoration and microphone permission enforcement.
- Pinned the WebRTC Android SDK and declared microphone/audio/foreground-service permissions. No call UI, Supabase Realtime client adapter, incoming-call FCM delivery, foreground service implementation or TURN credential issuer is included yet.
- The Supabase migration is committed for review but has **not** been applied to the production project. No production database, chat push pipeline, release metadata or signing configuration was changed.
- Cloud Debug Build and physical two-device call verification are pending.


## 2026-12-23 — Audio-only WebRTC package-size refinement
- Replaced the full WebRTC AAR with the prefixed stripped variant for the audio-only scope. This avoids bundling unused software video codecs; Kotlin imports use the `livekit.org.webrtc` namespace.
- The selected artifact is pinned to `io.github.webrtc-sdk:android-prefixed-stripped:150.7871.09`; Cloud Debug Build verifies Maven resolution and compilation.


## 2026-12-25 — v1.0.4 Production Release preparation

- Prepared VersionName `1.0.4`, VersionCode `5`, application ID `com.teddy.bpositive`; synchronized in `app/module.toml` and `cloud-build/build.gradle.kts`.
- Staged the next release's GitHub Release page and APK asset URLs in the additive `nextRelease` section of root `update.json`. The active v1.0.3 metadata remains unchanged so existing users are not offered an APK before it exists.
- The v1.0.4 APK SHA-256 is intentionally unset until the exact Production Release APK has been built and inspected. After the user uploads that APK to the v1.0.4 GitHub Release, promote the staged metadata into the active fields and set the verified APK SHA-256. Never reuse the v1.0.3 checksum.
- Release workflow: `.github/workflows/android-cloud-release-build.yml`; dispatch manually, download `TeddyWebAppCloudBuild-release.apk` from the workflow artifact, then publish it as the matching v1.0.4 Release asset. No GitHub Release was created or published by this preparation.


## 2026-12-31 — v1.0.5 Production Release published and verified

- Live GitHub Release: https://github.com/teddypro1/Teddy-WebApp/releases/tag/v1.0.5 (published 2026-12-30).
- Release asset: `TeddyWebAppCloudBuild-release.apk`; size **45,580,260 bytes**.
- GitHub asset SHA-256: `5e31e9887225e66ed440dc260d7d92896760999c77eca1190f033f0af08f4b44`.
- Verified public download URL: https://github.com/teddypro1/Teddy-WebApp/releases/download/v1.0.5/TeddyWebAppCloudBuild-release.apk.
- Release identity: package `com.teddy.bpositive`, VersionName `1.0.5`, VersionCode `6`.
- Live `main/update.json` advertises the same version, URL and SHA-256; `minimumSupportedVersionCode` remains `1`.
- This records the live GitHub Release metadata. It does not independently claim device-side installation or in-app update testing.

## 2026-12-31 — v1.0.6 Production Release preparation

- Current published baseline verified from GitHub Releases: v1.0.5 / VersionCode 6.
- Prepared next version: VersionName `1.0.6`, VersionCode `7`, package `com.teddy.bpositive`.
- Version values are synchronized in `app/module.toml` and `cloud-build/build.gradle.kts`.
- Release notes / What's New content are pending the final included change list; do not invent feature claims.
- Production Release workflow: `.github/workflows/android-cloud-release-build.yml`; the owner manually dispatches **Android Cloud Release Build** on `main`.
- Download the resulting `TeddyWebAppCloudBuild-release.apk` artifact and verify package ID, versionName, versionCode, file size, SHA-256 and Production signing-certificate continuity against the currently published Release before publishing.
- Do not change `update.json` until the exact APK has been inspected and the owner has published the matching v1.0.6 Release asset. Preserve `minimumSupportedVersionCode = 1` unless the owner explicitly approves a policy change.
- No v1.0.6 APK has been built or published by this preparation.
