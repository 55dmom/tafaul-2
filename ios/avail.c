
#include <stdint.h>
#include <stdbool.h>
typedef struct { uint32_t platform; uint32_t version; } dyld_build_version_t;
extern bool _availability_version_check(uint32_t count, dyld_build_version_t versions[]);
int32_t __isPlatformVersionAtLeast(uint32_t Platform, uint32_t Major, uint32_t Minor, uint32_t Subminor) {
  dyld_build_version_t v[] = {{Platform, ((Major & 0xffff) << 16) | ((Minor & 0xff) << 8) | (Subminor & 0xff)}};
  return _availability_version_check(1, v);
}
int32_t __isOSVersionAtLeast(int32_t Major, int32_t Minor, int32_t Subminor) {
  return __isPlatformVersionAtLeast(2 /*PLATFORM_IOS*/, Major, Minor, Subminor);
}
