#!/usr/bin/env bash
# (2.38) Prepares what llama.cpp's Vulkan backend is compiled against, for the Vulkan experiment
# (Mali GPUs such as the Tab S11 Ultra's): the Khronos Vulkan headers (for vulkan.hpp) and the
# SPIR-V headers, each pinned to an exact commit, so a moved tag or a changed repository stops the
# build. The shader compiler (glslc) and the Vulkan library come from the pinned NDK itself.
#
# Build time only, and only when asked: CI runs this when the workflow is started by hand with
# "Vulkan experiment" ticked. Without it the app builds as usual, with no Vulkan backend. Nothing
# fetched here is run: the headers are only compiled against, and the SPIR-V headers' own CMake
# isn't used (a small package file is written here instead).
set -euo pipefail

TAG=vulkan-sdk-1.4.370.0
VULKAN_HEADERS_COMMIT=ca4ece43971296ea761ab4d80425b2bdc142db71
SPIRV_HEADERS_COMMIT=fb1379425b16e58dcbdda7be0f8604a7f5cdce78
NDK_VERSION=29.0.13113456
API=33

PROJECT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$PROJECT/third_party/vulkan"
STAMP="$OUT/PINNED"
WANT="$VULKAN_HEADERS_COMMIT $SPIRV_HEADERS_COMMIT $NDK_VERSION"

if [ -f "$OUT/paths.properties" ] && [ -f "$OUT/include/vulkan/vulkan.hpp" ] && [ "$(cat "$STAMP" 2>/dev/null)" = "$WANT" ]; then
  echo "Vulkan headers already prepared: $OUT"
  exit 0
fi

SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
NDK="$SDK/ndk/$NDK_VERSION"
GLSLC="$NDK/shader-tools/linux-x86_64/glslc"
LIBVULKAN="$NDK/toolchains/llvm/prebuilt/linux-x86_64/sysroot/usr/lib/aarch64-linux-android/$API/libvulkan.so"
if [ -z "$SDK" ] || [ ! -x "$GLSLC" ] || [ ! -f "$LIBVULKAN" ]; then
  echo "::error::Needs the Android SDK with ndk;$NDK_VERSION (its glslc and libvulkan.so; ANDROID_HOME=$SDK)"
  exit 1
fi

WORK="$(mktemp -d)"
trap 'rm -rf -- "$WORK"' EXIT

fetch() { # <repository> <expected commit> <folder>
  git -c advice.detachedHead=false clone --quiet --depth 1 --branch "$TAG" \
    "https://github.com/KhronosGroup/$1.git" "$WORK/$3"
  local got
  got="$(git -C "$WORK/$3" rev-parse HEAD)"
  if [ "$got" != "$2" ]; then
    echo "::error::$1 $TAG is commit $got, expected $2. Not using it."
    exit 1
  fi
}
fetch Vulkan-Headers "$VULKAN_HEADERS_COMMIT" vulkan
fetch SPIRV-Headers "$SPIRV_HEADERS_COMMIT" spirv

rm -rf "$OUT"
mkdir -p "$OUT/include" "$OUT/spirv/include" "$OUT/spirv/cmake"
cp -R "$WORK/vulkan/include/vulkan" "$WORK/vulkan/include/vk_video" "$OUT/include/"
cp -R "$WORK/spirv/include/spirv" "$OUT/spirv/include/"

# What find_package(SPIRV-Headers CONFIG) needs: one header-only target, nothing else.
cat > "$OUT/spirv/cmake/SPIRV-HeadersConfig.cmake" <<'CMAKE'
if(NOT TARGET SPIRV-Headers::SPIRV-Headers)
  add_library(SPIRV-Headers::SPIRV-Headers INTERFACE IMPORTED)
  set_target_properties(SPIRV-Headers::SPIRV-Headers PROPERTIES
    INTERFACE_INCLUDE_DIRECTORIES "${CMAKE_CURRENT_LIST_DIR}/../include")
endif()
set(SPIRV-Headers_FOUND TRUE)
CMAKE

# Where Gradle finds the NDK's own tools for this build.
cat > "$OUT/paths.properties" <<PROPS
glslc=$GLSLC
libvulkan=$LIBVULKAN
PROPS

echo "$WANT" > "$STAMP"
echo "Vulkan headers ($TAG) prepared in $OUT; glslc and libvulkan from NDK $NDK_VERSION"
