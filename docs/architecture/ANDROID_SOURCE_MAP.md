# Android Source Map

This document records the current Android source layout and the safe direction for future organization work. It intentionally does not move production files.

## Current source root

`app/src/main/kotlin/com.teddy.bpositive/`

The current CodeAssist project stores the package root in a directory literally named `com.teddy.bpositive`. Kotlin package declarations remain the source-level namespace. Do not rename this directory or convert it to nested `com/teddy/bpositive` directories without first testing the change in CodeAssist 3.48.2 and confirming that the module source scanner discovers every file.

## Current package ownership

| Current package | Current responsibility | Refactor guidance |
|---|---|---|
| `MainActivity.kt` | Application entry point, top-level navigation and app coordination | Keep as the composition root. Extract only isolated responsibilities with tests and a reviewed dependency map. |
| `data/` | Supabase clients/auth, repositories, APIs, realtime, sync, messaging persistence, notification token handling and update metadata | This is the broadest package. Inventory dependencies before splitting by feature. |
| `messaging/domain/` | Platform-independent conversation search, delivery state machine and sync coordination | Keep Android UI and Supabase SDK dependencies out of this package. Add deterministic JVM tests. |
| `model/` | Shared app models | Keep models small and avoid turning this into a catch-all package. |
| `security/` | Note encryption, encrypted vault storage and vault session primitives | Treat as a high-risk boundary. No mechanical moves or behavior changes without security-focused tests. |
| `ui/components/` | Shared Compose components and top bars | Keep reusable visual primitives here. |
| `ui/dialogs/` | Profile editor, image crop and note deletion dialogs | Keep dialog-specific UI together; move feature-specific dialogs only with their feature. |
| `ui/screens/` | Home, notes, profile, inbox, admin, vault and messaging screen entry points | The package is feature-heavy; future work can split by feature after mapping state ownership and navigation. |
| `ui/screens/messaging/chat/` | Chat conversation UI components | Keep chat-only presentation code grouped here. |
| `ui/screens/messaging/chatlist/` | Conversation list, list navigation, actions and suggested contact UI | Keep chat-list-only UI grouped here. |
| `ui/theme/` | App theme, typography and visual tokens | Keep global theme definitions centralized. |
| `utils/` | Date/time, network and note helpers | Keep only genuinely cross-feature utilities here; avoid adding feature business rules. |

## Safe target direction

The preferred long-term direction is feature-oriented ownership without forcing a multi-module Gradle conversion:

- `core/`: shared auth/network/storage/security primitives that have stable cross-feature ownership.
- `feature/notes/`: note models, note repositories/sync adapters and note UI.
- `feature/messaging/`: conversation domain, delivery/sync rules, messaging data adapters and messaging UI.
- `feature/profile/`: profile data and profile UI.
- `feature/inbox/`: inbox data and inbox UI.
- `feature/vault/`: vault UI and vault-specific orchestration, while keeping cryptographic primitives isolated.
- `feature/admin/`: admin-only UI and admin data access.
- `design/`: shared Compose components and theme.

This is a target map, not a claim that these packages already exist. Keep the existing package root and CodeAssist module configuration unless a separately verified migration is approved.

## Required sequence before moving a Kotlin file

1. Record the current package declaration and every import/reference to the type.
2. Check reflection, serialization, navigation route registration, manifest references and any string-based class lookup.
3. Move one cohesive group only; update package declarations and imports in the same change.
4. Add or update JVM tests for pure domain behavior.
5. Confirm CodeAssist recognizes the source files and the module's existing Build succeeds.
6. Run device regression checks for affected navigation, storage, realtime, encryption and lifecycle behavior.
7. Update this map and the canonical project context after the move is verified.

## Explicit no-touch boundaries

- Do not combine package cleanup with changes to Supabase schema, migrations, RLS, grants or Edge Functions.
- Do not move or rename encryption/session code as a cosmetic cleanup.
- Do not split `MainActivity.kt` without tracing navigation and lifecycle ownership.
- Do not introduce a Gradle wrapper, multi-module setup or CI Android build based on assumptions; the project is configured through `app/module.toml` and CodeAssist.
