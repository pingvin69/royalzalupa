# RoyaleSight для Android (Нативный оверлей поверх Clash Royale)

Нативное Android-приложение (Kotlin + Jetpack Compose) с системным оверлеем поверх других окон (`SYSTEM_ALERT_WINDOW`), автоматическим захватом экрана (`MediaProjection`) и определением начала боя и колоды соперника через Gemini Vision (`gemini-4-hydrogen`).

## Способ 1: Сборка APK в Android Studio (на ПК)

1. Откройте папку проекта в **Android Studio (Ladybug или новее)**.
2. В файле `local.properties` в корне проекта добавьте строку с вашим ключом Gemini:
   ```properties
   GEMINI_API_KEY=ваш_ключ_gemini
   ```
3. Нажмите **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. Перенесите `app/build/outputs/apk/debug/app-debug.apk` на Android-смартфон и установите.

## Способ 2: Облачная сборка APK без Android Studio (через GitHub Actions)

1. Загрузите файлы из архива в новый репозиторий на GitHub.
2. В настройках репозитория (**Settings → Secrets and variables → Actions**) добавьте секрет `GEMINI_API_KEY`.
3. Перейдите во вкладку **Actions → Build RoyaleSight Android APK → Run workflow**.
4. Скачайте готовый файл `RoyaleSight-debug-apk` и установите на телефон.

## Первый запуск на телефоне

1. Выдайте разрешение **«Поверх других приложений»**.
2. Нажмите **«Запустить оверлей поверх Clash Royale»** и подтвердите системный запрос на захват экрана.
3. Откройте **Clash Royale** — поверх экрана появится компактная перетаскиваемая панель RoyaleSight. При начале боя она автоматически очистится, распознает карты соперника и предскажет всю колоду из 8 карт.
