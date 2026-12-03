# Teddy Project — Repository Strategy

**Status:** Adopted  
**Effective date:** 2026-12-03  
**Primary application repository:** [teddypro1/Teddy-WebApp](https://github.com/teddypro1/Teddy-WebApp)  
**UI/UX laboratory:** [teddypro1/Teddy-UI](https://github.com/teddypro1/Teddy-UI)

## 1. Purpose

Teddy-WebApp and Teddy-UI are two separate repositories with complementary responsibilities. They are not competing application implementations.

- **Teddy-WebApp is the Main Application repository.** It owns the actual product, application architecture, backend integrations, database access, authentication, business logic, and production-ready UI.
- **Teddy-UI is the UI/UX experimentation and testing repository.** It is the safe workspace for exploring, prototyping, refining, and validating interface ideas before they are deliberately implemented in Teddy-WebApp.

## 2. Responsibility boundaries

### Teddy-WebApp — Main Application

All production application capabilities belong here, including:

- Android application and future approved client platforms.
- Backend/API integrations and privileged backend workflows.
- Supabase authentication, PostgreSQL/database access, Row Level Security and realtime features.
- Application data models, repositories, business rules, persistence and synchronization.
- Production navigation, screens, UI components, accessibility and app-wide design integration.
- Integration, regression, security and release verification.

Teddy-WebApp's live source and deployed configuration define what is implemented. Documentation must distinguish implemented functionality from planned work.

### Teddy-UI — UI/UX Lab

This repository is dedicated to:

- UI component experiments and reusable visual prototypes.
- Layout, spacing, typography, color, shape and responsive behavior.
- Interaction patterns, animations, transitions and visual states.
- Isolated previews and sample/demo screens.
- Visual comparison, usability refinement and acceptance of proposed UI behavior.

Keep this repository lightweight and independent. Prefer mock/sample data and local preview state. Do not copy production credentials, service-role keys, private configuration, or production user data into Teddy-UI. Do not build a second production backend or duplicate Teddy-WebApp's business logic here.

## 3. Standard promotion workflow

1. **Explore in Teddy-UI:** implement the proposed component or interaction in isolation.
2. **Verify in Teddy-UI:** pull the change, Build when source/configuration changes require it, and inspect Live Preview or a device as appropriate. Record the evidence and unresolved limitations.
3. **Accept the design:** only promote a change after its intended visual and interaction behavior is reviewed and accepted.
4. **Port into Teddy-WebApp:** adapt the accepted UI to the Main App's theme, architecture, state, accessibility, navigation and real data flow. Do not blindly copy demo scaffolding or mock data.
5. **Integrate and regression-test:** verify the Main App Build and the affected runtime behavior. Preserve existing backend, database, authentication, synchronization and messaging behavior unless a separate change explicitly requires modifying them.
6. **Document both sides:** record the experiment and its acceptance in Teddy-UI; record the production implementation and verification in Teddy-WebApp. Link the relevant commits where practical.

A successful Build proves compilation for the tested revision; it does not by itself prove visual acceptance or runtime correctness. Track Build, Preview, device and automated-test evidence separately.

## 4. Cross-repository rules

- Keep both repositories on their established `main` branch unless the user explicitly changes the branch policy.
- Teddy-UI is not a runtime dependency of Teddy-WebApp. The production app must remain buildable and understandable independently.
- Teddy-WebApp is the source of truth for production behavior, backend contracts, data models and security rules.
- Teddy-UI is the source of truth only for an experiment's prototype and its recorded visual behavior until that design is accepted and ported.
- When a prototype differs from Main App architecture or constraints, adapt it to Teddy-WebApp rather than weakening production architecture to match demo code.
- Do not copy secrets, production records, or privileged backend logic into the UI lab.
- A UI change is not considered implemented in the Main App until its Teddy-WebApp source commit exists and the required Main App verification is recorded.

## 5. Change and documentation records

For each meaningful experiment, record its goal, changed component/files, acceptance criteria, tested revision and verification state. When promoted, record the Teddy-UI source reference and the corresponding Teddy-WebApp implementation commit.

Update each repository's README, architecture/workflow documentation and relevant feature/build records when responsibilities or implementation materially change. Documentation-only commits do not require an Android app Build; pull and review the updated documents.

## 6. Decision summary

| Repository | Official role | Owns |
|---|---|---|
| Teddy-WebApp | Main Application | Production app, backend, database, integrations, business logic and final UI |
| Teddy-UI | UI/UX Lab | Prototypes, component experiments, visual/interaction testing and refinement |

This strategy is the shared operating agreement for future Teddy development.
