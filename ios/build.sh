#!/bin/bash
set -e
B=/home/user/iosbuild; P=/home/user/iosbuild/proj; SDK=$B/s27/iPhoneOS27.0.sdk
SWIFTC="$B/swift64/usr/bin/swiftc -target arm64-apple-ios16.0 -sdk $SDK -resource-dir $B/rsrc64 -I $B/rsrc64/shims -module-cache-path $B/mcache64 -swift-version 5 -O -parse-as-library"
# v4.4: min iOS 16 (target ios16.0, platform_version 16.0). v4.3 (min iOS 17): link against an overlay of the SDK whose SwiftUICore.tbd adds $ld$previous entries (→ SwiftUI, for
# deployment targets < 18) for the 961 symbols iOS 17.0's SwiftUI exported but the SDK tbd does not map; without them a
# few symbols bind to SwiftUICore, which does not exist on iOS 17 → launch crash. Overlay: /home/user/iosbuild/s27o (symlinks).
SDKL=$B/s27o/iPhoneOS27.0.sdk
LD="/usr/lib/llvm-16/bin/ld64.lld -arch arm64 -platform_version ios 16.0 27.0 -syslibroot $SDKL -L$SDK/usr/lib/swift -L$SDK/usr/lib -lSystem -lobjc -rpath /usr/lib/swift -rpath @executable_path/Frameworks -dead_strip -dead_strip_dylibs -adhoc_codesign -x"
OUT=$P/build; mkdir -p $OUT
cd $OUT
$B/swift64/usr/bin/clang --target=arm64-apple-ios16.0 -isysroot $SDK -O2 -c $B/t/avail.c -o avail.o
if [ "$1" != widget ]; then
rm -f Tafaul
${SWIFTC/ -O / -Osize } -Xfrontend -disable-concrete-type-metadata-mangled-name-accessors -module-name Tafaul -c $P/Shared/*.swift $P/App/*.swift -wmo -o app.o
$LD -weak_framework Speech app.o avail.o -o Tafaul 2>&1 | grep -v UIUtilities || true
fi
if [ "$1" != app ]; then
rm -f TafaulWidget
$SWIFTC -module-name TafaulWidget -application-extension -c $P/Shared/*.swift $P/Widget/*.swift -wmo -o widget.o
# Xcode links every app extension (WidgetKit included) with -e _NSExtensionMain: Foundation's
# extension main starts the XPC listener, then ExtensionFoundation finds the Swift @main
# WidgetBundle through the __swift5_entry section. Entering at the Swift _main instead makes
# WidgetBundle.main() trap/return (xtool #313, CodexBar #1095) and the widget never reaches the gallery.
$LD -application_extension -e _NSExtensionMain -framework Foundation -framework WidgetKit -framework SwiftUI -weak_framework AppIntents widget.o avail.o -o TafaulWidget 2>&1 | grep -v UIUtilities || true
fi
ls -la
