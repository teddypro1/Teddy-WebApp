# Repository Structure

This document describes the **current, supported layout** of Teddy-WebApp. It is not a request to move all existing files into a new architecture.

## Top-level layout

```text
Teddy-WebApp/
├── app/                         # Android application module
│   ├── module.toml              # CodeAssist module/build configuration
│   └── src/
│       ├── main/
│       │   ├── kotlin/com.teddy.bpositive/
│       │   │   ├── MainActivity.kt
│       │   │   ├── data/        # Repositories, APIs, transport, local persistence
│       │   │   ├── messaging/   # Messaging domain rules and coordination
│       │   │   ├── model/       # Shared application models
│       │   │   ├── security/    # Encryption and secure-vault/session code
│       │   │   ├── ui/          # Compose screens, components, dialogs and theme
│       │   │   └── utils/       # Shared utility functions
│       │   └── res/             # Android resources
│       └── test/                # JVM unit tests
├── backend/
│   └── supabase/
│       ├── functions/           # Supabase Edge Functions
│       └── migrations/          # Historical/legacy migration files
├── supabase/
│   └── migrations/              # Canonical ordered database migration history
├── docs/
│   ├── architecture/            # Focused architecture references
│   ├── history/                 # Build, release and database history
│   ├── messaging/               # Messaging design and invariants
│   └── project/                 # Canonical project handoff and feature records
├── reference/
│   └── codeassist/              # IDE-specific reference material
├── web/                         # Website planning; no production web app yet
├── update.json                  # Public in-app update metadata
├── CHANGELOG.md
├── PROJECT_CONTEXT.md           # Pointer to canonical project context
└── README.md
```

## Android package responsibilities

For the current package ownership map and the staged feature-oriented target, see [Android Source Map](architecture/ANDROID_SOURCE_MAP.md). This is guidance for future incremental work; it does not mean production files have already been moved.


| Package | Responsibility |
|---|---|
| `data/` | Supabase APIs, repositories, sync, realtime, messaging persistence and transport |
| `messaging/domain/` | Platform-independent message state and synchronization rules |
| `model/` | Shared application data models |
| `security/` | Local encryption and secure-vault/session primitives |
| `ui/components/` | Shared Compose components |
| `ui/dialogs/` | Dialog and editor UI |
| `ui/screens/` | Application screens |
| `ui/screens/messaging/chat/` | Chat conversation UI components |
| `ui/screens/messaging/chatlist/` | Chat list UI components |
| `ui/theme/` | App theme and typography |
| `utils/` | Shared formatting, network and note helpers |

Keep Kotlin package declarations and directory names aligned. Prefer placing new code with the feature or responsibility it serves. Do not move established files solely to make the tree look different; update package declarations, imports, module source sets and tests together when a move is genuinely needed.

## Supabase source-of-truth rules

- Add new database migrations to `supabase/migrations/` using a unique timestamped filename.
- Treat `backend/supabase/migrations/` as retained historical/legacy material. Do not apply it as a second migration stream or delete it without auditing the live Supabase migration ledger and every file.
- Edge Function source belongs in `backend/supabase/functions/<function-name>/`.
- Keep server credentials in Supabase secrets, never in Android source or this repository.
- Review both migration directories before any database-related change.

## Documentation rules

- `docs/project/PROJECT_CONTEXT.md` is the canonical project handoff.
- Root `PROJECT_CONTEXT.md` is only a pointer; do not duplicate the master context there.
- Keep implemented behavior, planned work, and pending user verification clearly separate.
- Update the relevant architecture/feature document when behavior or ownership changes.
