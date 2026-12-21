# FXK Sync (`fxksync`)

Клиентский Fabric-мод для Minecraft 1.21.4, который делает косметику и анимации **FXKVisual** видимыми другим пользователям FXK на том же сервере и добавляет **значок FXK** возле ника (в Tab-списке и над головой).

Готовый jar лежит в лаунчере: `app_pojavlauncher/src/main/assets/fxk/content/mods/fxksync-1.0.0.jar`.

## Что синхронизируется

- Косметика из `CosmeticsFeatureRenderer`: крылья Black / Demon 3D / Angel 3D / Crystal / Fairy / Angel Pack / Demon Pack / Butterfly / Phoenix, классическая шляпа, Demon Horns, Bunny Ears, Santa Hat, плащи (`anime1`, `logo`, `anime2`), масштаб крыльев, скорость/амплитуда взмаха, физика плаща.
- Анимации игрока из `PlayerAnimationModule`: танец, сесть, лечь, сальто + скорость.
- Значок FXK возле ника у всех игроков из активного ростера FXK на этом сервере (и у себя).

Не синхронизируются (FXKVisual рисует их только для локального игрока через `mc.player`): процедурные крылья Ghoul/Dragon, питомцы и особые шляпы (Pumpkin Wizard, Spider, Undertaker, PePe, Happy).

## Как работает

- Транспорт: минимальный MQTT 3.1.1 поверх WebSocket (`java.net.http.WebSocket`, подпротокол `mqtt`), без сторонних библиотек. По умолчанию `wss://broker.emqx.io:8084/mqtt`, запасной — `wss://broker.hivemq.com:8884/mqtt`.
- Топик: `fxksync/v1/<sha256(адрес сервера)[:24]>/<uuid без дефисов>`. Адрес сервера берётся из `ServerInfo.address` (без `:25565`, в нижнем регистре), поэтому все игроки на одном сервере попадают в один топик. В одиночной игре синхронизация не работает.
- Профиль — JSON с `v`, `uuid`, `name`, `ts`, `cos`, `anim`; публикуется retained-сообщением каждые 8 секунд и очищается при выходе. Записи без обновления дольше 30 секунд удаляются. Новый игрок получает retained-профили при подписке (если брокер их отдаёт) и живые обновления в течение ~8 секунд.
- Рендер: пока FXKVisual рисует чужого игрока, ThreadLocal-контекст подменяет `CosmeticsModule.config()` на конфиг этого игрока и значения `mode()`/`speed()` для анимаций. Для локального игрока конфиг не меняется.
- Мод не обязателен для запуска: без FXKVisual (или без интернета) он не мешает игре. Зависимость от FXKVisual мягкая (`suggests`), хуки к FXKVisual подключаются только при `isModLoaded("fxkvisual")` через `FxkMixinPlugin` и `fxksync.fxk.mixins.json` (`required: false`).

## Настройки

Файл `config/fxksync.json` создаётся при первом запуске:

```json
{
  "enabled": true,
  "syncCosmetics": true,
  "syncAnimations": true,
  "showBadge": true,
  "heartbeatSeconds": 8,
  "ttlSeconds": 30,
  "brokers": [
    "wss://broker.emqx.io:8084/mqtt",
    "wss://broker.hivemq.com:8884/mqtt"
  ]
}
```

`heartbeatSeconds` ограничивается 3..20, `ttlSeconds` — не меньше `2 * heartbeatSeconds` и не больше 120.

## Сборка

Нужны JDK 21 и Gradle 8.x (проект проверен на Gradle 8.13, Fabric Loom 1.10.5):

```bash
gradle build
# результат: build/libs/fxksync-1.0.0.jar
```

`libs/FXKVisual-compile.jar` — маленький compile-only стаб с классами FXKVisual (`CosmeticsModule`, `PlayerAnimationModule`, `CosmeticsConfig`, `CosmeticsFeatureRenderer`, `Module`, ...), нужный только для компиляции; в готовый мод он не попадает (FXKVisual не является обязательной зависимостью).

## Структура

- `com.fxk.sync` — ядро без ссылок на FXKVisual: `SyncConfig`, `MqttClient`, `SyncManager`, `BadgeRenderer`, `FxkSyncClient`, `FxkMixinPlugin`; `com.fxk.sync.mixin` — миксины ванильных `EntityRenderer` и `PlayerListHud` (значок FXK).
- `com.fxk.sync.fxk` — мост к FXKVisual: `RemoteProfile`, `RemoteRenderContext`, `FxkBridge`; `com.fxk.sync.fxk.mixin` — миксины `CosmeticsModule`, `CosmeticsFeatureRenderer`, `PlayerAnimationModule` (подключаются только при установленном FXKVisual).
- `assets/fxksync/font/logo.json` + `assets/fxksync/textures/font/logo.png` — растровый глиф значка FXK (U+E000).
