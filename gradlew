#!/usr/bin/env bash
set -euo pipefail

# Лёгкая обёртка Gradle для запуска в WSL / Linux без предустановленного Gradle и бинарного wrapper.jar.
GRADLE_VERSION="8.9"
DIST_URL="https://services.gradle.org/distributions/gradle-${GRADLE_VERSION}-bin.zip"
CACHE_DIR="${HOME}/.gradle/quest-store-dist"
GRADLE_HOME="${CACHE_DIR}/gradle-${GRADLE_VERSION}"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

if [ ! -x "${GRADLE_HOME}/bin/gradle" ]; then
    echo ">>> Скачивание Gradle ${GRADLE_VERSION}..."
    mkdir -p "${CACHE_DIR}"
    TMP_ZIP="${CACHE_DIR}/gradle-${GRADLE_VERSION}-bin.zip.part"
    curl -fSL "${DIST_URL}" -o "${TMP_ZIP}"
    unzip -q -o "${TMP_ZIP}" -d "${CACHE_DIR}"
    rm -f "${TMP_ZIP}"
    chmod +x "${GRADLE_HOME}/bin/gradle"
fi

if [ -z "${ANDROID_HOME:-}" ] && [ -d "${HOME}/Android/Sdk" ]; then
    export ANDROID_HOME="${HOME}/Android/Sdk"
    export ANDROID_SDK_ROOT="${HOME}/Android/Sdk"
fi

exec "${GRADLE_HOME}/bin/gradle" --project-dir "${SCRIPT_DIR}" "$@"
