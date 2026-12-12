# Ducato Launcher (Android / Kotlin + Jetpack Compose + Three.js)

Готовый Android-лаунчер для Fiat Ducato 2015 L4H2.

## Сборка APK через GitHub Actions
1. Загрузите все файлы из этого архива в корень репозитория GitHub (ветка `main`).
2. Откройте вкладку **Actions -> Build Ducato Launcher APK** — workflow автоматически скачает `three.min.js`, настроит Gradle 8.9 и соберёт `app-debug.apk`.
3. Скачайте готовый APK из раздела **Artifacts -> DucatoLauncher-debug-apk** (или создайте git-тег `v1.0.0` для публикации в **Releases** и работы OTA-обновлений прямо из настроек лаунчера).
