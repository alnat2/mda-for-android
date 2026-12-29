# Подпись Android APK (Release Signing)

## Политика подписи

- **`debug` (`com.mda.app.test`)** — подписывается встроенным `app/debug.keystore`. Используется для разработки и тестов.
- **`release` (`com.mda.app`)** — подписывается **только приватным production keystore**, хранящимся вне Git. Задача `validateReleaseSigning` проверяет наличие всех 4 параметров и отклоняет `app/debug.keystore` (даже если скопировать его по другому пути).

## 1. Создание нового keystore

Выполните на своём Mac (пароль придумайте и сразу сохраните в менеджере паролей):

```bash
mkdir -p ~/.android/keystores
chmod 700 ~/.android/keystores

keytool -genkeypair -v \
  -keystore ~/.android/keystores/mda-release.jks \
  -storetype PKCS12 \
  -alias mda-release \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000
```

Сохраните в менеджере паролей:
- файл `mda-release.jks` (вложением или в зашифрованном бэкапе),
- `MDA_RELEASE_STORE_PASSWORD`,
- `MDA_RELEASE_KEY_ALIAS` (`mda-release`),
- `MDA_RELEASE_KEY_PASSWORD` (для PKCS12 обычно совпадает с паролем хранилища).

## 2. GitHub Secrets

Откройте `https://github.com/alnat2/mda-for-android/settings/secrets/actions` и добавьте 4 секрета:

| Имя секрета | Значение |
|---|---|
| `MDA_RELEASE_KEYSTORE_BASE64` | Base64 файла `.jks` одной строкой |
| `MDA_RELEASE_STORE_PASSWORD` | Пароль keystore |
| `MDA_RELEASE_KEY_ALIAS` | Alias ключа (например, `mda-release`) |
| `MDA_RELEASE_KEY_PASSWORD` | Пароль ключа |

Скопировать `MDA_RELEASE_KEYSTORE_BASE64` в буфер обмена (не выводя в терминал):

```bash
base64 -i ~/.android/keystores/mda-release.jks | tr -d '\n' | pbcopy
```

## 3. Локальная release-сборка (опционально)

Добавьте в git-ignored `local.properties` в корне проекта (или экспортируйте переменные окружения):

```properties
MDA_RELEASE_STORE_FILE=/Users/<user>/.android/keystores/mda-release.jks
MDA_RELEASE_STORE_PASSWORD=<store-password>
MDA_RELEASE_KEY_ALIAS=mda-release
MDA_RELEASE_KEY_PASSWORD=<key-password>
```

Сборка:

```bash
./gradlew :app:assembleRelease
```

Результат: `app/build/outputs/apk/release/app-release.apk`.

## 4. Автоматическая сборка и релизы в GitHub Actions

- **PR (`ci.yml`)**: unit-тесты, `lintDebug`, сборка debug и компиляция `androidTest`.
- **Push в `main` (`build-release.yml`)**: unit-тесты, `lintDebug` + `lintRelease`, подписанный `app-release.apk`, проверка сертификата и `package: name='com.mda.app'`, артефакт `mda-release-apk`.
- **Push тега `v*` (`release.yml`)**: те же проверки + публикация GitHub Release с файлом `mda-<tag>.apk`.
