# ⚙️ HearthWard (`v1.0`) — Техническая реализация

[← Руководство игрока](hearth-ward.md) · [← Общее описание](../../README.md) · [Техническая документация сервера →](../technical.md)

Внутренняя архитектура плагина **HearthWard** (`plugins-src/HearthWard/`, **Paper 26.4.1 / Java 25**, без внешних runtime-зависимостей).

---

## 1. Структура проекта и классы

| Пакет / файл | Назначение |
|---|---|
| [pom.xml](../../plugins-src/HearthWard/pom.xml) | Maven-сборка (`groupId=com.server`, `artifactId=HearthWard`, `version=1.0`, `java.version=25`, `paper-api [26.4.1,26.5)`, `junit-jupiter 5.11.4`) |
| [plugin.yml](../../plugins-src/HearthWard/src/main/resources/plugin.yml) | Описание плагина, команды `/ward` (`hearthward`, `hw`) и прав `hearthward.cast` / `hearthward.bypass` |
| [config.yml](../../plugins-src/HearthWard/src/main/resources/config.yml) | Лимиты сканера, число оберегов на игрока, таймаут подтверждения и `superadmin-name` |
| [HearthWardPlugin.java](../../plugins-src/HearthWard/src/main/java/com/server/hearthward/HearthWardPlugin.java) | Точка входа: загрузка конфига, инициализация `WardRegistry`, регистрация `ProtectionListener` и `/ward`, остановка задач частиц в `onDisable()` |
| [BlockPos.java](../../plugins-src/HearthWard/src/main/java/com/server/hearthward/model/BlockPos.java) | Неизменяемая координата `record BlockPos(int x, int y, int z)` |
| [VoxelGrid.java](../../plugins-src/HearthWard/src/main/java/com/server/hearthward/model/VoxelGrid.java) | Абстракция мира для офлайн-тестирования (`CellKind`: `INTERIOR`, `BOUNDARY`, `PORTAL`, `isNaturalTerrain`) |
| [Ward.java](../../plugins-src/HearthWard/src/main/java/com/server/hearthward/model/Ward.java) | Модель защищённого строения: `AABB` + `BitSet`, права (`canAccess`/`canManage`), `overlaps`, сэмплинг контура `outlineSample` |
| [EnclosureScanner.java](../../plugins-src/HearthWard/src/main/java/com/server/hearthward/scanner/EnclosureScanner.java) | Многокомнатный 3D-BFS сканер замкнутого строения с крышей |
| [BukkitVoxelGrid.java](../../plugins-src/HearthWard/src/main/java/com/server/hearthward/scanner/BukkitVoxelGrid.java) | Реализация `VoxelGrid` поверх `org.bukkit.World` |
| [WardRegistry.java](../../plugins-src/HearthWard/src/main/java/com/server/hearthward/storage/WardRegistry.java) | GZIP-хранилище `wards/<id>.ward` (атомарная запись) + пространственный индекс по чанкам |
| [ProtectionListener.java](../../plugins-src/HearthWard/src/main/java/com/server/hearthward/listener/ProtectionListener.java) | Все обработчики защиты блоков, хранилищ, воронок и сущностей |
| [WardCommand.java](../../plugins-src/HearthWard/src/main/java/com/server/hearthward/command/WardCommand.java) | Команды `/ward`, tab-complete, подтверждение с 60-секундным TTL и визуализатор частиц |
| [EnclosureScannerTest.java](../../plugins-src/HearthWard/src/test/java/com/server/hearthward/EnclosureScannerTest.java) | 8 офлайн-тестов сканера на `MemoryVoxelGrid` |
| [WardRegistryTest.java](../../plugins-src/HearthWard/src/test/java/com/server/hearthward/WardRegistryTest.java) | 2 теста сериализации, индексации по чанкам, пересечений и матрицы прав |

---

## 2. Классификация блоков (`BukkitVoxelGrid`)

| `CellKind` | Материалы | Зачем так |
|---|---|---|
| `PORTAL` | `Tag.DOORS`, `Tag.TRAPDOORS`, `Tag.FENCE_GATES` | Отделяют комнаты друг от друга и от улицы; сканер проверяет пространство за дверью |
| `INTERIOR` | Воздух, жидкости и не-сплошные блоки; внутренняя мебель/декор (`CHEST`, `TRAPPED_CHEST`, `BARREL`, `ENDER_CHEST`, `CRAFTING_TABLE`, `FURNACE`, `BLAST_FURNACE`, `SMOKER`, `ANVIL*`, `ENCHANTING_TABLE`, `GRINDSTONE`, `LOOM`, `CARTOGRAPHY_TABLE`, `SMITHING_TABLE`, `STONECUTTER`, `*CAULDRON`, `JUKEBOX`, `BEACON`, `HOPPER`, `DISPENSER`, `DROPPER`, `BREWING_STAND`, `DECORATED_POT`, `LECTERN`, `COMPOSTER`, `CONDUIT`, `DRAGON_EGG`, `END_ROD`, `LANTERN*`, `*TORCH`, `LADDER`, `SCAFFOLDING`, `LEVER`, `CAKE`, `BELL`, `Tag.BEDS`, `Tag.WOOL_CARPETS`, `Tag.SIGNS`, `Tag.BANNERS`, `Tag.BUTTONS`, `Tag.PRESSURE_PLATES`, `Tag.CANDLES`, `Tag.FLOWER_POTS`, `Tag.CAMPFIRES`, `Tag.SHULKER_BOXES`, `IRON_CHAIN`/`CHAIN`, `CHISELED_BOOKSHELF`, `*_SHELF`, `CRAFTER`) | Позволяет BFS обтекать сундуки и мебель, чтобы дотянуться до стен за ними, и автоматически включает всю обстановку внутрь защищённой маски |
| `BOUNDARY` | Прочие `m.isSolid()` и явно добавленные `*_GLASS`, `*_GLASS_PANE`, `IRON_BARS`, `Tag.STAIRS`, `Tag.SLABS`, `Tag.WALLS`, `Tag.FENCES` | Стены, полы, потолки, окна, ограды и ступенчатые крыши |

`isNaturalTerrain(...)` исключает из расширения крыши (и из проверки рукотворности) природные породы: `GRASS_BLOCK`, `DIRT`, `COARSE_DIRT`, `ROOTED_DIRT`, `PODZOL`, `MYCELIUM`, `SAND`, `RED_SAND`, `GRAVEL`, `STONE`, `DEEPSLATE`, `BEDROCK`, `GRANITE`, `DIORITE`, `ANDESITE`, `TUFF`, `WATER`, `LAVA`, `SNOW`, `SNOW_BLOCK`, `ICE`, `PACKED_ICE`, `BLUE_ICE`, `NETHERRACK`, `END_STONE`, `Tag.LEAVES`.

---

## 3. Алгоритм сканирования (`EnclosureScanner`)

1. **Стартовая точка:** берётся `(startX, startY, startZ)`; если там не `INTERIOR` (например, игрок стоит на ковре/ступени/плите), проверяется `startY + 1`. Если и она занята — ошибка `NOT_INSIDE`.
2. **Обход первой комнаты (`floodRoom`):** 6-связный BFS по `INTERIOR`-клеткам с одновременным сбором всех соседних `PORTAL`-клеток:
   - Для каждой внутренней клетки вызывается `hasRoofAbove(x, y, z)`: проверяет `yy = y + 1 .. min(maxY, y + maxRoofScanUp)`; успех при первом `BOUNDARY` или `PORTAL`, иначе `SKY_LEAK` с `leakPos = (x, y, z)` (подсвечивается частицами `FLAME`).
   - Контролируются лимиты `maxInteriorBlocks` и габаритов `maxSpanXZ` / `maxSpanY` (при превышении — `TOO_LARGE`, что также ловит выход на улицу).
   - Первая комната обязана пройти проверку целиком.
3. **Многокомнатное расширение через порталы:** для каждого найденного `PORTAL` проверяются его 6-соседи (`INTERIOR`), ещё не входящие в `allInterior`. Запускается пробный `floodRoom` с учётом уже накопленного объёма и габаритов:
   - если соседняя комната замкнута под крышей и укладывается в лимиты → она сливается в `allInterior`, `roomCount++`, её порталы ставятся в очередь;
   - если за порталом открытое небо или выход за лимит → пробный обход отбрасывается, а портал остаётся внешней дверью.
4. **Проверка минимального размера и рукотворности:** минимум `4` клетки в `allInterior` (`TOO_SMALL`) и хотя бы `1` не-природный блок в оболочке (`NO_MANMADE_SHELL`).
5. **Захват оболочки:**
   - в `protectedSet` добавляются все клетки `allInterior`;
   - добавляются все 26-соседи каждой внутренней клетки, имеющие тип `BOUNDARY` или `PORTAL` (стены, углы, пол, потолок, окна, двери);
   - для каждого `PORTAL` дополнительно захватываются вторая вертикальная половина двери (`y ± 1`, если `PORTAL`) и опорный блок под ней (`y - 1`, если `BOUNDARY`);
   - **проход расширения крыши (`roofExtensionLayers`):** от каждого рукотворного `BOUNDARY`-блока оболочки идёт шаг вверх `1..roofExtensionLayers`, добавляя примыкающие рукотворные `BOUNDARY`-блоки (коньки, скаты, толстые карнизы), не залезая в природный грунт.
6. **Упаковка в `AABB` + `BitSet`:** вычисляется минимальный `AABB`, индекс бита задаётся формулой:
   ```text
   index = ((y - minY) * sizeZ + (z - minZ)) * sizeX + (x - minX)
   ```
7. **Визуализация контура (`Ward.outlineSample`):** отбираются граничные воксели (у которых хотя бы один из 6 соседей не входит в `BitSet`), равномерно прореживаются до `150` точек (`MAX_OUTLINE_POINTS`) и рисуются каждые `10` тиков в `WardCommand.showPoints(...)` — без заметной нагрузки на Raspberry Pi 4.

---

## 4. Хранение данных и пространственный индекс (`WardRegistry`)

Каждый оберег хранится в отдельном сжатом файле `plugins/HearthWard/wards/<id>.ward` (GZIP поверх `DataOutputStream`, атомарная замена `<id>.ward.tmp` → `<id>.ward` через `ATOMIC_MOVE` с fallback на `REPLACE_EXISTING`).

| Поле (в порядке записи) | Тип | Описание |
|---|---|---|
| `magic` | `UTF` | `"HWRD"` |
| `version` | `int` | `1` |
| `id` | `UTF` | Уникальный ID (`<owner>_<n>`) |
| `name` | `UTF` | Отображаемое имя |
| `ownerUuid` | `long × 2` | `mostSigBits`, `leastSigBits` |
| `ownerName` | `UTF` | Ник владельца |
| `worldName` | `UTF` | Имя мира |
| `minX..maxZ` | `int × 6` | Границы `AABB` |
| `blockCount`, `roomCount` | `int × 2` | Число защищённых блоков и комнат |
| `createdAt` | `long` | Unix-время создания (мс) |
| `trustedCount` + записи | `int`, затем `(long, long, UTF)` | Список доверенных игроков (`UUID` + имя) |
| `bytesLen` + `bytes` | `int` + `byte[]` | Сырой массив `BitSet.toByteArray()` |

В памяти поддерживаются:
- `Map<String, Ward> byId` (`ConcurrentHashMap`);
- `Map<ChunkKey, List<Ward>> byChunk`, где `ChunkKey(String world, int cx, int cz)`.

Проверка `findAt(world, x, y, z)` делает одно обращение по чанку `(x >> 4, z >> 4)` и битовую проверку `ward.contains(x, y, z)` — `O(1)` на типовом сервере. Проверка пересечений `findOverlapping(candidate)` сравнивает воксели только для оберегов, чьи чанки и `AABB` реально пересекаются.

---

## 5. Защита и события (`ProtectionListener`)

По умолчанию `allowed(player, ward)` разрешает действие только при `ward.canAccess(...)` — владелец, доверенный (`trusted`) или `papa` (`hearthward.bypass` / совпадение с `superadmin-name` без учёта регистра). Управление оберегом (`remove`, `trust`, `untrust`) требует `ward.canManage(...)` (только владелец или `papa`).

| Категория | События | Поведение для посторонних |
|---|---|---|
| Ломание / установка | `BlockBreakEvent`, `BlockPlaceEvent`, `BlockMultiPlaceEvent` | Отмена |
| Вёдра | `PlayerBucketEmptyEvent`, `PlayerBucketFillEvent`, `PlayerBucketEntityEvent` | Отмена (проверяется целевой и нажатый блок) |
| Огонь и жидкости | `BlockIgniteEvent`, `BlockBurnEvent`, `BlockSpreadEvent` (`FIRE`), `BlockFromToEvent` | Отмена поджога, выгорания, распространения огня и втекания воды/лавы извне |
| Взрывы | `EntityExplodeEvent`, `BlockExplodeEvent` | Защищённые блоки удаляются из `blockList()` |
| Поршни | `BlockPistonExtendEvent`, `BlockPistonRetractEvent` | Отмена при попытке сдвинуть чужой защищённый блок или втолкнуть блок в чужой оберег |
| Мобы / изменения | `EntityChangeBlockEvent` | Отмена для всех мобов (и чужих игроков) |
| Таблички и кафедры | `SignChangeEvent`, `PlayerTakeLecternBookEvent` | Отмена (читать книгу на кафедре можно) |
| Хранилища и блоки | `PlayerInteractEvent` (`RIGHT_CLICK_BLOCK` / `PHYSICAL`) | Отмена для `Container`, `JUKEBOX`, `BEACON`, `DECORATED_POT`, `CAKE`, `BEEHIVE`, `BEE_NEST`, `RESPAWN_ANCHOR`, `DRAGON_EGG`, `REPEATER`, `COMPARATOR`, `NOTE_BLOCK`, `DAYLIGHT_DETECTOR`, `COMPOSTER`, `*CAULDRON`, `Tag.FLOWER_POTS`, `Tag.CAMPFIRES`, `Tag.SHULKER_BOXES`, `CHISELED_BOOKSHELF`, `CRAFTER`, `*_SHELF`; защита `FARMLAND`/`TURTLE_EGG` от вытаптывания |
| Воронки | `InventoryMoveItemEvent` | Отмена, если источник внутри оберега, а приёмник вне этого же оберега |
| Рамки, стойки, сущности | `HangingBreakByEntityEvent`, `HangingBreakEvent` (`EXPLOSION`/`ENTITY`), `PlayerArmorStandManipulateEvent`, `PlayerInteractEntityEvent`, `PlayerInteractAtEntityEvent`, `EntityDamageByEntityEvent`, `VehicleDestroyEvent` | Отмена кражи/урона для `Hanging` (включая `ItemFrame`/`GlowItemFrame`/картины), `ArmorStand`, `LeashHitch`, `StorageMinecart`, `HopperMinecart`, `*_CHEST_BOAT`/`*_CHEST_RAFT`, `Allay`, `Tameable`, `Animals`, `Villager`, `WanderingTrader` (но правый клик по жителям для торговли разрешён; урон от снарядов атрибутируется к стрелку `Projectile.getShooter()`) |

Уведомление об отказе троттлится на уровне `1500 мс` на игрока (`action bar` + звук `BLOCK_AMETHYST_BLOCK_CHIME` + частицы `ENCHANT`).

---

## 6. Права, конфигурация, сборка и тесты

### Права (`plugin.yml` + `docker-compose.yml`)
- `hearthward.cast` (`default: op`) — доступ к `/ward cast` и `/ward confirm`.
- `hearthward.bypass` (`default: false`) — полный обход и управление любым оберегом; не выдаётся OP, назначается только `papa` через `RCON_CMDS_STARTUP` в [docker-compose.yml](../../docker-compose.yml):
  ```yaml
  lp user papa permission set hearthward.bypass true
  ```

### Параметры `config.yml`

| Ключ | По умолчанию | Описание |
|---|---|---|
| `max-interior-blocks` | `15000` | Лимит внутренних (`INTERIOR`) блоков на весь оберег |
| `max-span-xz` | `64` | Максимальная ширина/длина внутреннего объёма |
| `max-span-y` | `48` | Максимальная высота внутреннего объёма |
| `max-roof-scan-up` | `32` | Высота поиска перекрытия сверху над каждой клеткой |
| `roof-extension-layers` | `2` | Число шагов расширения вверх по рукотворным блокам крыши |
| `max-wards-per-player` | `5` | Лимит оберегов на игрока (для `papa` не действует) |
| `confirm-timeout-seconds` | `60` | TTL ожидания `/ward confirm` (минимум 10 с) |
| `superadmin-name` | `"papa"` | Ник суперадмина с резервным полным обходом |

### Сборка и тесты
- Сборка через Docker Maven ([build-plugin.sh](../../scripts/build-plugin.sh), [Jenkinsfile](../../Jenkinsfile)):
  ```bash
  bash scripts/build-plugin.sh HearthWard
  ```
- Офлайн-тесты **JUnit 5** (10/10):
  - `EnclosureScannerTest` (8): однокомнатный дом с дверью, слияние двух комнат с остановкой на внешней двери, двухэтажный дом с люком, расширение на скатную крышу без захвата природного грунта, отказ при дыре в крыше с координатой `leakPos`, отказ на открытом поле, Г-образный дом без захвата угла двора, отказ на природной пещере.
  - `WardRegistryTest` (2): запись/чтение GZIP-файла и чанкового индекса, проверка пересечений и матрицы прав (владелец, доверенный, чужой OP, `papa`, `hearthward.bypass`).

