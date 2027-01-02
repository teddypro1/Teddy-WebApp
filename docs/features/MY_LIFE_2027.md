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
- Android UI supports draft / in-progress / completed status, date-picker plus manual date selection, month history, save/reload of a record, and a 2027 overview with completed-day counts, longest completed streak, recorded expenses, vocabulary, study/sleep totals, mood averages, and monthly expense/vocabulary/study trend bars.
- Screen-time and top-five app usage can be entered manually or imported on demand for a selected date after the user explicitly grants Android Usage Access. The importer runs only after the user taps Import, reads local UsageStats, and places the result in the form; it does not run in the background. Android/OEM retention may limit historical dates.
- Daily schedule/task outcomes, meal and prayer times, sleep/nap duration, study and mood values are user-entered; no background health tracking or inference is performed. Prayer status, Duolingo completion and special-day flag use explicit choice controls; mood/count/expense fields have basic numeric validation.
- The yearly calendar heatmap marks Draft/In Progress/Completed days and lets the user open a date. Monthly trend bars show recorded expenses, new English words and study time; mood averages and longest completed streak are also calculated from saved entries. The user can export all saved 2027 entries to CSV using Android's document picker.
- No backfilled Jan 1, 2027 record is created automatically; the user may add it manually.
- Network requests use the signed-in Supabase access token and retry once after the existing encrypted session manager refreshes an expired token. Diary payloads are never logged.

- Calendar status legend is shown inline for Completed, In Progress, Draft and No entry states.

- Validation accepts non-negative integer values for vocabulary and Duolingo lesson counts, and non-negative decimal values for expense totals.

- Yearly/monthly analytics include completed-day consistency, completed-prayer counts, monthly mood averages, and yearly mood averages in addition to expense, vocabulary and study trends.

- Save-time calculations derive overnight sleep duration from previous-night bedtime and today's wake time, nap duration from nap start/end, vocabulary count from non-empty word-list lines when count is blank, and expense total from line-leading amounts when the total is blank. Explicitly entered totals/counts are preserved.

- The My Life screen is organized into three top-level tabs: Overview (year summary, calendar heatmap and trends), Daily log (date selection, opt-in screen-time import and entry form), and History (month filter and CSV export). It opens on Daily log for quick entry; selecting a date from the calendar/history opens that day's form.
