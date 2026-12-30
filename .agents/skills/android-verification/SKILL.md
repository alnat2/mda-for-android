---
name: android-verification
description: End-to-end Android verification workflow for mda-for-android in the VirtualBuddy VM environment. Covers connecting to the Mac-host emulator via ADB_SERVER_SOCKET, running JVM unit tests, lint, real PlaybackService + MockWebServer + Compose androidTest suites, and capturing real emulator screenshots for side-by-side Figma comparison.
---

# mda-for-android Verification Skill

Адаптировано из `paab-for-android/.agents/skills/android-verification/SKILL.md` под `mda-for-android`.

## 1. Подключение к эмулятору из VirtualBuddy VM

Эмулятор запускается на **Mac-хосте**. Из VM используй `ADB_SERVER_SOCKET` (не `ANDROID_ADB_SERVER_HOST`):

```bash
# Актуальный LAN-сокет хоста (проверен на 2026-12-29):
ADB_SERVER_SOCKET=tcp:192.168.0.225:5037 adb devices -l
# Альтернативы (VirtualBuddy NAT gateway / другой IP хоста):
ADB_SERVER_SOCKET=tcp:192.168.64.1:5037 adb devices -l
ADB_SERVER_SOCKET=tcp:192.168.0.201:5037 adb devices -l
# Проверка загрузки:
ADB_SERVER_SOCKET=tcp:192.168.0.225:5037 adb -s emulator-5554 shell getprop sys.boot_completed
```

Если ни один сокет не отвечает — остановись и попроси пользователя поднять `adb -a -P 5037 start-server` и эмулятор на Mac-хосте. Не подменяй проверку одними unit-тестами.

## 2. Стандартные команды проверки

```bash
# 1. JVM unit-тесты + lint + сборка
./gradlew testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest

# 2. Все instrumentation E2E-тесты (PlaybackService, Auth/Sync, Compose UI)
ADB_SERVER_SOCKET=tcp:192.168.0.225:5037 ./scripts/run-emulator-tests.sh

# 3. Один конкретный класс
ADB_SERVER_SOCKET=tcp:192.168.0.225:5037 ./scripts/run-emulator-tests.sh com.mda.app.PlaybackServiceE2ETest

# 4. Подписанная release-сборка (нужны MDA_RELEASE_* в local.properties или env)
./gradlew :app:assembleRelease
```

## 3. Скриншоты и side-by-side проверка с Figma

После любых UI-правок:

```bash
export ADB_SERVER_SOCKET=tcp:192.168.0.225:5037
adb -s emulator-5554 exec-out screencap -p > /path/to/scratch/<screen>.png
adb -s emulator-5554 logcat -d -s AndroidRuntime:E FATAL:E | head -n 30
```

- Снимай скриншоты в **light** и **dark** темах.
- Сравнивай каждый скриншот **напрямую** с полным `get_screenshot` из Figma (число кнопок, точные иконки, слайдер, свитчи, отступы, перенос/усечение текста, силуэт).
- Не путай проверку на эмуляторе с проверкой на физическом телефоне — всегда явно указывай, что именно проверялось.

## 4. Правила написания тестов

- **API / Cookie / Sync**: использовать `MockWebServer`, реальный `AppPreferences` (DataStore) и `PersistentCookieJar` (`SharedPreferences`).
- **Плеер**: использовать реальный `PlaybackService` + `ExoPlayer` + `MediaController` с генерируемым WAV-потоком (`Accept-Ranges: bytes`), проверяя cookie на запросе аудиопотока, паузу, `didSeek: true`, раздельные скорости, `STATE_ENDED` → `completed: true` → автопереход, `404`-ошибку и безопасный no-op на пустой очереди.
- **UI**: Compose `androidTest` для реальных экранов и модалок (включая `fontScale = 1.5f`, автоскролл к активной главе, закрытие/Retry баннеров).
- **Живой сервер `http://192.168.0.222:5050`**: избегать разрушающих действий (не удалять подписки и не менять настройки без явного запроса).
