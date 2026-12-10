# Isolated Android Cloud Build

This directory is a separate Gradle adapter for GitHub Actions. It reads the existing Android
source and resources from `../app/src/`; it does not move, rewrite, or replace CodeAssist's
native project configuration.

## Run

Use GitHub Actions → **Android Cloud Build** → **Run workflow** on `main`.

The workflow currently builds **Debug APK only** and uploads it as a 7-day artifact. It does not
use the production release keystore and does not publish a GitHub Release.

## Source of configuration

The Android namespace, SDK levels, app version, Compose setting, source-set paths and dependency
versions mirror the tracked `app/module.toml` configuration as currently recorded. The adapter
uses a separately pinned Gradle/Android Gradle/Kotlin toolchain because the CodeAssist native
builder does not expose a Gradle wrapper or Gradle build files in this repository.

## Safety boundary

- Do not add Gradle files to `app/` or modify `.platform/workspace.json` for this adapter.
- Do not change `app/module.toml` to make the cloud build work without separately reviewing the
  effect on CodeAssist.
- The workflow copies the tracked `app/google-services.json` into this directory on the runner;
  the copied file is ignored and is not committed as a second copy.
- Release signing is intentionally not configured. Never upload the production keystore or its
  passwords to this workflow.
- The first successful Cloud Build is not yet verified. If the first run exposes a mismatch
  between CodeAssist's native build and the Gradle adapter, fix the adapter only and keep the
  existing CodeAssist build configuration untouched.
