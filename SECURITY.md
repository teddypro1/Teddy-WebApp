# Security Policy

## Supported application

Security reports should identify the affected Teddy-WebApp revision and, where relevant, the Android app version or deployed Supabase Edge Function.

## Reporting a vulnerability

Please do not publish passwords, access tokens, private keys, service-role keys, Firebase service-account JSON, personal data, or an exploitable vulnerability in a public issue.

Use GitHub's private vulnerability reporting feature for this repository if it is enabled. Otherwise, contact the repository owner through a private GitHub communication channel and include:
- A concise description and impact.
- The affected file, endpoint, function, or app version.
- Reproduction steps that do not expose real user data.
- A suggested mitigation, if known.

Allow the maintainer reasonable time to investigate and prepare a fix before public disclosure.

## Credential handling

- Supabase publishable/anon keys are client identifiers, not substitutes for authorization. Enforce access through authentication, Row Level Security, and server-side checks.
- Never commit Supabase service-role keys, database passwords, ImageKit private keys, Firebase service-account credentials, signing keys, access tokens, or populated environment files.
- Keep privileged credentials in Supabase Edge Function secrets or the appropriate private deployment configuration.
- If a credential is exposed, revoke/rotate it at the issuing provider. Removing it from the latest commit does not remove it from Git history.
- Treat user records, message content, local encrypted stores, and diagnostic exports as private data.

## Security review boundaries

A source review is not a penetration test. Verify deployed Edge Function settings, RLS policies, database grants, storage policies, provider restrictions, and GitHub security settings independently.

## GitHub repository settings (owner action)

At the 2026-12-09 repository audit, the `main` branch was not protected. Source commits cannot enable GitHub account/repository settings.

Recommended one-time owner review:

1. Open **Repository Settings → Code security and analysis**. Enable secret scanning and push protection when the repository plan/settings make them available.
2. Open **Repository Settings → Rules → Rulesets** and create a ruleset targeting `main`.
3. Prevent branch deletion and force pushes. Keep direct owner pushes allowed if continuing the established direct-to-`main` workflow.
4. Do not require pull requests, signed commits or CI status checks unless the project intentionally changes its direct-push workflow and the required checks/signing are already configured.
5. Revisit these settings when a verified Android build workflow exists.

The repository hygiene workflow checks committed source for selected high-confidence credential patterns. It is a defense-in-depth check, not a replacement for GitHub secret scanning, provider-side key restrictions, credential rotation or a security audit.
