# Planner: design (approved 2026-12-21)

Mockups: `design/mockups.html` (v2, Glass light and Glass dark). Inputs: `5Y6A.pdf` (class timetable), `mess.jpeg` (mess menu). Background and reviewer findings: `docs/design-brief.md`.

## Intent

A small, offline Android app for one student's day: classes, mess meals, gym, sleep, meetings, tasks and loose thoughts. It tracks attendance per class and says plainly how many classes can be missed, or must be attended, to stay at the target. It lives on the Lawnchair swipe-left page and in home-screen widgets. **Accessibility and the controls are the core of the app**, not a finishing pass.

## Goals

- Today view: timeline of classes, meals, gym, sleep, tasks; now/next; one-tap check-in.
- Attendance: one record per class held (P / A / C, or cleared). Any past record can be edited or cleared.
- Rule setting: each subject, total only, or both. Target 50 to 95 %, default 75 %.
- A 3-period lab counts as 1, 2 or 3 classes (user setting, asked at setup, default 1).
- Timetable changes: swap (same or another day), someone else takes the period, extend into next 1 or 2 periods, cancelled. Scope: just this once, from now on, or a date range. Changing a class that already happened moves its attendance to the subject actually taught.
- Special days: holiday, exam day, working day that follows a chosen Mon to Fri timetable (covers working Saturdays and Sundays).
- Daily check-in notification (default 8:30 pm) with All present and Review. Reminder before each class. Quiet while sleeping.
- Swipe-left page (Lawnchair feed provider) and widgets. Every card opens its matching screen.
- Swipe-left page layout supports **both** modes:
  - **Grid**: 2 columns, cards half or full width, normal or tall height, drag to reorder.
  - **Free**: a 4-column cell board, cards of any size from 1x1 to 4xN placed at any cell; moving a card pushes overlapped cards down.
  - Presets: Student day, Focus, Attendance, Everything.
- Import the timetable from PDF or image with on-device OCR, with a check screen for unsure cells.
- Themes: Glass light, Glass dark; Light / Dark / System (default System).

## Non-goals (v1)

- No accounts, no server, no network permission. Backup is a local file export.
- No Rust. Kotlin only.
- No support for launchers other than Lawnchair for the swipe-left page. Widgets work in any launcher.

## Anti-goals

- Any text below WCAG AAA (7:1) for body and secondary text in either theme. Hint text at least 4.5:1.
- Touch targets under 48 dp.
- Information shown only by colour (every status also has words).
- Motion that ignores the system "remove animations" setting.
- Lost attendance: no edit may silently drop or double-count a record.

## Accessibility rules (enforced by tests or lints)

- Contrast: AAA for text tokens in both themes (`tools/contrast_check.py`, and a Kotlin unit test on the theme colours).
- Every interactive element has a TalkBack label and a 48 dp minimum target.
- Font scale up to 200 % without clipped text; layouts reflow.
- Drag to reorder always has a non-drag alternative (Move up, Move down, Move to... actions in the card's accessibility menu and an edit sheet).
- Reduced motion: springs and wobble replaced by fades.
- Status copy is plain words: "Safe to miss 3 more", "Attend the next 4 in a row", "On the line".

## Approaches considered

1. **Kotlin only, Compose UI, Room, plain-Kotlin core module.** One toolchain, small APK, fast JVM unit tests for all rules. *Chosen.*
2. Kotlin UI plus a Rust core through JNI. More build complexity and a bigger APK for logic that is small. Rejected.
3. Flutter. Cannot provide the Lawnchair overlay service or Glance widgets as natively. Rejected.

## Structure

- `:core` (pure Kotlin JVM): timetable model and resolver, overrides, special days, attendance records and maths, layout models (grid and free). No Android imports. All rules live here and are unit tested.
- `:app` (Android, Compose, AlarmManager, RemoteViews widgets): screens, storage, notifications, widgets, Lawnchair feed service, OCR import.

## Attendance maths

With attended `a`, held `t`, target `T`:
- At or above target: can miss `floor(a/T - t)`.
- Below: attend `ceil((T*t - a)/(1 - T))` in a row.
- `t = 0`: "No classes yet".
- Rule "both": miss = min(subject, total); attend = max(subject, total).
- Lab units multiply both `a` and `t` for lab subjects.
- Starting counts entered at setup (`a0`, `t0`) are added per subject.

## Left to the builder

Exact spacing, motion curves, icon set, OCR heuristics, Room schema details, and the Lawnchair overlay binding (spike first; pin the Lawnchair version that works).


## Decisions made while building (2026-12-21)

- **Storage is one JSON file, not Room.** The data is small (a semester is a few thousand records), a
  backup is that one file, and leaving Room out keeps the APK smaller. Writes are atomic (temp file,
  then rename). A file that cannot be read is moved aside, never overwritten, and the user is told.
- **Widgets are plain RemoteViews, not Glance**, and reminders use AlarmManager only (no WorkManager):
  fewer libraries, the same result.
- **Exact reminders** use USE_EXACT_ALARM (Android 13+), because an inexact alarm was given a one-hour
  window on the test emulator.
- **Text reading for import is bundled** (ML Kit text-recognition 16.0.1) so import works offline and
  without Google Play services downloading a module (that download failed on the emulator). It is about
  5 MB of the 10 MB APK. The release ships only arm64-v8a.
- **Cards on the swipe-left page need "Display over other apps".** The page is drawn on Lawnchair's
  window, and Android 14+ blocks it from opening Planner otherwise. Asked for from Settings only.
- **Marks are never rewritten.** When a class stops being held (cancelled, holiday, timetable edited),
  its mark is parked and comes back if the class does.
- See `docs/lawnchair-feed.md` and `docs/test-report-2026-12-21.md`.
