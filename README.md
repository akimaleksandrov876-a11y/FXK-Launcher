# FXK Launcher

Android-лаунчер для **Minecraft: Java Edition** на базе PojavLauncher (`v3_openjdk`), переделанный под PC-лаунчер **FXK Visuals**.

- Package / applicationId: `com.fxk.launcher`
- ABI: `arm64-v8a`
- Только горизонтальная ориентация (`sensorLandscape`)
- PC-интерфейс FXK Visuals: тёмное «жидкое стекло», сайдбар (Главная / Моды / Ресурспаки / Шейдеры / Сборки / Скины), приветствие, карточка сборки с ползунком ОЗУ, нижняя панель с кнопкой «Играть»
- Одна версия: `1.21.4 Minecraft | FXK Visuals Fabric` (Fabric Loader 0.20.1, Minecraft 1.21.4, Java 21)
- 24 мода из PC-сборки (23 мода + встроенные FXK Sync и FXK Skins), конфиги, ресурспаки, шейдеры, `options.txt` и `servers.dat` встроены в APK; `FXKVisual-1.1.3.jar` (147 МБ) докачивается при первом нажатии «Играть» (а без интернета игра запускается и без него)
- Иконка приложения взята из PC-лаунчера
- Встроенные JRE 8 / 17 / 21 (arm64)

## Что по умолчанию

| Параметр | Значение |
|---|---|
| Сборка | `1.21.4 Minecraft | FXK Visuals Fabric` |
| Память | 6144 МБ (6 ГБ), меняется ползунком на главной |
| Разрешение | 100% |
| Аккаунт | офлайн-профиль `steve` (можно добавить Microsoft во всплывающем меню сверху) |
| Тема | FXK Purple (как в PC-версии) |
| Фон | FXK Hero (как в PC-версии) |
| Язык | системный (можно выбрать язык в настройках или по чипу языка сверху) |
| JVM | G1GC: `MaxGCPauseMillis=40`, `G1HeapRegionSize=8M`, `G1ReservePercent=20`, `ParallelGCThreads=4`, `ConcGCThreads=2`, `UseStringDeduplication`, `DisableExplicitGC` |
| Рендер | авто: LTW/ANGLE (`opengles3_ltw`) для 1.17+, иначе GL4ES (`opengles2`); Zink не выбирается автоматически |
| Управление | новый `default.json` (29 элементов); свои раскладки при обновлении не затрагиваются |
| Запуск без интернета | после первой загрузки игра запускается офлайн; без FXKVisual — тоже |

## Встроенная PC-сборка

При первом запуске лаунчер создаёт единственный профиль, офлайн-аккаунт `steve` (старый профиль `dmead` один раз мигрируется на `steve`, свои аккаунты не трогаются) и распаковывает в папку игры содержимое `assets/fxk/content`:

- 24 мода (Fabric API, Lithium, ModernFix, ImmediatelyFast, EntityCulling, FerriteCore, ViaFabricPlus, CustomSkinLoader, FXK Sync, FXK Skins и др.);
- `config/` (ModernFix, ImmediatelyFast, Lithium, BadOptimizations, More Culling и др.), `CustomSkinLoader/`, `fxkvisual/`;
- `resourcepacks/Realistic_Minecraft_Pack`, `shaderpacks/FXK-Potato-60FPS.zip` и `MakeUp-UltraFast-9.6.zip`;
- `options.txt`, `servers.dat`.

`FXKVisual-1.1.3.jar` (147 МБ) не входит в APK: он хранится в репозитории тремя частями в `app_pojavlauncher/fxkvisual-asset/`, CI собирает его задачей `assembleFxkVisual` и прикрепляет к релизу `fxk-latest` рядом с APK. При нажатии «Играть» лаунчер сам скачивает мод в `mods/FXKVisual-1.1.3.jar` с проверкой размера и SHA-256 (запасной вариант — через GitHub API релиза), показывает прогресс и запускает игру. Если интернета нет или загрузка не удалась, лаунчер не блокирует запуск: игра стартует без FXKVisual (появится уведомление), а скачанный файл сохраняется между запусками. После первой загрузки всех файлов игры запуск работает без интернета.

**FXK Sync (`fxksync-1.0.0.jar`)** — встроенный клиентский мод (Fabric 1.21.4, Java 21), который делает косметику и анимации FXKVisual видимыми другим пользователям FXK на том же сервере и добавляет значок FXK возле ника (в Tab-списке и над головой). Обмен идёт через публичные MQTT-брокеры по WebSocket (`wss://broker.emqx.io:8084/mqtt`, запасной `wss://broker.hivemq.com:8884/mqtt`), профили привязаны к адресу сервера и живут 30 секунд без обновления. Настройки — `config/fxksync.json` (вкл/выкл синхронизации, косметики, анимаций, значка, интервал сердцебиения, TTL, список брокеров). Мод не обязателен для запуска и не требует FXKVisual: без него хуки FXKVisual не применяются, значок FXK продолжает работать, а без интернета синхронизация молча отключается. Исходники мода — в `fxk-sync-mod/`. Синхронизируются крылья Black / Demon 3D / Angel 3D / Crystal / Fairy / Angel Pack / Demon Pack / Butterfly / Phoenix, классическая шляпа, рога, ушки, колпак Санты, плащи и анимации (танец, сесть, лечь, сальто). Процедурные крылья Ghoul/Dragon, питомцы и особые шляпы (Pumpkin Wizard, Spider, Undertaker, PePe, Happy) рисуются FXKVisual только для локального игрока и пока не передаются.

**FXK Skins (`fxkskins-1.0.0.jar`)** — собственная реализация скинов и косметики в стиле «cergif skins» (Fabric 1.21.4, Java 21), отдельный companion-мод, не требующий FXKVisual. **Как открыть меню:** клавиша **Правый Shift** (переназначается в настройках управления). Если установлен FXKVisual, **FXK Skins отображается модулем прямо в его ClickGUI** (категория «Рендер», ищется по «FXK Skins» / «Skins»): нажатие на карточку модуля открывает меню FXK Skins поверх ClickGUI, а `Esc`, «Готово» или ещё один Правый Shift возвращают в ClickGUI FXKVisual. Как запасной вариант **второй Правый Shift внутри ClickGUI** тоже открывает меню FXK Skins (если карточка модуля не появилась или версия FXKVisual изменилась). Без FXKVisual (или если клавиша FXKVisual переназначена) Правый Shift сразу открывает FXK Skins. Категории и пресеты (активный пресет хранится в `config/fxkskins.json`, `"none"` — выключено):
- **Талисманы** — переименованный предмет («Талисман Крушитель», «Талисман Каратель», «Раздор», «Тиран», «Ярость», «Вихрь», «Мрак», «Демон» или EN-аналоги) превращается в медальон-талисман; режим «Авто» подбирает рисунок по ключевому слову в названии (RU/EN).
- **Броня** — перекраска шлема, нагрудника, поножей и ботинок из алмаза, незерита, железа, золота, кольчуги, кожи и черепашьего панциря (7 палитр: рубин, лёд, золото, изумруд, пустота, неон, кровь).
- **Мечи** — все ванильные `*_sword` получают выбранный клинок (кровавый, ледяной, неоновый, золотой, пустотный) в руке, GUI, на земле и в рамке.
- **Оружие** — булава и трезубец (адское, ледяное, неоновое, золотое), включая рендер трезубца в руке.
- **Предметы** — темы-перекраски всех предметов (золото, лёд, кровь, пустота, неон, изумруд, радуга) и арт-пресеты для еды/ягод (яблоки, морковь, хорус, светящиеся ягоды) и обломков/ресурсов (древние обломки, незеритовый лом, слиток, звезда Незера).
- **Небо** — оттенок неба, облаков и тумана (FXK Неон, Аврора, Закат, Ад, Энд, Кровь, Океан); ночью приглушается, под водой/лавой туман остаётся ванильным.
- **Трава** — подмес оттенка к траве и листве во всех биомах.
- **Огонь** — экранный оверлей пламени (красный, синий, зелёный, фиолетовый, белый, радужный) с анимацией.
- **HUD** — свой прицел (крест, точка, круг, X, уголки), watermark, координаты и FPS; ванильный прицел заменяется.
- **Оптимизатор** — пресеты настроек графики (частицы, облака, тени сущностей, сглаживание биомов, дальность сущностей): сбалансированный, максимум FPS, ультра; опционально авто-применение при входе в мир.
- **Темы** — готовые наборы для всех категорий сразу (FXK Неон, Лёд, Ад, Пустота, Золото, сброс).
- **Студия скинов** — встроенный пиксельный редактор 16×16: палитра, кисть (ЛКМ) и ластик (ПКМ), имя скина и назначение (талисманы, мечи, оружие, предметы). Рисунок сохраняется в `config/fxkskins/custom/<имя>.png` и сразу применяется как `custom:<имя>`.

Миксины мода необязательные (`required: false`, `injectors.defaultRequire: 0`), все хуки обёрнуты в `try/catch`, поэтому мод не может заблокировать запуск игры. Карточка FXK Skins в ClickGUI добавляется необязательным миксином `FXKCardClickGuiScreenMixin` (цель `com.fxk.clickgui.FXKCardClickGuiScreen` указывается по имени, без compile-зависимости от закрытого FXKVisual; при изменении ClickGUI миксин просто пропускается и остаётся запасной Правый Shift). Исходники и процедурный генератор текстур (`tools/GenTextures.java`) — в `fxk-skins-mod/`.

## Возможности

- **Моды, ресурспаки, шейдеры, сборки** — в каждом разделе есть переключатель «Установленные / Modrinth»: поиск по каталогу Modrinth и установка в нужную папку (`mods/`, `resourcepacks/`, `shaderpacks/`, `modpacks/`). Для модов фильтр Fabric 1.21.4, обязательные зависимости подтягиваются автоматически, старая версия того же проекта заменяется. Модпаки `.mrpack` сохраняются в `modpacks/`, а их моды из `modrinth.index.json` скачиваются в `mods/`.
- **Скины** — установка своего скина из PNG (64×64, 64×32 и HD-кратные, проверяется формат PNG) или по нику с Ely.by. Скин сохраняется в `CustomSkinLoader/LocalSkin/skins/<ник>.png`, `LocalSkin` поднят первым в списке загрузки CustomSkinLoader, так что установленный скин всегда имеет приоритет. Можно удалить локальный скин.
- **Внешний вид** — «Настройки → Темы, фон и язык»: темы FXK Purple (PC), Neon Rose, Ocean Blue, Emerald, Sunset Orange, Graphite; фон FXK Hero (PC), Aurora, Nebula, Midnight и своё изображение (PNG/JPG) с затемнением; язык интерфейса как в PC-версии (системный, русский, английский и ещё 21 язык) — меняется и в настройках, и по чипу языка в верхней панели.
- **Telegram разработчика** — ссылка `t.me/MyLoveWonhee` кликабельна в верхней панели и в настройках.
- **Управление модами и контентом** — нажми на мод в разделе «Моды», чтобы включить/отключить его (файл переносится в `mods-disabled/`) или удалить пользовательский мод. Ресурспаки, шейдеры и модпаки удаляются по нажатию с подтверждением.
- **Докачка FXKVisual** — загрузка 147 МБ поддерживает HTTP Range: при обрыве связи следующая попытка продолжает с места остановки, а не начинает заново; SHA-256 проверяется по готовому файлу.
- **Диагностика и обновления** — в разделе «Сборки» можно посмотреть/отправить/скопировать последний crash-лог и проверить обновления лаунчера через релиз `fxk-latest`.

### Совместимость с Android

- Из сборки удалены конфликтующие и не подходящие для телефона моды: **async** (конфликтует с Moonrise/C2ME, нестабильный многопоточный тик сущностей), **c2me** (конфликты с FastQuit/Noisium/Structure Layout Optimizer, агрессивная многопоточная генерация чанков), **iris** (шейдеры слишком тяжёлые для мобильных GPU), **krypton** (конфликтует с ViaFabricPlus), **zakoopt** (PC-аддон к Sodium/ImmediatelyFast), **dynamic-fps**, **enhancedblockentities**, **cwb** (оконные хуки GLFW/JNA не работают на Android), а также **sodium**, **sodium-extra** и **reeses-sodium-options** (Sodium и связанные с ним моды убраны из сборки; More Culling оставлен с отключённым меню Sodium). При обновлении они автоматически удаляются из `mods/` и `mods-disabled/`.
- **FXKVisual** — основные функции и ClickGUI работают через GLES/LTW; JNA/GLFW-хуки на Android могут быть недоступны.
- Остальные 24 мода (включая FXK Sync и FXK Skins) и FXKVisual работают через стандартный Fabric Loader 0.20.1 на Java 21.

## Структура

- `app_pojavlauncher/build.gradle` — `applicationId com.fxk.launcher`, версия `FXK-1.0-...`, задача `assembleFxkVisual` (сборка `FXKVisual-1.1.3.jar` из частей в `build/fxkvisual/`), подпись `fxkRelease`.
- `app_pojavlauncher/src/main/java/net/kdt/pojavlaunch/fxk/`:
  - `FxkContent.java` — bootstrap единственного профиля/аккаунта `steve`, распаковка встроенной сборки, загрузчик `FXKVisual`, совместимость модов, данные для разделов UI.
  - `FxkModInstaller.java` — каталог Modrinth (поиск, версии, установка модов/ресурспаков/шейдеров/модпаков, зависимости).
  - `FxkSkins.java` — установка скинов из PNG и с Ely.by, настройка CustomSkinLoader LocalSkin.
  - `FxkThemeManager.java` — темы, фоны, своё фоновое изображение.
  - `FxkLocaleManager.java` — выбор языка лаунчера.
  - `FxkOptimization.java` — PC-пресет, G1GC-флаги, выбор рендера.
- `fragments/MainMenuFragment.java`, `res/layout*/fragment_launcher.xml`, `res/layout*/activity_pojav_launcher.xml` — PC-интерфейс.
- `prefs/screens/LauncherPreferenceAppearanceFragment.java`, `res/xml/pref_appearance.xml` — экран тем, фона и языка.
- `res/values/fxk_strings.xml` (английский по умолчанию), `res/values-ru/fxk_strings.xml` (русский), `res/values/fxk_arrays.xml`, `res/values-ru/fxk_arrays.xml`, `res/values/colors.xml`, `res/drawable/fxk_*`, `res/drawable/ic_fxk_*`.
- `assets/fxk/content/` — PC-сборка; `assets/fxk/fabric-profile.json` — профиль Fabric Loader 0.20.1 для 1.21.4.
- `fxk-sync-mod/` — исходники встроенного мода FXK Sync (`fxksync-1.0.0.jar` в `assets/fxk/content/mods/`); сборка: `gradle build` на JDK 21 (Fabric Loom 1.10.5).
- `fxk-skins-mod/` — исходники встроенного мода FXK Skins (`fxkskins-1.0.0.jar` в `assets/fxk/content/mods/`), текстуры в `src/main/resources/assets/fxkskins/textures/` и генератор `tools/GenTextures.java`; сборка: `gradle build` на JDK 21 (Fabric Loom 1.10.5).
- `.github/workflows/build.yml` — сборка `FXKVisual-1.1.3.jar` и APK, подпись и публикация обоих файлов в релиз `fxk-latest`.

## Сборка через GitHub Actions

1. Закоммить изменения и отправь в репозиторий `main`.
2. Открой **Actions → Build FXK Launcher APK → Run workflow** (или дождись сборки после push).
3. Готовые файлы появятся в **Releases → fxk-latest**: `FXK-Launcher-release.apk` и `FXKVisual-1.1.3.jar` (рядом лежат `.sha256`).

### Подпись (необязательно)

Без секретов workflow генерирует временный keystore. Чтобы обновления ставились поверх старой версии, добавь в **Settings → Secrets and variables → Actions**:

- `FXK_KEYSTORE_BASE64` — `fxk-release.jks` в base64 (`base64 -w0 fxk-release.jks`);
- `FXK_KEYSTORE_PASSWORD` — пароль хранилища;
- `FXK_KEY_ALIAS` — алиас ключа;
- `FXK_KEY_PASSWORD` — пароль ключа.
