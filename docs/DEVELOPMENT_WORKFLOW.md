# Development Workflow

## Standard Android change cycle

1. Read `docs/project/PROJECT_CONTEXT.md` and the relevant feature/architecture notes.
2. Inspect the live source and Supabase contract before changing behavior.
3. Keep a change focused. Preserve unrelated screens, navigation, data contracts and existing features.
4. Update the source and the relevant documentation together.
5. Review the diff for accidental credentials, generated files, local IDE state and unrelated formatting changes.
6. Commit the intended source changes to the established `main` branch.
7. In CodeAssist 3.48.2, use **Source Control → Pull**, then **Build**.
8. Test the affected feature on a device and report Build and runtime results separately.

## CodeAssist project notes

- The Android module is configured through `app/module.toml`.
- Keep the durable CodeAssist project metadata in `.platform/` when it is required by the workspace.
- Do not commit machine-local caches, local history, SDK paths, local properties, signing material or generated build output.
- Do not replace the CodeAssist workflow with assumed Gradle commands or add an unverified build pipeline. Reassess the module configuration before introducing CI.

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

This workflow does **not** compile the Android module, run Android instrumentation tests, parse/execute SQL migrations, or verify deployed Supabase configuration. The Android Build and device regression cycle remains in CodeAssist.
