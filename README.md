# FXK Launcher

Кастомный Android-лаунчер для **Minecraft: Java Edition** на базе PojavLauncher (`v3_openjdk`), собранный под **Realme C35** (Unisoc Tiger T616, Mali-G57 MP1, 4 ГБ ОЗУ).

- Package / applicationId: `com.fxk.launcher`
- ABI: `arm64-v8a`
- Тёмный «liquid glass» интерфейс с фиолетово-розовыми акцентами
- Встроенные JRE 8 / 17 / 21 (arm64)
- APK собирается и подписывается автоматически в GitHub Actions

## Что уже настроено

| Параметр | Значение по умолчанию |
|---|---|
| Пресет | Realme C35 (Макс. FPS) |
| Внутреннее разрешение | 65% |
| Память | 1536 МБ (безопасно для 4 ГБ ОЗУ) |
| JVM | G1GC: `MaxGCPauseMillis=40`, `G1HeapRegionSize=8M`, `G1ReservePercent=20`, `ParallelGCThreads=4`, `ConcGCThreads=2`, `UseStringDeduplication`, `DisableExplicitGC` |
| Рендер | Авто: GL4ES (`opengles2`) для старых версий, LTW/ANGLE (`opengles3_ltw`) для 1.17+ при поддержке; Zink не выбирается автоматически |
| Графика | Быстрая графика, 6 чанков, 5 чанков симуляции, без облаков/теней/сглаживания, частицы «минимум», 60 FPS |

Графика применяется к новым сборкам (пустой `options.txt`) и по кнопке **«Оптимизация и моды» → «Пресет Realme C35»**. Уже существующие настройки игрока при запуске не перезаписываются.

### Моды оптимизации

Кнопка **«Оптимизация и моды» → «Установить моды»** скачивает с Modrinth последние совместимые версии в папку `mods` выбранной сборки:

- **Fabric / Quilt:** Sodium, Lithium, FerriteCore, EntityCulling, ImmediatelyFast
- **Forge / NeoForge:** Embeddium, Radium, FerriteCore, EntityCulling, ImmediatelyFast

Сборка должна быть с модлоадером (создаётся через карандаш рядом с выбором версии). Уже установленные моды повторно не скачиваются; старые версии заменяются по манифесту `.fxk-mods.txt`.

## Структура изменений

- `app_pojavlauncher/build.gradle` — `applicationId com.fxk.launcher`, версия `FXK-1.0-...`, подпись `fxkRelease` из переменных окружения, только `arm64-v8a`.
- `app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/fxk/` — логика FXK:
  - `FxkOptimization.java` — пресет Realme C35, G1GC-флаги, выбор рендера по версии, лёгкие настройки графики.
  - `FxkModInstaller.java` — асинхронная установка модов с Modrinth.
- `fragments/MainMenuFragment.java`, `com/kdt/mcgui/mcVersionSpinner.java` — новый главный экран (Play, выбор версии, оптимизация, сводка профиля).
- `MainActivity.java`, `Tools.java`, `utils/JREUtils.java`, `prefs/LauncherPreferences.java` — авто-рендер при запуске, G1GC-фолбэк, дефолты памяти/разрешения, применение графики к новым сборкам.
- `prefs/screens/LauncherPreferenceVideoFragment.java`, `res/xml/pref_video.xml` — переключатель авто-рендера и пункт пресета Realme C35.
- `res/` — новые иконка, фон, «стеклянные» карточки и кнопки, русские строки (`values/fxk_strings.xml`), переработанные layout'ы главного экрана.
- `assets/options.txt` — облегчённые настройки графики для новых установок.
- `.github/workflows/build.yml` — сборка, подпись, артефакт и публикация релиза.

## Сборка через GitHub Actions (без Android Studio)

1. Создайте на GitHub пустой репозиторий (можно приватный).
2. Загрузите в него папку `FXK-Launcher` (из корня проекта):

   ```bash
   cd FXK-Launcher
   git init
   git add .
   git commit -m "FXK Launcher"
   git branch -M main
   git remote add origin https://github.com/ВАШ_ЛОГИН/ИМЯ_РЕПОЗИТОРИЯ.git
   git push -u origin main
   ```

3. Откройте репозиторий на GitHub → вкладка **Actions** → **Build FXK Launcher APK** → **Run workflow** (или просто дождитесь сборки после push).
4. Через 10–20 минут готовый файл появится:
   - в **Releases** → релиз **FXK Launcher — latest APK** → `FXK-Launcher-release.apk`;
   - либо в **Actions** → последний запуск → **Artifacts** → `FXK-Launcher-release` (zip с APK и SHA-256).

### Постоянная подпись (необязательно)

Без секретов workflow генерирует новый ключ при каждой сборке, и для обновления APK придётся удалять старую версию. Чтобы обновления ставились поверх:

1. Создайте keystore (один раз, на любом ПК с Java):
   ```bash
   keytool -genkeypair -keystore fxk-release.jks -alias fxk -keyalg RSA -keysize 2048 -validity 10000 -storepass fxklauncher -keypass fxklauncher -dname "CN=FXK Launcher, O=FXK, C=RU"
   ```
2. Добавьте в GitHub → **Settings → Secrets and variables → Actions**:
   - `FXK_KEYSTORE_BASE64` — содержимое `fxk-release.jks` в base64 (`base64 -w0 fxk-release.jks`);
   - `FXK_KEYSTORE_PASSWORD` — `fxklauncher`;
   - `FXK_KEY_ALIAS` — `fxk`;
   - `FXK_KEY_PASSWORD` — `fxklauncher`.

## Установка на телефон

1. Откройте ссылку на релиз/артефакт прямо в браузере Realme C35.
2. Скачайте `FXK-Launcher-release.apk`.
3. Откройте файл, разрешите установку из неизвестных источников и нажмите **Установить**.

## Локальная сборка (если есть JDK 21 и Android SDK)

```bash
bash scripts/languagelist_updater.sh
./gradlew :jre_lwjgl3glfw:build
./gradlew :app_pojavlauncher:assembleRelease
```

APK появится в `app_pojavlauncher/build/outputs/apk/release/`. Для подписи задайте переменные окружения `FXK_KEYSTORE_PATH`, `FXK_KEYSTORE_PASSWORD`, `FXK_KEY_ALIAS`, `FXK_KEY_PASSWORD`.

## Лицензия

Проект основан на [PojavLauncher](https://github.com/PojavLauncherTeam/PojavLauncher) и распространяется под **GNU LGPLv3** (см. `LICENSE`). Исходный код производной работы должен оставаться доступным под той же лицензией.
