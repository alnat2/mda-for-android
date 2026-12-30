---
name: frontend-implementation
description: Implement mda-for-android UI components and screens in Jetpack Compose from approved Figma sections using Material 3, Hugeicons vector drawables, mda design tokens, and strict design-to-code verification.
---

# mda-for-android Frontend Implementation

Адаптировано из `paab-for-android/.agents/skills/frontend-implementation/SKILL.md` под проект `mda-for-android`.

## Прочитать перед стартом

- `AGENTS.md`
- `.agents/rules/design-gate.md`
- `.agents/rules/feature-integrity.md`
- `.agents/skills/mda-figma-sync/SKILL.md`
- `app/src/main/java/com/mda/app/ui/theme/Color.kt`, `Theme.kt`, `Type.kt`
- Существующие компоненты в `app/src/main/java/com/mda/app/ui/components/`
- По необходимости — эталонные Compose-реализации из соседнего `../paab-for-android/app/src/main/java/com/paab/app/ui/components/` (с обязательной адаптацией цветов, иконок и деталей строго под фреймы `mda` в Figma!).

## Жёсткие шлюзы

- Реализуй только секции/фреймы из Figma со статусом `Ready for Development` (если статус не виден — подтверди по скриншоту/словам пользователя, иначе спроси).
- Запрещено выдумывать поведение, варианты, подписи, иконки, отступы, цвета или состояния.
- Если нужный файл/фрейм/статус в Figma недоступен — остановись и сообщи: `I do not have access to the file/frame needed for this task.`
- Запрещено продолжать «по памяти» или «похоже на paab».
- Запрещены приватные `StatusCard` / локальные баннеры — только канонический баннер по Figma `1669:19872`.
- Любое изменение общего паттерна требует `Cross-screen Refactor Sweep` по всему проекту.
- При установке на телефон по умолчанию использовать release `com.mda.app`; debug `com.mda.app.test` — только по явному запросу.

## Обязательный порядок работы

1. Проверь точные `node_id` в Figma-файле `3CmMv8wYlyNz9qDDdOd2Ka` (страницы `screens`, `android`, `components`, `logos`) и подтверди статус `Ready for Development`.
2. Выгрузи `get_design_context` и полный `get_screenshot` для экрана **и** для каждого мастер-компонента (размеры в `dp`, шрифты и `lineHeight` в `sp`, радиусы, границы, тени, точные имена иконок).
3. Сверь поведение с существующим REST API `mda` (`MdaApiClient.kt` / `MdaModels.kt`) — не выдумывай отсутствующие эндпоинты и состояния.
4. Проверь, есть ли готовый выверенный компонент в `../paab-for-android/app/src/main/java/com/paab/app/ui/components/` — адаптируй его вместо упрощённого переписывания с нуля, но каждый пиксель/иконку/контрол сверь по `mda` Figma.
5. Реализуй в Jetpack Compose + Material 3 + Hugeicons (`R.drawable.ic_huge_*.xml`):
   - используй семантические токены `MaterialTheme.colorScheme` (не хардкодь hex в UI-коде);
   - аудит родительских отступов: исключи double padding (включая `Scaffold innerPadding` + `statusBarsPadding()`);
   - проверь fit на ширине `320dp` (без клиппинга и неоправданного `TextOverflow.Ellipsis`);
   - `Arrangement.spacedBy(...)` вместо ручных `Spacer` там, где в Figma есть `gap`;
   - `Modifier.size(...)` для квадратных элементов;
   - доступность и тестируемость (`contentDescription`, `role`, `testTag`), touch targets не меньше 44–48dp;
   - держи Composable тонкими, бизнес-логику — в ViewModel/репозиториях.
6. Проверка:
   - `./gradlew testDebugUnitTest lintDebug assembleDebug`
   - `./scripts/run-emulator-tests.sh`
   - реальный скриншот каждого изменённого экрана с `emulator-5554` в **light** и **dark** темах;
   - прямое **side-by-side** сравнение с эталонным `get_screenshot` из Figma (контролы, иконки, слайдер, свитчи, строки текста, отступы, тени, скругления).

## Основные параметры проекта

- Корень: Android Gradle (`app/`)
- Пакет: `com.mda.app` (debug `.test`)
- Основной Figma-файл: `3CmMv8wYlyNz9qDDdOd2Ka`
- Иконки: Hugeicons (`app/src/main/res/drawable/ic_huge_*.xml`)
- Шрифт: `InterFontFamily` (`app/src/main/java/com/mda/app/ui/theme/Type.kt`)
- Сервер по умолчанию: `http://192.168.0.222:5050` (`BuildConfig.MDA_BASE_URL`)

## Спроси перед кодированием, если

- Статус `Ready for Development` не подтверждён.
- В Figma есть элемент, для которого нет API/контракта в `mda`.
- Отсутствует точный вектор `ic_huge_*` в `res/drawable/` или рендер визуально отличается.
- Имя токена совпадает, но значения в Figma и `Color.kt` различаются.
- Правка требует изменений Go-бэкенда `mda`.

## Done Check

- [ ] Каждый затронутый экран и мастер-компонент проверен через `get_design_context` + полный `get_screenshot`.
- [ ] Количество контролов, идентичность иконок и значения токенов (`light`/`dark`) проверены.
- [ ] Нет лишних элементов, которых нет на макете Figma.
- [ ] Нет double padding и усечения текста, который помещается в макете (включая `320dp`).
- [ ] `testDebugUnitTest`, `lintDebug` и `run-emulator-tests.sh` зелёные.
- [ ] Реальные скриншоты с эмулятора сверены side-by-side с Figma.
