---
name: mda-figma-sync
description: Prevent Figma-to-Compose drift in mda-for-android by enforcing exact-node verification, shared-component precedence, exact icon and token checks, and side-by-side visual verification before changing or accepting Android UI code.
---

# mda Figma Sync (Android / Compose)

Адаптировано из `mda/skills/mda-frontend-figma-sync/SKILL.md` под Jetpack Compose в `mda-for-android`.

## Цель

Исключить дрифт между:
- мастер-компонентами в Figma (`3CmMv8wYlyNz9qDDdOd2Ka`),
- конкретными мобильными экранами/модалками в Figma,
- Compose-кодом (`app/src/main/java/com/mda/app/ui/`),
- реальным рендером на `emulator-5554`.

## Нерушимые правила

1. **Никогда не менять общий Compose-компонент только по экрану.**
   Всегда инспектировать **два** узла:
   - точный `node_id` экрана/модалки;
   - точный `node_id` мастер-компонента.
   Внутренняя структура идёт из мастер-компонента, внешняя композиция и расстояния между секциями — из экрана. При конфликте не гадать: описать расхождение и спросить.
2. **Никогда не считать совпадение названий доказательством совпадения вида.**
   - Одно семейство иконок (`Hugeicons`) ≠ та же самая иконка.
   - Одинаковое имя токена (`primary`, `border`, `ring`) ≠ одинаковый hex.
   - Одинаковое имя компонента ≠ тот же вариант/состояние.
3. **Запрещено работать по мелкому обзорному скриншоту секции.**

## Протокол работы

1. Прочитай `AGENTS.md`, `.agents/rules/design-gate.md`, `.agents/skills/frontend-implementation/SKILL.md`.
2. Определи точные `node_id` в файле `3CmMv8wYlyNz9qDDdOd2Ka` (для экрана **и** для каждого задействованного мастер-компонента).
3. Вызови `get_design_context` и полный `get_screenshot` (не превью всей секции) — сохрани эталонные PNG в `scratch/`.
4. Классифицируй правку ДО редактирования:
   - `shared component`
   - `screen composition`
   - `screen-local override`
5. **Структура ДО стилей** (жёсткий чек):
   - посчитай видимые кнопки и контролы (лишних быть не должно, недостающих — тоже);
   - проверь, какие контролы присутствуют, а какие отсутствуют (например, нет лишнего `Refresh`, нет лишних карточек);
   - проверь зоны left / middle / right и общий силуэт карточки/экрана;
   - проверь количество строк текста, перенос и отсутствие неоправданного `TextOverflow.Ellipsis`.
6. **Проверка иконок**:
   - сверь точное имя узла иконки в нужном состоянии/варианте Figma;
   - найди и визуально подтверди точный `R.drawable.ic_huge_*.xml` (viewport, stroke, форма);
   - если точного вектора нет — остановись и скажи об этом, не подставляй «похожий».
7. **Проверка токенов**:
   - сверь и имя, и конкретное значение в `Color.kt` / `Theme.kt` / `Type.kt` для **обеих** тем (`light` и `dark`).
   - Если в Figma и в коде значения расходятся — зафиксируй дрифт явно.
8. Только после пунктов 1–7 редактируй Compose-код.
9. Проверь на реальном эмуляторе (`emulator-5554`):
   - `./gradlew testDebugUnitTest lintDebug`
   - `./scripts/run-emulator-tests.sh`
   - сними скриншот каждого изменённого экрана и сравни **side-by-side** с сохранённым `get_screenshot` из Figma.

## Формат итогового ответа

При завершении любой Figma-задачи обязательно укажи:
- какие `node_id` использованы (экран + мастер-компоненты);
- тип правки (`shared component` / `screen composition` / `screen-local override`);
- подтверждение проверки: число контролов, точные `ic_huge_*`, токены `light`/`dark`, перенос строк;
- какие скриншоты с эмулятора реально сравнены с Figma (и какие экраны ещё не проверялись).
