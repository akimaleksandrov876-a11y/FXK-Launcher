# FXK Launcher

Android-лаунчер для **Minecraft: Java Edition** на базе PojavLauncher (`v3_openjdk`), переделанный под PC-лаунчер **FXK Visuals**.

- Package / applicationId: `com.fxk.launcher`
- ABI: `arm64-v8a`
- Только горизонтальная ориентация (`sensorLandscape`)
- PC-интерфейс FXK Visuals: тёмное «жидкое стекло», сайдбар (Главная / Моды / Ресурспаки / Шейдеры / Сборки / Скины), приветствие, карточка сборки с ползунком ОЗУ, нижняя панель с кнопкой «Играть»
- Одна версия: `1.21.4 Minecraft | FXK Visuals Fabric` (Fabric Loader 0.20.1, Minecraft 1.21.4, Java 21)
- Все 34 мода из PC-сборки, конфиги, ресурспаки, шейдеры, `options.txt` и `servers.dat` встроены в APK
- Иконка приложения взята из PC-лаунчера
- Встроенные JRE 8 / 17 / 21 (arm64)

## Что по умолчанию

| Параметр | Значение |
|---|---|
| Сборка | `1.21.4 Minecraft | FXK Visuals Fabric` |
| Память | 6144 МБ (6 ГБ), меняется ползунком на главной |
| Разрешение | 100% |
| Аккаунт | офлайн-профиль `dmead` (можно добавить Microsoft во всплывающем меню сверху) |
| JVM | G1GC: `MaxGCPauseMillis=40`, `G1HeapRegionSize=8M`, `G1ReservePercent=20`, `ParallelGCThreads=4`, `ConcGCThreads=2`, `UseStringDeduplication`, `DisableExplicitGC` |
| Рендер | авто: LTW/ANGLE (`opengles3_ltw`) для 1.17+, иначе GL4ES (`opengles2`); Zink не выбирается автоматически |

## Встроенная PC-сборка

При первом запуске лаунчер создаёт единственный профиль, офлайн-аккаунт `dmead` и распаковывает в папку игры содержимое `assets/fxk/content`:

- 33 мода + `FXKVisual-1.1.3.jar` (всего 34);
- `config/` (Sodium, Iris, ModernFix, cwb, zakoopt и др.), `CustomSkinLoader/`, `fxkvisual/`;
- `resourcepacks/Realistic_Minecraft_Pack`, `shaderpacks/FXK-Potato-60FPS.zip` и `MakeUp-UltraFast-9.6.zip`;
- `options.txt`, `servers.dat`.

`FXKVisual-1.1.3.jar` (147 МБ) хранится в репозитории тремя частями в `app_pojavlauncher/fxkvisual-asset/` и автоматически собирается Gradle-задачей `assembleFxkVisual` перед сборкой APK.

### Совместимость с Android

- **cwb (Cubes Without Borders)** — меняет оконные границы рабочего стола через GLFW/JNA, которых нет на Android. Мод остаётся установленным, но переносится в `mods-disabled` (счётчик «34 из 34» сохраняется), чтобы не вызывать падений.
- **FXKVisual** — основные функции и ClickGUI работают через GLES/LTW; JNA/GLFW-хуки на Android могут быть недоступны.
- Остальные 33 мода (Fabric API, Sodium, Lithium, Iris, ModernFix, C2ME, Krypton, ViaFabricPlus и др.) работают через стандартный Fabric Loader 0.20.1 на Java 21.

## Структура

- `app_pojavlauncher/build.gradle` — `applicationId com.fxk.launcher`, версия `FXK-1.0-...`, сборка `FXKVisual` из частей, подпись `fxkRelease`.
- `app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/fxk/`:
  - `FxkContent.java` — bootstrap единственного профиля/аккаунта, распаковка встроенной сборки, совместимость модов, данные для разделов UI.
  - `FxkOptimization.java` — PC-пресет, G1GC-флаги, выбор рендера.
  - `FxkModInstaller.java` — legacy-установщик Modrinth (больше не используется главным меню).
- `fragments/MainMenuFragment.java`, `res/layout*/fragment_launcher.xml`, `res/layout*/activity_pojav_launcher.xml` — PC-интерфейс.
- `res/values/fxk_strings.xml`, `res/values/colors.xml`, `res/drawable/fxk_*`, `res/drawable/ic_fxk_*` — строки, тема и графика FXK Visuals.
- `assets/fxk/content/` — PC-сборка; `assets/fxk/fabric-profile.json` — профиль Fabric Loader 0.20.1 для 1.21.4.
- `.github/workflows/build.yml` — сборка, подпись и публикация APK в релиз `fxk-latest`.

## Сборка через GitHub Actions

1. Закоммить изменения и отправь в репозиторий `main`.
2. Открой **Actions → Build FXK Launcher APK → Run workflow** (или дождись сборки после push).
3. Готовый APK появится в **Releases → fxk-latest → FXK-Launcher-release.apk**.

### Подпись (необязательно)

Без секретов workflow генерирует временный keystore. Чтобы обновления ставились поверх старой версии, добавь в **Settings → Secrets and variables → Actions**:

- `FXK_KEYSTORE_BASE64` — `fxk-release.jks` в base64 (`base64 -w0 fxk-release.jks`);
- `FXK_KEYSTORE_PASSWORD` — пароль хранилища;
- `FXK_KEY_ALIAS` — алиас ключа;
- `FXK_KEY_PASSWORD` — пароль ключа.
