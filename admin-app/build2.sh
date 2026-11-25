#!/bin/bash
# «لوحة تفاؤل» 1.0 (2) — Swift UIKit + UIScene, the main app's exact swiftc/ld64.lld recipe (proj/build.sh), min iOS 16.
set -e
B=/home/user/iosbuild; A=$B/adminapp; SDK=$B/s27/iPhoneOS27.0.sdk; SDKL=$B/s27o/iPhoneOS27.0.sdk
SWIFTC="$B/swift64/usr/bin/swiftc -target arm64-apple-ios16.0 -sdk $SDK -resource-dir $B/rsrc64 -I $B/rsrc64/shims -module-cache-path $B/mcache64 -swift-version 5 -Osize -parse-as-library"
LD="/usr/lib/llvm-16/bin/ld64.lld -arch arm64 -platform_version ios 16.0 27.0 -syslibroot $SDKL -L$SDK/usr/lib/swift -L$SDK/usr/lib -lSystem -lobjc -rpath /usr/lib/swift -rpath @executable_path/Frameworks -dead_strip -dead_strip_dylibs -adhoc_codesign -x"
OUT=$A/build2; mkdir -p $OUT; cd $OUT; rm -f TafaulPanel *.o
$B/swift64/usr/bin/clang --target=arm64-apple-ios16.0 -isysroot $SDK -O2 -c $B/t/avail.c -o avail.o
$B/swift64/usr/bin/clang --target=arm64-apple-ios16.0 -isysroot $SDK -fobjc-arc -fmodules -fmodules-cache-path=$B/mcache64 -O2 -c $A/swift/main.m -o main.o
$SWIFTC -Xfrontend -disable-concrete-type-metadata-mangled-name-accessors -module-name TafaulPanel -c $A/swift/Panel.swift -wmo -o app.o
$LD -framework UIKit -framework WebKit app.o avail.o main.o -o TafaulPanel 2>&1 | grep -v UIUtilities || true
ls -la TafaulPanel
