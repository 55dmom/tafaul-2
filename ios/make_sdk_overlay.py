#!/usr/bin/env python3
# v4.3: build /home/user/iosbuild/s27o — a symlink overlay of the iPhoneOS27.0 SDK whose SwiftUICore.tbd gains $ld$previous
# entries (→ SwiftUI for deployment targets < 18) for every SwiftUICore symbol that iOS 17.0's SwiftUI exported.
# Needs /tmp/SwiftUI17.0.tbd: https://raw.githubusercontent.com/xybp888/iOS-SDKs/master/iPhoneOS17.0.sdk/System/Library/Frameworks/SwiftUI.framework/SwiftUI.tbd
import os, re, shutil
B='/home/user/iosbuild'; SDK=B+'/s27/iPhoneOS27.0.sdk'; O=B+'/s27o/iPhoneOS27.0.sdk'
if os.path.exists(B+'/s27o'): shutil.rmtree(B+'/s27o')
def mirror(src,dst,skip):
    os.makedirs(dst)
    for n in os.listdir(src):
        if n!=skip: os.symlink(os.path.join(src,n), os.path.join(dst,n))
mirror(SDK,O,'System'); mirror(SDK+'/System',O+'/System','Library'); mirror(SDK+'/System/Library',O+'/System/Library','Frameworks')
mirror(SDK+'/System/Library/Frameworks',O+'/System/Library/Frameworks','SwiftUICore.framework')
os.makedirs(O+'/System/Library/Frameworks/SwiftUICore.framework')
tb=open(SDK+'/System/Library/Frameworks/SwiftUICore.framework/SwiftUICore.tbd').read()
t17=open('/tmp/SwiftUI17.0.tbd').read()
pat=r"(?<=[\[ ,])(_[A-Za-z0-9_$.]+)(?=[,\] \n])"
s17=set(re.findall(r"'([^']+)'", t17))|set(re.findall(pat, t17))
core={x for x in set(re.findall(r"'(_[^']+)'", tb))|set(re.findall(pat, tb)) if not x.startswith('$ld$')}
have=set()
for e in re.findall(r"'(\$ld\$previous\$[^']+)'", tb):
    i=e.find('$18.0$'); have.add(e[i+6:-1])
add=sorted(x for x in core if x in s17 and x not in have)
items=",\n                       ".join("'$ld$previous$/System/Library/Frameworks/SwiftUI.framework/SwiftUI$$2$1.0$18.0$%s$'"%x for x in add)
block="  - targets:         [ arm64e-ios, arm64-ios ]\n    symbols:         [ "+items+" ]\n"
open(O+'/System/Library/Frameworks/SwiftUICore.framework/SwiftUICore.tbd','w').write(tb.replace('\nexports:\n','\nexports:\n'+block,1))
print('added', len(add))
