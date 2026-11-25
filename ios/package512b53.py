# v5.1.2 build 53: «جديد» badge on Home tiles (newbadge53 patch). From package51b52.py: stage52 -> stage53, app binary only.
# v5.1 build 52 OFFICIAL (from package502b51.py): no accounts / no user data — «صفحات», «ذكرني», Google sign-in, sync removed;
# «الإقلاع» in the «صفحات» bar slot; «تواصل معنا» → t.me/tafaulapp; new privacy texts (11 langs, i18n/delta_v65_all.json).
# Only the APP binary changes (widget binary identical to b49–b51; re-signed). Resources from stage51. Google URL scheme dropped from Info.plist.
import plistlib, shutil, os, subprocess, hashlib, json
B='/home/user/iosbuild'; P=B+'/proj'
BUILD=os.environ.get('OUT',P+'/build')
src=P+'/stage52'; dst=P+'/stage53'
if os.path.exists(dst): shutil.rmtree(dst)
shutil.copytree(src+'/Payload', dst+'/Payload', symlinks=True)
app=dst+'/Payload/Tafaul.app'; ext=app+'/PlugIns/TafaulWidget.appex'
for d in [app, ext]:
    cs=d+'/_CodeSignature'
    if os.path.exists(cs): shutil.rmtree(cs)
shutil.copy(BUILD+'/Tafaul', app+'/Tafaul'); os.chmod(app+'/Tafaul',0o755)
def load(f):
    raw=open(f,'rb').read(); fmt = plistlib.FMT_XML if raw.startswith(b'<?xml') else plistlib.FMT_BINARY
    return plistlib.loads(raw), fmt
for f in [app+'/Info.plist', ext+'/Info.plist']:
    d,fmt=load(f)
    d['CFBundleShortVersionString']='5.1.2'; d['CFBundleVersion']='53'; d['MinimumOSVersion']='16.0'
    if f==app+'/Info.plist' and 'CFBundleURLTypes' in d:
        d['CFBundleURLTypes']=[t for t in d['CFBundleURLTypes'] if not any('googleusercontent' in s for s in t.get('CFBundleURLSchemes',[]))]
        if not d['CFBundleURLTypes']: del d['CFBundleURLTypes']
    plistlib.dump(d, open(f,'wb'), fmt=fmt)
delta=json.load(open(B+'/newbadge53/i18n_delta_newbadge.json'))
for code,kv in delta.items():
    f=app+'/'+code+'.lproj/Localizable.strings'
    if not os.path.exists(f): print('skip', code); continue
    d,fmt=load(f); n0=len(d); d.update(kv); plistlib.dump(d, open(f,'wb'), fmt=fmt); print(code, n0, '->', len(d))
ldid=B+'/keep/ldid'
r1=subprocess.run([ldid,'-S'+B+'/keep/ent_ext.plist',ext],capture_output=True,text=True)
r2=subprocess.run([ldid,'-w','-S'+B+'/keep/ent_app.plist',app],capture_output=True,text=True)
print('ldid', r1.returncode, r1.stderr[:300], r2.returncode, r2.stderr[:300])
ipa=dst+'/tafaul.ipa'
if os.path.exists(ipa): os.remove(ipa)
subprocess.run(f'cd {dst} && zip -qr -9 -X tafaul.ipa Payload && advzip -z -4 tafaul.ipa >/dev/null', shell=True, check=True)
print(os.path.getsize(ipa), hashlib.sha256(open(ipa,'rb').read()).hexdigest())
