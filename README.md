# mda-for-android

Нативный Android-клиент для self-hosted сервиса подкастов и аудиокниг **`mda`**.

Приложение работает поверх существующего REST API `mda` (cookie-сессии), повторяет логику и дизайн-токены `mda` (светлая и тёмная темы из Figma) и переиспользует проверенные подходы из `paab-for-android`.

## Основные возможности

- **Аутентификация**: первоначальная настройка (`setupRequired`) и вход по логину/паролю, сохранение `HttpOnly` cookie в `PersistentCookieJar`, единый `OkHttpClient` для API, обложек (Coil) и аудиопотоков (Media3). При `401` плеер останавливается и выполняется переход на экран входа.
- **Плеер и очередь**: `MediaSessionService` + `ExoPlayer` с LRU-кэшем (256 МБ), управлением с экрана блокировки/уведомления, паузой при отключении наушников, раздельными скоростями для подкастов и аудиокниг (`0.5x–2.0x`), перемоткой `-15s / +30s`, `Go to time`, `Show notes` / `Show chapters`, перестановкой и удалением из очереди.
- **Синхронизация прогресса**: периодический sync, отдельный `didSeek`, явный `completed = true` по завершению трека и автопереход по `nextTarget`. При ошибке сети прогресс сохраняется в DataStore и досылается при восстановлении связи перед новыми обновлениями.
- **Подписки**: карусель подкастов, обновление одного/всех фидов, отписка с 15-секундным Undo, список эпизодов, `Mark all listened`, добавление в очередь, скачивание/удаление эпизода на сервере, Show notes.
- **Аудиокниги**: навигация по папкам (`relPath`), rescan библиотеки, окно глав с автоскроллом к активной главе, добавление/удаление всей книги или отдельных глав в один агрегированный элемент плейлиста.
- **Добавление подкастов**: RSS URL и импорт OPML (через SAF).
- **Настройки**: время ежедневного обновления (`00:00–23:59`), тёмная тема, переключатель серверного SOCKS5-прокси с отображением текущего IP, плавающий мини-плеер, экспорт OPML, информация о версиях и выход из аккаунта.

## Конфигурация сервера

Адрес сервера задаётся в [app/build.gradle.kts](app/build.gradle.kts):

```kotlin
buildConfigField("String", "MDA_BASE_URL", "\"http://192.168.0.222:5050\"")
```

Cleartext HTTP в [network_security_config.xml](app/src/main/res/xml/network_security_config.xml) разрешён только для `192.168.0.222`, `127.0.0.1` и `localhost`.

## Требования

- JDK 21
- Android SDK 35 (`compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`)

## Сборка и запуск тестов

```bash
# Сборка debug APK (com.mda.app.test)
./gradlew assembleDebug

# JVM unit-тесты (15 тестов)
./gradlew testDebugUnitTest

# Android lint
./gradlew lintDebug

# Instrumentation E2E-тесты на эмуляторе/устройстве (11 тестов)
./scripts/run-emulator-tests.sh
```

Если эмулятор запущен на Mac-хосте и тесты гоняются из VirtualBuddy VM, задайте сокет ADB (скрипт также автоматически проверяет `192.168.0.225:5037`, `192.168.64.1:5037` и `192.168.0.201:5037`):

```bash
ADB_SERVER_SOCKET=tcp:192.168.0.225:5037 ./scripts/run-emulator-tests.sh
```

Готовый debug APK сохраняется в `app/build/outputs/apk/debug/app-debug.apk`.

## Структура проекта

```text
app/src/main/java/com/mda/app/
├── data/
│   ├── model/         # DTO под REST API mda
│   ├── network/       # MdaApiClient, PersistentCookieJar
│   ├── preferences/   # AppPreferences (DataStore: тема, мини-плеер, pending progress)
│   └── repository/    # AuthRepository, PlaybackSyncManager
├── di/                # Hilt NetworkModule
├── playback/          # PlaybackService (Media3), PlaybackController
└── ui/
    ├── components/    # PlayerCard, MiniPlayerBar, MdaBottomNavBar, модалки, баннеры
    ├── screens/       # auth, home, subscriptions, audiobooks, addpodcast, settings
    ├── theme/         # Палитра mda (light/dark), типографика Inter
    └── util/          # Formatters
```

## Release-подпись и GitHub Releases

Подробная инструкция по созданию приватного keystore, настройке GitHub Secrets (`MDA_RELEASE_*`) и локальной/CI-сборке подписанного `app-release.apk` (`com.mda.app`) находится в [docs/android-release-signing.md](docs/android-release-signing.md).

- PR → `.github/workflows/ci.yml`
- Push в `main` → `.github/workflows/build-release.yml` (артефакт `mda-release-apk`)
- Тег `v*` → `.github/workflows/release.yml` (GitHub Release с `mda-<tag>.apk`)
