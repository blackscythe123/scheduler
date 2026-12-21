# Planner 0.4: redesign (draft for EGM review)

Status: draft, 2026-12-21. Builds on `2026-12-21-planner-design.md` (v0.1 to 0.3, built and installed).
Nothing here is built yet except where marked "(in 0.3)".

## Why this redesign

The user ran 0.2 and 0.3 on their OnePlus (Android 14, OxygenOS, stock "System Launcher") and said:

1. Pages dump too much data in one scroll. Split it. Use a hamburger menu, a better bottom bar
   ("like Instagram"), and a slight visual redesign.
2. Too many settings on one page.
3. They have more than one timetable (classes, mess) but the app never shows "timetables" as a thing.
   They want to see, name, add and remove timetables.
4. They want to swap or change a class straight from Today, not only from Week.
5. Attendance: the app never asked when the semester started. They want to back-fill past days
   on a calendar (per subject, like the Bunkwell app; built in 0.3), see attendance per semester
   later, and start a new semester with a new timetable.
6. Tasks and events with a time can clash with classes (or with each other). Handle it.
7. Adding an event ("meet at 5") must be easy, and it must show on Today.
8. Everything managed inside the app: every permission is asked from the app with the system
   pop-up where one exists, and there is a proper first-run walkthrough.
9. Swipe-left page: the user keeps the stock OnePlus launcher (Lawnchair made the home screen
   "ugly"). The stock launcher's left page is closed to other apps. Agreed answer: a full-page
   home screen widget on the leftmost page (in 0.3).

Test on the emulator only; the user's phone only when they ask.

## Goals

- Every screen answers one question. Nothing scrolls past two screen heights in normal use.
- Every first-time task (timetable, semester start, past attendance, permissions, home page widget)
  is reachable from the walkthrough, and can be redone later from the menu.
- Timetables are first-class, named objects.
- A class can be changed from the place you notice the change (Today, Week, notification).
- Attendance history survives semesters.

## Non-goals (0.4)

- Cloud sync, accounts, sharing.
- Making Planner a launcher, or bundling Lawnchair.
- Editing the stock launcher's left page (impossible without root).

## Anti-goals

- A setting the user can't find from the screen where it matters.
- A clash rule that silently hides an item.
- Any change that loses a mark (marks already survive timetable edits via `parked`).

## Navigation

Bottom bar, 4 tabs, icons with a short label under each (label kept for clarity and TalkBack;
Instagram drops labels, we keep them small). Selected tab: filled icon, accent colour.

| Tab | Icon | Answers |
|---|---|---|
| Today | sun / calendar-day | What is on now and next, and what do I mark? |
| Attendance | ring | Am I safe? Which subject needs me? |
| Timetables | grid | What is my week, and what changes? (was "Week") |
| Plan | checklist | Tasks, events, thoughts |

Top bar on each tab: hamburger (left), screen title, one action (right, e.g. "+").

Hamburger drawer (secondary, rarely used):
- Semesters
- Mess menu
- Thoughts
- Home screen page (widget and swipe-left page editor)
- Settings
- Walkthrough (replay)
- Backup and restore
- About

Settings becomes a short index of sub-pages: Reminders, Attendance rules, Appearance,
Permissions, Backup. Each sub-page fits on one screen.

## Timetables

A timetable is a named, weekly repeating schedule. Two kinds:

- **Class timetable**: periods x days grid, subjects, counts attendance, supports changes
  (swap, other subject, extend, cancel; once, every week, until a date) and special days.
  One per semester can be the "counted" one; the semester owns it.
- **Routine timetable** ("common"): named rows of time ranges per day with a title and optional
  note (mess meals, gym, tuition, bus). No attendance. Mess is a routine with one row per meal
  and a dish per day (current `MessMenu`, migrated).

Timetables tab:
- Header: this week's strip (Mon to Sun) with today highlighted.
- Below: the chosen day, merged from all visible timetables, colour by timetable.
- A "Timetables" row opens the list: each with name, kind, visible on Today (toggle), edit,
  rename, delete (with undo), "Add timetable" (class: import PDF/photo, copy, by hand;
  routine: by hand, or "Mess" preset).

Visibility: each timetable has "Show on Today" and "Remind me" toggles.

## Changing a class from Today

Each class card on Today: tap opens the subject; a "Change" button (or long press, plus a TalkBack
action) opens the existing change sheet (swap with another period, other subject, extend, cancel;
once / every week / until). The card then shows a tag ("Swapped", "Moved from Tue 2nd period").
Also offered from the class reminder notification ("Cancelled" action already exists).

## Events, tasks and clashes

- Today and Plan have a primary "+" button opening Add: Event (title, date, start, end, repeat,
  reminder) or Task (title, optional date/time).
- A clash = two timed things whose ranges overlap on the same day: class vs event, event vs event,
  event vs routine row. Tasks clash only when they have a start and end.
- While adding: inline warning under the time fields, "Clashes with Big Data Management,
  10:35 to 11:20", with "Keep both" (default) and "Change time". Never blocks saving.
- On Today: clashing items sit side by side in one row (or stacked with a "Clash" tag at large text),
  both visible. Mess and routine rows clash only as information (smaller tag).
- Optional: "Skip this class for the event" marks the class absent ahead of time? Open question;
  default is no (attendance only marks past classes).

## Semesters

- A semester: name ("Semester 6"), start date, end date (optional until ended), its class
  timetable, its sessions, parked marks, baselines, special days and changes.
- Setup asks "When did this semester start?" and counting starts there; days in between
  appear unmarked, markable on the subject calendar (in 0.3 the calendar can move the start earlier).
- Drawer, Semesters: list with each semester's final overall % and per-subject %.
  "End this semester" freezes it (read-only, still browsable, calendars included).
  "Start a new semester" asks the start date and the new timetable (import, copy, by hand).
- Data model: `AppState.semesters: List<Semester>` + `current: semesterId`. Routine timetables,
  items, feed and prefs stay global. Migration: today's state becomes Semester 1.

## Attendance tab, split

- Top: overall ring and one sentence ("Safe to miss 2"). Under it, "N classes to mark" if any.
- List: one row per subject, percentage pill, colour. Tap opens the subject page (ring,
  Present/Absent/Total, advice, month calendar; in 0.3).
- Rule, target, lab weight live in Settings > Attendance rules, linked from a small "Rules" row.

## Today, split

- Top bar: date title, "+" action.
- Now / Next card.
- "To mark" card only if classes are unmarked today: each class with Present / Absent / No class
  buttons (Bunkwell style), plus "All present".
- Timeline of the rest (classes, events, meals, routines), clashes side by side.
- Nothing else. Mess detail, tasks list, thoughts move to their own places.

## Walkthrough (first run, and "Replay" from the drawer)

One step per screen, progress dots, Back and Skip on every step, everything editable later.

1. Welcome: what the app does, in three lines.
2. Semester: name and start date (date picker, default: today minus 0 days; hint "first day of
   classes").
3. Class timetable: Import PDF or photo / Use the sample / Build by hand.
4. Check the import: grid preview, fix cells.
5. Other timetables: Mess (preset from photo or by hand), add more later.
6. Attendance: target (75%), rule (each subject / total / both), lab counts as 1, 2 or 3.
7. Past attendance: either "I know my numbers" (per subject attended / held, the baseline) or
   "Mark on the calendar" (counts from semester start, mark days later), or "Skip".
8. Permissions, one card each, system pop-up where Android offers one:
   - Notifications: `POST_NOTIFICATIONS` runtime pop-up.
   - Exact reminders: `USE_EXACT_ALARM` (granted on install, API 33+); explain only.
   - Battery: `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` pop-up (OnePlus delays alarms otherwise).
   - Open from the home page: `SYSTEM_ALERT_WINDOW` has no pop-up; button opens its settings page,
     only needed for the Lawnchair overlay, so this card is hidden unless Lawnchair is the launcher.
9. Home screen page: "Add Planner page" calls `AppWidgetManager.requestPinAppWidget` (system pop-up
   "Add to home screen"); then a short guide: move it to your leftmost page, turn off the
   launcher's own left page (Shelf on OnePlus) if wanted.
10. Done: what to expect tonight (8:30 pm check-in).

Each permission's state is also on Settings > Permissions, re-checked on resume (in 0.2).

## Look

- Keep Glass light and Glass dark at AAA contrast (tests in place).
- Larger page titles, fewer group headers, more white space between cards, one accent.
- Icons: a small hand-drawn vector set (8 to 12 icons) instead of Material Icons Extended,
  to keep the APK small.

## Testing

- Core logic (timetables, clashes, semesters, migration) as JUnit tests in `:core`.
- UI copy and contrast lints stay; add a lint that every permission request goes through the
  Permissions helper (no stray `requestPermissions`).
- Emulator walk-through of the walkthrough, Today change, clash display, semester end/start,
  widget pin pop-up. The user's phone only on request.

## Open questions

1. Should a class timetable be allowed outside a semester (e.g. a tuition class that counts
   attendance)? Draft: no; tuition is a routine.
2. When an event clashes with a class, should the app offer to mark that class absent in advance?
   Draft: no.
3. Bottom bar labels: keep small labels (accessibility) or icons only (Instagram)? Draft: labels.
4. Should Mess stay special (dish per meal per day) or become a generic routine with notes?
   Draft: generic routine with a per-day note, Mess as a preset.

## Changes after the EGM review (2026-12-21)

Full review: `docs/reviews/2026-12-21-v04-egm-review.md` (8 reviewers). These decisions replace
the matching parts above where they differ.

### Data safety first (blockers B1 to B3)
- Saved file gets a real version: `VERSION = 2`. Before decoding, the raw JSON is migrated step by
  step; `state.v1.json` is written first; restore goes through the same path; a file from a newer
  version is refused with a clear message, never silently dropped. Test: decode a real v1 file,
  same number of marks after.
- Semesters use the cheaper shape: the live state stays where it is (current semester), and
  "End semester" copies it into `archive: List<SemesterRecord>` (subjects, week, sessions, parked,
  baselines, specials, changes, rules, dates, final numbers). Read-only, browsable. The ~77 call
  sites of `timetable` and `book` do not change.
- Semester dates never overlap; only the current semester is reconciled.
- The current class timetable cannot be deleted, only replaced by "Start a new semester".
  "End semester" is undoable and reports any marks after the end date ("N marks kept, not counted").

### Timetables
- Exactly one class timetable, owned by the current semester.
- A routine is a named group of existing `Item`s: `Routine(id, name, showOnToday, remind)` plus
  `Item.routineId`. No second event model.
- Mess keeps `MessMenu` (it has Sunday and holiday times) and is listed in Timetables as its own kind.
- The list inside the tab is "Manage timetables".
- Every timetable shows its name or icon, not colour alone.

### Clashes
- Computed on the resolved day (`Agenda.day`), so swaps, cancels and holidays are already applied.
- Two ranges clash when they overlap; touching ends (10:00 to 11:00 and 11:00 to 12:00) do not.
- No end time means no clash. Cancelled classes and off days never clash. Overnight ranges split
  at midnight.
- Today stacks clashing items with a "Clash" tag by default (side by side breaks at large text);
  TalkBack reads "Clashes with X, 10:35 to 11:20".
- Clash warning offers "Keep both", "Plan to skip the class", "Change time". A planned skip does not
  mark anything; at the 8:30 pm check-in that class starts as Absent and one tap confirms it.
  Attendance may show "If you skip: 80%" without changing real numbers.

### Navigation and screens
- Bottom bar: 4 tabs with icons and labels (Today, Attendance, Timetables, Plan). Material core icons
  (already in Compose; R8 strips unused ones). Tested at 200% text.
- ☰ menu only: Semesters, Settings, Walkthrough, About. Mess lives in Timetables, Thoughts in Plan,
  Backup in Settings, home screen page in Settings.
- Settings: one screen, short sections: Reminders, Attendance rules, Appearance, Permissions,
  Home screen, Backup.
- Attendance tab gets a semester picker at the top (current by default).
- Plan: chips Tasks / Events / Notes, one list at a time.
- Today: routine rows fold into one line ("Lunch 12:05 · Gym 6:00") and open when they are now,
  next, or in a clash. Test: folding never hides a clash.
- One "slot sheet": tap a class to change it, tap an empty time to add an event there; the clash
  warning lives in the same sheet. Reuses `ChangeSheet` and `ItemSheet`.
- Every tab has an empty state with one action.

### Walkthrough: 5 steps, resumable
1. Welcome and semester start (name, first day: blank, with quick picks "This Monday",
   "1st of this month", "Pick a date"; never silently today).
2. Timetable: import PDF or photo, check the grid; or sample; or by hand.
3. Attendance: target, rule, labs, and past attendance (calendar / numbers / skip).
4. Phone setup: notifications, battery, home screen page.
5. Done.
- `onboardingStep` is saved; Skip writes defaults and Today shows a "Finish setup" card.
- Replay edits in place, never resets data.
- Each permission is also asked the first time its feature needs it.

### Permissions, correct per Android 14
- Notifications: three states. Granted; can ask (system pop-up); denied for good (after two
  refusals the pop-up never shows again) → button opens the app's notification settings.
- Battery: declare `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, then the system pop-up. On OnePlus also
  open the app's details page for "Allow background activity" and "Auto-launch".
- Exact alarms: `USE_EXACT_ALARM` stays (fine for a sideloaded app).
- Home screen page: `requestPinAppWidget` only when `isRequestPinAppWidgetSupported()`, with a
  success callback; manual steps as the fallback. Not verified on the OnePlus launcher yet
  (the emulator can't prove it), so the fallback is required.
- "Display over other apps" card dropped from the walkthrough (Lawnchair only); stays in Settings.
- New: reminders get a "Cancelled" action (does not exist yet).

### Build order
Model and migration → clashes → navigation shell → Timetables → Today → Semesters → Settings →
walkthrough → look. Each step: core tests first, then the emulator walk-through.

### Open questions, answered
1. Class timetable outside a semester: no; tuition is a routine.
2. Mark absent in advance: no; "planned skip" instead (above).
3. Bottom bar labels: keep them.
4. Mess: keeps `MessMenu` for now, shown as a timetable.

## User feedback on the mockups (2026-12-21)

1. **Attendance on the home (Today) screen.** Today opens with an attendance strip: overall %
   and the one-line advice ("82% · Safe to miss 3"), tap opens Attendance. Each class in
   "To mark" shows its subject % and how the mark would move it ("Absent → 84%").
2. **Late entry is the normal case.** The user often records the day in the evening or two days
   later, so changes and marks must work on past days as easily as on today:
   - "To mark" on Today lists every unmarked day since the semester start, newest first, grouped
     ("Yesterday · 2", "Sat 19 · 1"), not only today.
   - Every listed class has Present / Absent / No class **and** Change, so "it was swapped with
     DBMS" is recorded on the day it happened, then marked.
   - The change sheet on a past day offers "Just that day", "Every week from that day", "Until…".
   - The subject calendar's day sheet also gets "Change this class".
   - Marks follow the subject actually taught (already true: `Sessions.reconcile` and parked marks;
     test `marks_follow_the_subject_actually_taught` to be named in the build).
   - No time limit back to the semester start. Future changes stay allowed (planned swaps).
   - Tests: a swap recorded two days late moves an existing mark; a cancel recorded late parks it;
     undoing the late change brings it back.

## Decision: no "planned skip" (2026-12-21)

The user: "skip and absent are same". Planned skip is dropped everywhere. A clash warning offers
only "Pick another time"; saving keeps both. Missing the class is recorded as Absent, like any
other day. This replaces the planned-skip parts of "Changes after the EGM review" and the v3 proposal.
