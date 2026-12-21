"""Guard: accessibility and privacy decisions in the app code (design doc, anti-goals). Run: python tools/ui_lint.py

1. Taps go through Modifier.tap (48 dp target, role, label): raw .clickable( only in ui/kit/Kit.kt.
2. Every selectable( / toggleable( declares a TalkBack role.
3. No hard-coded Compose colours outside the Glass palette (ui/theme).
4. The app stays offline: the manifest removes INTERNET, and nothing requests it.
6. The swipe-left page can open the app: the manifest asks for SYSTEM_ALERT_WINDOW and the overlay
   checks canOpenApp before starting an activity (Android 14+ blocks it otherwise; found 2026-12-21).
5. Reminders are exact: the manifest asks for USE_EXACT_ALARM (decided 2026-12-21, after an
   inexact alarm on the emulator was given a one-hour window).
7. Today shows everything with a time in one list, every day: it builds its list from Agenda.today
   and never folds entries away by kind or routine (decided 2026-12-21 by the user).
8. The semester start date lives in the semester menu on Attendance, not in Settings (decided 2026-12-21).
9. The edge swipe stays private: its accessibility service only listens for window changes and never
   reads screen content, and only the system can bind it.
"""
import pathlib, re, sys
root = pathlib.Path(__file__).resolve().parent.parent
src = root / 'app/src/main/kotlin'
errs = []
for f in src.rglob('*.kt'):
    rel = f.relative_to(root).as_posix()
    text = f.read_text(encoding='utf-8')
    for n, line in enumerate(text.splitlines(), 1):
        code = line.split('//')[0]
        if re.search(r'\.clickable\s*[({]', code) and not rel.endswith('ui/kit/Kit.kt'):
            errs.append(f'{rel}:{n}: use Modifier.tap(...) instead of .clickable (48 dp target and TalkBack role)')
        if re.search(r'Color\(0x', code) and '/ui/theme/' not in rel:
            errs.append(f'{rel}:{n}: hard-coded colour; use a Glass palette token')
    for m in re.finditer(r'\.(selectable|toggleable)\(', text):
        call = text[m.end():m.end() + 200]
        if 'role' not in call.split(')')[0] + call[:120]:
            n = text[:m.start()].count('\n') + 1
            errs.append(f'{rel}:{n}: {m.group(1)}( without a role for TalkBack')
manifest = (root / 'app/src/main/AndroidManifest.xml').read_text(encoding='utf-8')
if 'android.permission.USE_EXACT_ALARM"' not in manifest:
    errs.append('AndroidManifest.xml: must request android.permission.USE_EXACT_ALARM so class reminders are on time')
if 'android.permission.SYSTEM_ALERT_WINDOW"' not in manifest:
    errs.append('AndroidManifest.xml: must request SYSTEM_ALERT_WINDOW so swipe-left cards can open Planner on Android 14+')
feed_src = (root / 'app/src/main/kotlin/app/planner/feed/FeedService.kt').read_text(encoding='utf-8')
if 'if (!canOpenApp(ctx))' not in feed_src:
    errs.append('FeedService.kt: open() must check canOpenApp(ctx) first; a plain startActivity from the overlay is silently blocked')
if 'android.permission.INTERNET" tools:node="remove"' not in manifest:
    errs.append('AndroidManifest.xml: must remove android.permission.INTERNET (the app is offline by design)')
if re.search(r'<uses-permission android:name="android.permission.INTERNET"\s*/>', manifest):
    errs.append('AndroidManifest.xml: requests INTERNET')
today_src = (root / 'app/src/main/kotlin/app/planner/ui/TodayScreen.kt').read_text(encoding='utf-8')
if 'Agenda.today(' not in today_src:
    errs.append('TodayScreen.kt: build the list from Agenda.today so meals, timetables and timed tasks all show')
if re.search(r'\bit\.routine\b|folded|Also: ', today_src):
    errs.append('TodayScreen.kt: do not fold entries away; everything with a time goes in the one list')
att_src = (root / 'app/src/main/kotlin/app/planner/ui/AttendanceScreen.kt').read_text(encoding='utf-8')
set_src = (root / 'app/src/main/kotlin/app/planner/ui/SettingsScreen.kt').read_text(encoding='utf-8')
if 'Change start date' not in att_src:
    errs.append('AttendanceScreen.kt: the semester menu must offer "Change start date"')
if 'trackFrom = ' in set_src or 'Counting attendance since' in set_src:
    errs.append('SettingsScreen.kt: the start date belongs in the semester menu on Attendance')
edge_xml = (root / 'app/src/main/res/xml/edge_service.xml').read_text(encoding='utf-8')
if 'android:canRetrieveWindowContent="false"' not in edge_xml or 'accessibilityEventTypes="typeWindowStateChanged"' not in edge_xml:
    errs.append('edge_service.xml: the edge swipe must only listen for window changes and never read screen content')
if 'android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"' not in manifest:
    errs.append('AndroidManifest.xml: the edge service must be bindable only by the system (BIND_ACCESSIBILITY_SERVICE)')
# Rule 10: the app never names Lawnchair (owner, 2026-12-22). The page works on any launcher.
for src in list((root / 'app/src').rglob('*')) + list((root / 'core/src').rglob('*')):
    if src.is_file() and src.suffix in ('.kt', '.xml', '.aidl', '.json', '.txt') and 'lawnchair' in src.read_text(encoding='utf-8', errors='ignore').lower():
        errs.append(f'{src.relative_to(root)}: do not mention Lawnchair in the app')
# Rule 11: the lab batch is asked, not fixed (owner, 2026-12-22). Both screens must offer it.
for name in ('Timetables.kt', 'SetupScreen.kt'):
    if 'LabBatch.set(' not in (root / 'app/src/main/kotlin/app/planner/ui' / name).read_text(encoding='utf-8'):
        errs.append(f'{name}: must let the user pick their lab batch (LabBatch.set)')
print('\n'.join(errs) if errs else 'ui lint ok')
sys.exit(1 if errs else 0)
