#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
CPP_DIR="$REPO_ROOT/src/main/cpp/rive"

OS_NAME="$(uname -s)"
case "$OS_NAME" in
    Darwin)
        LIB_NAME="libkittytune_rive.dylib"
        DEFAULT_BUILD_DIR="build/native-rive-mac"
        JOBS="$(sysctl -n hw.ncpu 2>/dev/null || echo 4)"
        ;;
    Linux)
        LIB_NAME="libkittytune_rive.so"
        DEFAULT_BUILD_DIR="build/native-rive-linux"
        JOBS="$(nproc 2>/dev/null || echo 4)"
        ;;
    *)
        echo "Unsupported OS for build-native-rive.sh: $OS_NAME" >&2
        exit 1
        ;;
esac

BUILD_DIR="$DEFAULT_BUILD_DIR"
OUT_DIR="src/main/resources/native"
RIVE_DEPS_ROOT="${RIVE_DEPS_ROOT:-}"
JAVA_HOME_ARG="${JAVA_HOME:-}"
FETCHCONTENT_BASE_DIR=""

while [[ $# -gt 0 ]]; do
    case "$1" in
        --build-dir)
            BUILD_DIR="$2"
            shift 2
            ;;
        --out-dir)
            OUT_DIR="$2"
            shift 2
            ;;
        --rive-deps-root)
            RIVE_DEPS_ROOT="$2"
            shift 2
            ;;
        --java-home)
            JAVA_HOME_ARG="$2"
            shift 2
            ;;
        --fetchcontent-base-dir)
            FETCHCONTENT_BASE_DIR="$2"
            shift 2
            ;;
        *)
            echo "Unknown argument: $1" >&2
            exit 1
            ;;
    esac
done

resolve_path() {
    case "$1" in
        /*) printf '%s\n' "$1" ;;
        *) printf '%s/%s\n' "$REPO_ROOT" "$1" ;;
    esac
}

RESOLVED_BUILD="$(resolve_path "$BUILD_DIR")"
RESOLVED_OUT="$(resolve_path "$OUT_DIR")"

CMAKE_ARGS=(
    -S "$CPP_DIR"
    -B "$RESOLVED_BUILD"
    -DCMAKE_BUILD_TYPE=Release
)

if command -v ninja >/dev/null 2>&1; then
    CMAKE_ARGS+=(-G Ninja)
fi
if [[ -n "$JAVA_HOME_ARG" ]]; then
    CMAKE_ARGS+=("-DJAVA_HOME=$JAVA_HOME_ARG")
fi
if [[ -n "$RIVE_DEPS_ROOT" ]]; then
    CMAKE_ARGS+=("-DRIVE_DEPS_ROOT=$RIVE_DEPS_ROOT")
fi
if [[ -n "$FETCHCONTENT_BASE_DIR" ]]; then
    CMAKE_ARGS+=("-DFETCHCONTENT_BASE_DIR=$FETCHCONTENT_BASE_DIR")
fi

cmake "${CMAKE_ARGS[@]}"
cmake --build "$RESOLVED_BUILD" --parallel "$JOBS"

BUILT_LIB="$RESOLVED_BUILD/$LIB_NAME"
if [[ ! -f "$BUILT_LIB" ]]; then
    echo "Expected $BUILT_LIB was not produced" >&2
    exit 1
fi

mkdir -p "$RESOLVED_OUT"
cp -f "$BUILT_LIB" "$RESOLVED_OUT/$LIB_NAME"
echo "Built $LIB_NAME ($(wc -c < "$BUILT_LIB") bytes) -> $RESOLVED_OUT"
