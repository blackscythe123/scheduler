# Planner app: design brief (draft for review)

Status: design stage. Only an HTML mockup exists (`design/mockups.html`). No app code yet.

## Who and why
One user: a 6th-semester Integrated M.Tech CSE student (SSN College, Chennai) who lives in the hostel.
They want one place for their class timetable, other routines (gym, sleep, meetings, mess meals),
to-dos and loose thoughts, plus attendance tracking so they never fall under the college's minimum
(75%) and know how many classes they can safely skip.

## Platform decisions so far
- Android (user's phone is a OnePlus). Kotlin. Small APK, low memory, fully offline, no server.
- Rust core via Cargo was raised by the user; current recommendation is Kotlin only (smaller, simpler),
  Rust optional for the timetable/attendance engine. Not final.
- **Swipe-left page (minus-one screen):** stock OnePlus launcher only allows Google there. User has
  agreed to use **Lawnchair**, which accepts third-party feed providers. The app will provide that page.
- Home-screen widgets (Glance) that work on any launcher.
- Look: iPhone-like polish, micro-interactions, springs (Apple "Designing Fluid Interfaces" rules).
  Must have **light and dark themes**.

## Inputs we have
- Class timetable PDF (`5Y6A.pdf`): Mon-Fri, 8 periods (8:00-3:40, breaks 9:30-9:50, lunch 12:05-1:05,
  1:50-2:10). 8 courses incl. an open elective and two labs that share slots (ICS1611/ICS1612 batches).
  Also non-class periods: Tutorial, Self learning, Library, Mentor. The PDF text layer is garbled,
  so import must read the page image (OCR) and let the user correct the result.
- Hostel mess menu image (`mess.jpeg`): 7 days x 4 meals with time windows.

## Features in the mockup today
1. Today: single timeline of classes, meals, gym, meetings, sleep; Now/Next card; low-attendance alert.
2. Attendance: rule = per subject / overall / both; editable target (default 75%); per-subject ring,
   "can skip N" or "attend next N"; bottom sheet to mark Present / Absent / Cancelled with undo;
   last-12 history dots.
3. Inbox: tasks (tick off) and thoughts (quick notes), quick capture bar.
4. Import check: grid as read from the PDF, toggles for which non-class periods count, mess menu found.
5. Swipe-left page (Lawnchair feed): greeting, Now/Next, attendance chips, up next, mess, tasks.
6-7. Widgets: next class (2x2), overall % (2x2), today (4x2), quick add (4x1), all-subjects attendance
   (4x4), next meal (2x2), tasks left (2x2).
8. Notifications: reminder before class, "Did you attend?" with Present/Absent/Cancelled actions,
   smart warning when a subject drops below target.

## New requirements from the user (being added now)
- **Swipe-left page is fully customisable:** user can arrange any card anywhere, add/remove cards,
  and pick from a few default layouts. "Customise is a must."
- **Timetable changes:** swap two periods (same day or different days), give a period to another
  subject (a teacher takes another's slot), extend a period (double period), cancel; each change can be
  **just this once**, **from now on (permanent)**, or for a date range.
- **Edit past attendance:** change any past entry to Present / Absent / Cancelled, or clear it
  ("null": as if never recorded).
- **Light and dark theme** (system / light / dark).
- **Every card on the swipe-left page (and every widget) opens the matching screen in the app**:
  Now/Next → full timetable at the current class; an attendance card → that subject; Mess → full menu;
  Tasks → Inbox.

## Attendance maths (current)
- skip budget when at/above target T: floor(attended/T - total)
- classes needed when below: ceil((T*total - attended) / (1 - T))
- rule "both": skip = min(subject skip, overall skip); need = max(subject need, overall need)

## Open questions
- Does a lab count as one class or as 3 periods? Do tutorials count?
- How should a one-off swap affect attendance counting and notifications?
- Rust or Kotlin-only.
