# Verification Gate Rules

Адаптировано из `paab-for-android/.agents/rules/verification-gate.md` под `mda-for-android`.

## Rule 1: Stop-gate по реальным пользовательским путям
Любые изменения в runtime-коде (`playback/`, `data/`, `ui/`, `di/`, `app/build.gradle.kts`, `AndroidManifest.xml`) считаются незавершёнными, пока не пройдены реальные проверки:
- JVM unit-тесты (`./gradlew testDebugUnitTest`) **не являются** достаточным доказательством работы `PlaybackService`, `ExoPlayer`, cookie-стриминга, DataStore или Compose UI.
- Для изменений в плеере, синхронизации, авторизации или UI обязателен прогон instrumentation-тестов (`./scripts/run-emulator-tests.sh`) на подключённом эмуляторе (`emulator-5554`) или устройстве.
- Запрещено подменять реальный прогон аргументом «компиляция прошла» или «unit-тесты зелёные». Если эмулятор недоступен — зафиксируй блокер и запроси запуск у пользователя (см. `.agents/skills/android-verification/SKILL.md`).

## Rule 2: Реальные компоненты вместо хрупких моков
- Для проверки API, cookie и синхронизации использовать `MockWebServer` + реальный `AppPreferences` (DataStore) и `PersistentCookieJar` (`SharedPreferences`).
- Для проверки плеера использовать реальный `PlaybackService` + `ExoPlayer` + `MediaController` с валидным генерируемым WAV-потоком и `Accept-Ranges: bytes` (проверяя реальную передачу `Cookie`, `STATE_READY`, `isPlaying`, seek, скорости, `STATE_ENDED` → `completed: true` → автопереход и обработку HTTP-ошибок).
- JVM unit-тесты оставлять для чистой логики: форматтеры, валидаторы, иерархия папок, контрастность, парсинг DTO и `PersistentCookieJar`.

## Rule 3: Визуальный гейт для UI
- Любая правка Compose UI обязана подтверждаться реальным скриншотом с эмулятора/устройства и side-by-side сверкой с целевым макетом Figma (см. `.agents/rules/design-gate.md`).

## Rule 4: Обязательства независимого ревью (`review`)
При проверке diff subagent `review` оценивает:
- корректность кода и отсутствие регрессий;
- адекватность тестового покрытия (изменения в `playback/` / `data/` / `ui/` без `androidTest` — блокирующее замечание);
- для UI-изменений — наличие сверки с конкретными `node_id` Figma и реальными скриншотами.
