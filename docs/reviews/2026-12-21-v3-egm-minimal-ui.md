# Planner v3: neat, minimal UI (EGM proposal, 2026-12-21)

Six reviewers: design, zoom-out, inventive catalyst, comprehension, implementation readiness,
codebase details. Mockups: `design/mockups-v3.html`.

## Core idea
v2 felt busy because Today stacked four zones, every row carried its own buttons, and Timetables
and Plan both showed the same day. v3 changes three things:
1. **One Class sheet** per class occurrence. Tap a class anywhere (Today, Catch-up, a day in the
   strip, the subject calendar) to mark it or change it, on any day, including late.
2. **A day strip on Today** opens any past or future day in place.
3. **Three tabs**: Today, Attendance, Plan. Timetables stay visible through a
   "Showing: Classes · Mess · Gym ›" line on Today and an entry in the ☰ menu.

☰ menu: Timetables, Past semesters, Settings, Walkthrough.

## Where each use case lives (taps counted from launch)
| Use case | Where | Taps |
|---|---|---|
| Now and next, overall % | Today: the % line and the Now card | 0 |
| Mark today | Today: classes already held show Present / Absent / No class inline | 1 |
| Mark late days | Today: "2 earlier days · 3 to mark ›" opens Catch-up; or tap a day in the strip | 2 |
| Change a class, any day | Tap the class, then Change in the Class sheet | 2–3 |
| Subject page, calendar | Attendance, then the subject | 2 |
| Rule, target, labs | Attendance ⋮ Rules opens a sheet with a live preview | 2 |
| Numbers before tracking, count from a day | Subject ⋮ | 3 |
| Timetables | "Showing…" line on Today, or ☰ | 1–2 |
| Import from PDF or photo | Timetables, then + Add | 3 |
| Special days | Long-press a day in the strip (TalkBack action too) | 1–2 |
| Add, with clash check | + on Today or Plan | 1 |
| Semesters | "Semester 6 ▾" on Attendance | 1–2 |
| Reminders, appearance, phone setup, home screen, backup | Settings (one page, six rows) | 3 |
| Permissions | A "Phone setup" banner on Today, shown only while something is missing | 1 |
| Undo | A snackbar after every change | 0 |

## Visual rules
- **Spacing:** 4 / 8 / 16 / 24 / 32 dp.
- **Type:** exactly 4 sizes: 28 / 20 / 17 / 14 sp. Nothing smaller than 14.
- **Per screen:** at most 3 cards or groups, at most 3 section headers, one primary action, and each number shown once.
- **Sheet or page:** a sheet acts on one item and has at most 5 fields before "More options". A page is for lists and collections. At 200% text a sheet opens full height.
- **Colour:** one accent. Green, amber and red only for status, and always next to a word. Subject and timetable colours only as small dots next to the name.
- **Motion:** 150–200 ms fades. Nothing animates when the phone's "Remove animations" setting is on.

## Removed or merged from v2
- The Change buttons on each row; tapping the row opens the Class sheet instead.
- The separate "To mark" zone on Today. Today's classes are marked inline, and older days collapse into one Catch-up line.
- The % on each row. It moves into the Class sheet and the snackbar after marking ("Absent · DS now 72% · Undo").
- The Timetables tab and its filter chips.
- The Semesters screen. It is replaced by the "Semester 6 ▾" menu.
- "Classes to mark" on Attendance. It becomes a badge on the tab.
- "Keep both" in the clash warning, because saving already keeps both.
- Event / Task / Thought become To-do (the time is optional) and Note.
- The separate walkthrough step for the home screen. It is folded into step 4.

## Accessibility and Android fixes to build
- **Touch targets:** 48dp everywhere. The mark buttons are 44dp today.
- **Tab labels:** remove the 1.15× cap on the label size.
- **Undo snackbar:** no 6-second limit (WCAG 2.2.3); it stays until your next action.
- **Back from a tab:** returns to Today instead of leaving the app.
- **Sheets:** never one sheet on top of another; give each one a pane title; return focus to what opened it.
- **Notifications:** keep a count of how often permission was asked, to tell "can ask again" from "refused for good"; re-check when the app comes back.
- **Battery:** declare the "ignore battery optimisation" permission, which is missing today.
- **Home screen pin:** call `requestPinAppWidget` only if it is supported, with a mutable callback. Keep the manual steps as a fallback.
- **Check-in actions:** carry the date, so a tap 2 days later marks the right day.
- **ChangeSheet crash:** it crashes when the subject list is empty (`WeekScreen.kt:226`).
- **Damaged save file:** show the reason; `Store.kt:56` drops it today.

## Open decision
The simplicity reviewer would drop "planned skip" because nothing needs it yet. It stays, as a quiet link "I'll skip the class" in the clash line.
