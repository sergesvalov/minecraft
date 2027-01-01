# 🗺️ WorldAtlas (`v1.0`) — Веб-карта мира

[← К общему описанию](../../README.md) · [Техническая документация →](../technical.md)

Лёгкий собственный плагин **2D веб-карты** для **Paper 26.4.1 / Java 25** без зависимости от NMS и внешних библиотек (не ломается при обновлениях Paper, в отличие от `squaremap`). Открывается по прежнему адресу **`http://<SERVER_IP>:25581/`**.

---

## 1. Возможности

- **Интерактивная карта HTML5 Canvas (без внешних CDN):** перетаскивание мышью и пальцем, зум колёсиком и щипком, координаты под курсором, клик по любой точке копирует `/tp X ~ Z`.
- **Светотень по высоте и глубина воды:** тайлы `512×512` PNG (1 пиксель = 1 блок) обновляются при загрузке чанков и изменении блоков.
- **Автоматические слои маркеров (читаются напрямую, без жёсткой связки плагинов):**
  - **Игроки онлайн** (направление взгляда + координаты, обновление каждые 2–3 с);
  - **Великие здания** (`GreatBuildings/buildings.txt` с русскими названиями и дедупликацией перестроек);
  - **Таверны «Халуми»** (`HalloumiTrader/taverns.txt`, только построенные `inn`);
  - **Обереги домов** (`HearthWard/wards/*.ward`, контуры и названия).
- **Бережность к Raspberry Pi 4:** `chunks-per-batch: 2`, не более 2 асинхронных загрузок чанков в полёте (`generate = false` — новые чанки не генерируются), ограниченный LRU-кэш тайлов (`8`), отдельный daemon-поток рендера и встроенный `HttpServer` из JDK.

---

## 2. Команды и права

| Команда | Права | Описание |
|---|---|---|
| `/atlas status` | `worldatlas.admin` (op) | Статистика тайлов, очередей live/backfill |
| `/atlas render landmarks` | `worldatlas.admin` (op) | Рендер спавна, всех памятников, таверн и оберегов (только уже существующие чанки) |
| `/atlas render <radius>` | `worldatlas.admin` (op) | Рендер квадрата радиусом `1..64` чанков вокруг игрока (или спавна) |
| `/atlas render all` | `worldatlas.admin` (op) | Фоновый рендер всех существующих `.mca`-чанков мира |
| `/atlas stop` | `worldatlas.admin` (op) | Останавливает фоновую очередь и сбрасывает тайлы на диск |
| `/atlas reload` | `worldatlas.admin` (op) | Принудительно обновляет маркеры |

---

## 3. Архитектура, сборка и тесты

Пакеты в `com.server.worldatlas`:
- `render`: `BlockColors`, `ChunkSurface`, `TileStore` (`Math.floorDiv`/`floorMod` для отрицательных координат, LRU-кэш, быстрый скан заголовков `.mca`), `RenderManager`.
- `markers`: `MarkerReader` (чтение `buildings.txt`, `taverns.txt`, GZIP-заголовков `HWRD` v1).
- `web`: `MapHttpServer` (JDK `HttpServer`, эндпоинты `/`, `/api/config.json`, `/api/players.json`, `/api/markers.json`, `/tiles/<world>/<rx>/<rz>.png`).
- `listener`: `MapChunkListener`.
- `command`: `AtlasCommand`.

Сборка через Docker Maven ([pom.xml](../../plugins-src/WorldAtlas/pom.xml)):
```bash
bash scripts/build-plugin.sh WorldAtlas
```
Офлайн-тесты JUnit 5: `TileRendererTest` (светотень, глубина воды, отрицательные координаты тайлов, чтение `.mca`), `MarkerReaderTest` (парсинг маркеров и дедупликация, `HWRD`, экранирование JSON).

