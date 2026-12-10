# Development Workflow

## Standard Android change cycle

1. Read `docs/project/PROJECT_CONTEXT.md` and the relevant feature/architecture notes.
2. Inspect the live source and Supabase contract before changing behavior.
3. Keep a change focused. Preserve unrelated screens, navigation, data contracts and existing features.
4. Update the source and the relevant documentation together.
5. Review the diff for accidental credentials, generated files, local IDE state and unrelated formatting changes.
6. Commit the intended source changes to the established `main` branch.
7. Build in the cloud only when needed: either add the exact marker `[cloud-build]` to the pushed commit message, or manually start **GitHub Actions → Android Cloud Build → Run workflow**. Ordinary pushes to `main` do not run the Android build job.
8. Download the APK artifact and test it on the device. Report Cloud Build and runtime results separately.

## CodeAssist project notes

- The Android module remains configured through `app/module.toml` and the native CodeAssist workspace in `.platform/`.
- Keep the durable CodeAssist project metadata in `.platform/` when it is required by the workspace.
- Do not commit machine-local caches, local history, SDK paths, local properties, signing material or generated build output.
- The Cloud Build adapter lives only in `cloud-build/`; it must not replace or rewrite CodeAssist's native configuration.
- If a cloud build issue occurs, first inspect and adjust the isolated adapter. Do not change the app module configuration merely to satisfy CI unless the user separately approves that change.

## Cloud Build workflow

- `.github/workflows/android-cloud-build.yml` supports manual `workflow_dispatch` and an opt-in push trigger on `main`. The Android build job runs on a push only when the pushed HEAD commit's message contains the exact marker `[cloud-build]`; ordinary pushes create a skipped workflow run and do not consume a build runner. Manual **Run workflow** always runs the build. In the manual dialog, select Branch `main`: the workflow checks out that selected ref, so selecting `main` builds the complete repository snapshot at the latest `main` HEAD when the run is dispatched (not merely the newest commit's changed files).
- The workflow builds a Debug APK only, using Java 17, Android SDK 36 and the isolated Gradle project in `cloud-build/`.
- The adapter points to the existing source/resource directories under `app/src/` and mirrors the tracked `app/module.toml` settings and dependencies.
- The workflow copies `app/google-services.json` into the ignored `cloud-build/` working directory at runtime. No signing secrets are needed for Debug.
- The production Release signing key is not used, stored or uploaded. Release APK generation and GitHub Releases remain separate, explicitly approved tasks.
- To opt in from a commit, include `[cloud-build]` in its commit message, for example `fix: resolve chat layout [cloud-build]`. If a push contains several commits, the marker must be in the pushed head commit message for this workflow condition to match.
- A successful workflow proves cloud compilation for that commit; device behavior still requires installation and testing.
- Cloud Build verification: the first Android Debug APK workflow completed successfully on 2026-12-10 (run ID `48480589516`, commit `ca3535b139ad2ee2c2a6ec26073791fd86dc31ac`) and uploaded its artifact. The isolated adapter is verified for the Debug build path at that commit; future source changes still require a fresh run to validate their own compilation.

## Testing expectations

- JVM tests belong in `app/src/test/kotlin/`.
- Add focused tests for pure domain rules and deterministic data transformations where practical.
- Android/device checks are still required for lifecycle, notifications, storage, encryption, realtime, network transitions and UI behavior.
- A documentation-only change does not require an Android Build.
- Never describe a Build or device test as successful until its result has actually been observed.

## Database and backend change control

- Inspect both `supabase/migrations/` and `backend/supabase/migrations/` before database changes.
- Use only the canonical migration stream described in `docs/REPOSITORY_STRUCTURE.md`.
- Review RLS, grants, function security mode, search_path, Edge Function JWT settings and secret usage together.
- Do not deploy migrations, Edge Functions, or production configuration as part of an unrelated Android cleanup.

## Dependency maintenance

Dependabot checks GitHub Actions dependencies weekly and opens reviewable pull requests. Review action-version changes before merging; the workflow pins third-party actions to immutable commit SHAs.

## Automated repository check

A lightweight GitHub Actions workflow runs `scripts/check_repo_hygiene.py` on pushes to `main`, pull requests targeting `main`, and manual dispatch. It checks for selected high-confidence committed credential patterns, tracked local IDE history/signing files, required ignore rules and basic canonical migration inventory hygiene.

This workflow does **not** compile the Android module, run Android instrumentation tests, parse/execute SQL migrations, or verify deployed Supabase configuration. Android Debug APK compilation is handled by the opt-in/manual Cloud Build workflow described above.
