# Test report, Planner 0.2, 2026-12-21

Where the evidence comes from:
- **Emulator**: Android 15 (API 35, x86_64, Google APIs), driven with uiautomator, with screenshots
  and the saved file read back with `adb run-as` (debug build) or the screen (release build).
- **Lawnchair**: Lawnchair 15 Beta 3 installed on that emulator.
- **Unit**: `./gradlew check` (94 tests, contrast check, copy lint, UI lint, Android lint), all passing.

Nothing here was run on a real phone. The OnePlus is the next step.

## Feature by feature

| Feature | What was done | Evidence |
|---|---|---|
| Setup (4 steps) | Lab = 3 classes, a baseline 3 of 4 entered | Emulator; saved file has labUnits 3, baseline, trackFrom |
| Mark attendance (Today) | Present / Absent; a 2-period elective marks both periods | Emulator, saved file. Bug found and fixed (below) |
| Attendance maths | 6 of 8 = 75% "On the line"; 7 of 7 "Safe to miss 2"; 0 of 1 "Attend the next 3" | Emulator, checked by hand; Unit |
| Edit or clear an old mark | Subject screen, history, Clear mark | Emulator |
| Change a class | Other subject (Automata to Big Data), just this once; the mark moved with it | Emulator, saved file (subject 1604, PRESENT) |
| Special day | Saturday 26 Dec as a working day following Monday | Emulator, Week shows Monday's classes; saved file |
| Plan | Repeating item (Mon, Wed, Fri, 6 pm) added | Emulator |
| Dark theme | Settings, Today, swipe-left editor | Emulator screenshots. Two bugs fixed (below) |
| Swipe-left editor | Grid and Free modes, selection buttons, presets listed | Emulator (drag gestures not driven) |
| Widgets | Next class, Attendance, Today placed on the Pixel launcher; live data; tapping opens Today / Attendance | Emulator |
| Class / event reminder | Gym reminder posted at 18:00 (clock moved) | Emulator, notification read from `dumpsys notification`. Bug found and fixed |
| Daily check-in | 8:30 pm notification with "All present" and "Review"; "All present" marked all 7 and dismissed it | Emulator, saved file |
| Import from PDF | Real `5Y6A.pdf` on an emptied timetable: all 40 cells right, saved | Emulator (debug and release builds) |
| Import from photo | Not driven | Unit only (`ImportTest`) |
| Damaged save file | File corrupted on purpose: kept aside, user told, app starts fresh | Emulator |
| Large text (200%) | Today, Attendance, Plan, Settings: no small or unlabelled targets | Emulator, accessibility scan. Tab labels fixed |
| Lawnchair swipe-left page | Listed as a provider, opens on swipe, closes on swipe back, cards open screens | Lawnchair on emulator. Bug found and fixed |
| Release build | Data loads after code shrinking, mark, restart, swipe-left page, card tap, PDF import | Emulator (release built with x86_64 for this test) |

## Bugs found on the emulator, and what now guards them

| Bug | Guard |
|---|---|
| A 2-period class marked only its first period | `StoreTest.marking_a_two_period_class_marks_both_periods` |
| A reminder was skipped after over an hour of quiet | `RemindersTest.the_reminder_that_wakes_the_phone_is_shown_even_after_hours_of_quiet`, `a_reminder_already_shown_is_not_shown_again_and_old_ones_do_not_flood_in` |
| Reminders could come up to an hour late (inexact alarm) | `tools/ui_lint.py` requires USE_EXACT_ALARM |
| A class that stopped being held lost its mark for good (turned into Cancelled) | `AttendanceTest.a_class_that_comes_back_gets_its_old_mark_back`, `removing_a_cancel_brings_the_absent_mark_back` |
| Saved change names used class paths, so renaming code would break old files | `StoreTest.saved_change_names_are_short_and_stable_so_renaming_code_never_breaks_old_files` |
| Swipe-left cards could not open Planner (Android blocked it) | `tools/ui_lint.py` requires SYSTEM_ALERT_WINDOW and the check in `open()` |
| The selected segment could not be seen in dark mode | `GlassContrastTest.the_selected_segment_stands_out_and_its_label_is_aaa` |
| Next class and Today said "nothing" every evening | `AgendaTest.in_the_evening_the_next_class_is_tomorrows_first_and_friday_night_skips_the_weekend`, `once_today_is_over_the_today_views_show_tomorrow` |
| Damaged-file warning was hidden behind setup | Emulator only (screenshot) |
| Status bar icons were invisible when the app theme differed from the phone's | Emulator only (screenshot) |
| Special days opened on today instead of the chosen day | Emulator only |
| Tab labels were cut off at large text sizes | Emulator only (accessibility scan) |

The four "emulator only" items are screen-level behaviour with no unit test yet; they need a
Compose UI test to be guarded.

## Not verified

- Anything on a real phone (OnePlus, OxygenOS battery limits on alarms are a known risk).
- TalkBack read-through (only the automated accessibility scan was run).
- Photo import, mess menu editing, backup and restore, quiet hours, meal reminders, reboot rescheduling,
  undo by tapping the toast, drag-to-move on the swipe-left page.
