# My Life 2027 — Personal Life Tracker

## Product placement
- Entry point: Android app Settings → My Life 2027.
- 2027 is the first tracked year. The initial selected date is the current date when it falls in 2027; otherwise it starts at 2027-01-02.
- The user can create, partially save, revisit and update one record per date.

## Daily record sections
- Daily schedule, tasks and completion notes; wake time, exercise, walk, sports, daytime nap and night sleep.
- Breakfast, lunch, dinner and water intake.
- Fajr, Dhuhr, Asr, Maghrib and Isha with status/time.
- Study duration/details, English vocabulary count/list, Duolingo completion/lesson count.
- Total phone time and manually entered top-five apps with durations.
- Independent happy/sad/angry percentages and reflection.
- Expenses and reasons.
- Teddy-WebApp repository work log.
- Special-day flag/reason and additional notes.

## Storage and privacy
- Table: `public.daily_life_entries`.
- One row per `(user_id, entry_date)`; JSONB payload stores the evolving daily form fields.
- Row Level Security is enabled. SELECT/INSERT/UPDATE/DELETE policies require `auth.uid() = user_id`.
- Table privileges are revoked and explicitly granted only to `authenticated`; `anon` has no table access. The timestamp trigger function's direct EXECUTE privileges are also revoked from PUBLIC/anon/authenticated.
- No admin-panel feature or service-role function is provided for reading these records.
- The current app Admin Panel and other signed-in users cannot read another account's rows. Supabase project owners/operators with direct database privileges remain privileged infrastructure administrators; this is not end-to-end encryption.
- Do not log payloads or include diary contents in analytics/crash reports.

## Current implementation boundary
- Android UI supports draft / in-progress / completed status, manual date selection, month history, save/reload of a record, and monthly recorded/completed-day, expense and vocabulary-count totals.
- Screen-time and top-five app usage are manual entry in this first implementation. Automatic Usage Access collection requires a separate opt-in permission flow and is not enabled.
- Daily schedule/task outcomes, meal and prayer times, sleep/nap duration, study and mood values are user-entered; no background tracking or health inference is performed.
- Month history currently reports saved/completed record counts. Rich yearly charts, calendar heatmap, computed rollups, CSV export and automated UsageStats integration remain follow-up enhancements.
- No backfilled Jan 1, 2027 record is created automatically; the user may add it manually.
