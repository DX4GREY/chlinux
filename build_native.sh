#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
JDK_INC="${JAVA_HOME:-/data/data/com.termux/files/usr/lib/jvm/java-21-openjdk}/include"
OUT_SO="$PROJECT_DIR/app/src/main/jniLibs/arm64-v8a/libchlinuxpty.so"

mkdir -p "$(dirname "$OUT_SO")"
clang -shared -fPIC -O2 -Wall -Wextra \
  -Wl,-z,max-page-size=16384 \
  -I"$JDK_INC" \
  -I"$JDK_INC/linux" \
  -o "$OUT_SO" \
  "$PROJECT_DIR/app/src/main/cpp/chlinuxpty.c"

echo "Built $OUT_SO successfully."
