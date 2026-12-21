# Planner 0.5 (v3) test report, 21 Dec 2026

Where: Android 15 emulator (`imgshrink_api35`, read-only, Pixel launcher), debug build 0.5.
Not tested on the phone. Every leg below was driven by taps through `adb input`, with the screen read through uiautomator.
Where marked "file", the save file was also read back with `run-as`.

| Leg | What was done | Evidence |
|---|---|---|
| Walkthrough step 1 | Picked "1st of this month (1 Dec)" and typed "Semester 6" | Screen; file `trackFrom` 2026-12-01 |
| Walkthrough step 3 | Rule, lab weight, "Already had classes?" shows a held/attended row per subject | Screen |
| Walkthrough step 4 | Notifications: Android pop-up, then Allow, then Done. Battery: "Let app always run in background?" pop-up, then Allow, then Done. Home page: "Add to home screen", then Done | Screen, Android dialogs |
| Today | Week strip, % line, "14 earlier days · 74 to mark", timeline with inline marks | Screenshot |
| Mark from Today | Present on Automata, then the row shows "Present" | Screen |
| Class sheet: swap | Big Data 11:20 swapped with IoT 1:05; both tagged "swapped"; Undo offered | Screen |
| Late change | Wed 16 Dec ("5 days ago"): marked IoT absent, then "A different subject: Computer Vision" | File: the absence moved to subject 1662 (Computer Vision) |
| Remove change | Tapped the change row in the sheet | File: the absence is back on IoT (1602) |
| Catch up | "All present on Mon 21" | File: all 7 of Monday's classes PRESENT; badge 81 to 73 |
| Rule sheet | Raising the minimum to 85% changes the live preview to "on the line" | Screen |
| New semester | Semester 7 from Mon 21 Dec; Semester 6 shows 87% in the title menu and on its read-only page | Screen |
| Timetables | Added "Gym", with Workout on Mon, Wed and Fri at 6 pm | Today shows "Also: ... Workout 6:00 ..." and "Showing: Classes · Mess · Gym" |
| Plan clash | To-do at 9:00 am today | Sheet says "Clashes with Distributed Systems Design 8:45 to 9:30"; Today tags both "Clash" |
| Hold a day | Tue 22 set as a Holiday | Strip says holiday; the day shows "Holiday" |
| Settings | 6 rows; each page opens with its own controls | Screen |
| Damaged file | Save file overwritten with `{broken`, app reopened | Plain-words message; "Restore the daily backup" brought the data back (file: Semester 6, 81 classes) |
| Home page widget | Placed from the walkthrough | Cards render; tapping opened the right screens in 0.4. The 0.5 spoken label was read from the screen |

## Bugs found while testing, each now guarded

| Bug | Guard |
|---|---|
| A new semester started on a day with marks wiped those marks, and the old record counted them | `V3Test.a_semester_started_mid_week_keeps_the_marks_from_its_first_day_and_the_old_record_stops_the_day_before` |
| The damaged-file message showed raw parser text ("Unexpected JSON token at offset 1") | `SaveFileTest.a_damaged_file_is_explained_in_plain_words_without_parser_output` |
| Catch up headings said the date twice ("Fri 18 Dec, Fri 18 Dec") | `FmtTest.a_day_heading_never_says_the_same_date_twice` |
| The widget read the date in lower case ("tue 22 dec") | `PageCardsTest.a_spoken_card_keeps_the_date_capitals` |
| The class sheet told you to mark a period that is never counted | Fixed in code; there is no UI test for it |
| The Timetables footer said the class timetable is replaced by a new semester (it is kept) | Wording fix only |

## Not verified

- OnePlus launcher pin pop-up, and anything on the real phone.
- Reminders actually firing at the class time and at 8:30 pm. Not waited for.
- Dark theme screens in 0.5. Only light mode was looked at.

## 0.7: start date in the semester menu, and the edge swipe (22 Dec 2026)

Emulator, Pixel launcher, gesture navigation. Touches were sent with `adb input`. Windows were checked with `dumpsys window`, because uiautomator switches accessibility services off while it runs.

| Leg | Evidence |
|---|---|
| Attendance title menu: "Change start date (Tue 1 Dec)", then 14 Dec | Menu then reads "Change start date (Mon 14 Dec)"; toast "This semester starts Mon 14 Dec" |
| Strip shows on the home screen only | "Planner edge" window on home; none in the Settings app |
| Swipe right from the middle of the left edge | "Planner page" window; screenshot shows the customised page over the home screen |
| Tap the Check-in card | Planner opened (seen), but on Today. Route fixed to Catch up and checked by RouteTest; not re-tapped on the emulator after the fix |
| Back key and back gesture from the right edge | The page closes and the strip stays |
| Swipe the page left | The page closes |
| Short pull from the edge | Springs back closed |
| Settings, Home screen, Edge swipe row | Shows "On"; tapping opens Android's Accessibility page |

Bugs found and guarded:
- The strip hid itself when its own window appeared: `EdgeRulesTest.the_strip_and_page_appearing_do_not_hide_the_strip`.
- A full swipe slid back shut because the speed reading was off on the first draw: `EdgeRulesTest.a_swipe_opens_the_page_past_a_third_or_with_a_flick`.
- The Check-in card opened Today instead of Catch up: `RouteTest.the_check_in_card_opens_catch_up_where_the_classes_to_mark_are`.

Not verified: the OnePlus launcher and its "Allow restricted settings" step; whether OnePlus battery saving stops the service.
