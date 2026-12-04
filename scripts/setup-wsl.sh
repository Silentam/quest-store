#!/usr/bin/env bash
set -euo pipefail

# Настройка минимального Android SDK + JDK 17 внутри WSL (Ubuntu) без Android Studio.
# Запуск из корня quest-store:
#   bash scripts/setup-wsl.sh

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ANDROID_SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
CMDLINE_ZIP_URL="https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip"

echo "==> [1/4] Проверка и установка пакетов apt (openjdk-17-jdk, unzip, curl)..."
if ! command -v javac >/dev/null 2>&1 || ! command -v unzip >/dev/null 2>&1; then
    sudo apt-get update
    sudo apt-get install -y openjdk-17-jdk-headless unzip curl
else
    echo "    javac и unzip уже установлены."
fi

export JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$(command -v javac)")")")"
echo "    JAVA_HOME=${JAVA_HOME}"

echo "==> [2/4] Установка Android Command-Line Tools в ${ANDROID_SDK}..."
SDKMANAGER="${ANDROID_SDK}/cmdline-tools/latest/bin/sdkmanager"
if [ ! -x "${SDKMANAGER}" ]; then
    mkdir -p "${ANDROID_SDK}/cmdline-tools"
    TMP_ZIP="/tmp/cmdline-tools.zip"
    curl -fSL "${CMDLINE_ZIP_URL}" -o "${TMP_ZIP}"
    rm -rf "${ANDROID_SDK}/cmdline-tools/latest" "${ANDROID_SDK}/cmdline-tools/cmdline-tools"
    unzip -q "${TMP_ZIP}" -d "${ANDROID_SDK}/cmdline-tools"
    mv "${ANDROID_SDK}/cmdline-tools/cmdline-tools" "${ANDROID_SDK}/cmdline-tools/latest"
    rm -f "${TMP_ZIP}"
else
    echo "    sdkmanager уже установлен."
fi

echo "==> [3/4] Принятие лицензий и загрузка платформ (android-34, build-tools 34.0.0)..."
yes | "${SDKMANAGER}" --sdk_root="${ANDROID_SDK}" --licenses >/dev/null || true
"${SDKMANAGER}" --sdk_root="${ANDROID_SDK}" \
    "platform-tools" \
    "platforms;android-34" \
    "build-tools;34.0.0"

echo "==> [4/4] Запись local.properties..."
cat > "${PROJECT_DIR}/local.properties" <<EOF
sdk.dir=${ANDROID_SDK}
EOF

chmod +x "${PROJECT_DIR}/gradlew" 2>/dev/null || true

echo ""
echo "Готово! Среда сборки в WSL настроена."
echo "Чтобы собрать debug-APK, выполните:"
echo "  cd \"${PROJECT_DIR}\" && bash ./gradlew assembleDebug"
