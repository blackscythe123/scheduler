"""Guard: user-facing copy has no dashes, no emoji and no banned words.
Scans Android string resources and Kotlin string literals in UI code. Run: python tools/copy_lint.py"""
import pathlib,re,sys
root=pathlib.Path(__file__).resolve().parent.parent
BAD=[(re.compile('[\u2012-\u2015\u2212]'),'dash (use a full stop or comma)'),
     (re.compile('[\U0001F000-\U0001FAFF\u2600-\u27BF]'),'emoji'),
     (re.compile(r'\b(bunk|bunking|simply|just click|oops)\b',re.I),'banned word')]
files=list(root.glob('app/src/main/res/values*/strings.xml'))+list(root.glob('core/src/main/kotlin/**/*.kt'))+list(root.glob('app/src/main/kotlin/**/*.kt'))
lit=re.compile(r'"((?:[^"\\]|\\.)*)"')
errs=[]
for f in files:
    for n,line in enumerate(f.read_text(encoding='utf-8').splitlines(),1):
        texts=[line] if f.suffix=='.xml' else lit.findall(line)
        for t in texts:
            for rx,why in BAD:
                if rx.search(t): errs.append(f"{f.relative_to(root)}:{n}: {why}: {t.strip()[:80]}")
print('\n'.join(errs) if errs else f"copy lint ok ({len(files)} files)")
sys.exit(1 if errs else 0)
