#!/bin/bash
# «لوحة تفاؤل» WebView app — Objective-C, same toolchain/SDK/lld as proj/build.sh. Min iOS 15.
set -e
B=/home/user/iosbuild; A=$B/adminapp; SDK=$B/s27/iPhoneOS27.0.sdk
OUT=$A/build; mkdir -p $OUT; cd $OUT
$B/swift64/usr/bin/clang --target=arm64-apple-ios15.0 -isysroot $SDK -fobjc-arc -fmodules -Os -Wall -c $A/src/main.m -o main.o
/usr/lib/llvm-16/bin/ld64.lld -arch arm64 -platform_version ios 15.0 27.0 -syslibroot $SDK -L$SDK/usr/lib -lSystem -lobjc \
  -framework Foundation -framework UIKit -framework WebKit -dead_strip -adhoc_codesign -x main.o -o TafaulPanel
ls -la TafaulPanel
