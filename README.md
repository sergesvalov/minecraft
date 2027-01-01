# 🎮 Minecraft-сервер (Paper 26.4.1 + Geyser)

Кроссплатформенный сервер Minecraft (**Java + Bedrock**) на Raspberry Pi 4 с автоматической сборкой и деплоем через Jenkins.

## Подключение и веб-сервисы

| Сервис | Адрес | Описание |
|---|---|---|
| **Java Edition** | `<SERVER_IP>:25566` | Основной вход для ПК-игроков |
| **Bedrock Edition** | `<SERVER_IP>:19132` | Вход с телефонов и консолей (UDP/TCP) |
| **Веб-карта (WorldAtlas)** | `http://<SERVER_IP>:25581` | Интерактивная 2D-карта мира со слоями игроков, памятников, таверн и оберегов |
| **FileBrowser** | `http://<SERVER_IP>:25580` | Веб-менеджер файлов сервера |
| **Warden Dashboard** | `http://<SERVER_IP>:8002/dashboard` | Онлайн-панель: статус, TPS, пинг, бэкапы и последние 100 событий |
| **Warden Telegram** | `http://<SERVER_IP>:8002/tg` | Настройка уведомлений в Telegram |
| **Prometheus Metrics** | `http://<SERVER_IP>:8000/metrics` | Метрики сервера, бэкапов и событий безопасности |

## Права и состав сервера

- **Авторизация (`ONLINE_MODE=false`):** плагин **AuthMeReloaded** (`/register пароль пароль`, далее `/login пароль` в игровом чате — для Java и Bedrock).
- **Суперадмин `papa`:** при каждом старте сервера `RCON_CMDS_STARTUP` в [docker-compose.yml](docker-compose.yml) выдаёт `papa` права оператора (`op papa`) и эксклюзивные права через **LuckPerms**:
  - `halloumi.tavern`, `halloumi.inn` — постройка кипрской таверны командой `/halloumi tavern` (`/halloumi inn`);
  - `greatbuildings.build` — постройка исторических сооружений в масштабе 1:1 (`/gb build`, `/gb confirm`, `/gb undo`, `/gb tp`);
  - `hearthward.bypass` — обход и управление любым оберегом строения (`/ward`).
- **Сторонние плагины:** `Geyser`, `Floodgate`, `EssentialsX 2.22.1`, `AuthMeReloaded`, `LuckPerms`, `GSit`, `AxGraves`, `Chunky` (`FAWE` и `Squaremap` временно отключены до выхода сборок под 26.4.1).
- **Кастомные плагины проекта:** `WardenLog v2.2`, `HalloumiTrader v1.8`, `GreatBuildings v1.21`, `HearthWard v1.0`, `WorldAtlas v1.0`.

## Документация (`docs/`)

| Раздел | Содержание |
|---|---|
| [Руководство для игроков](docs/player-guide.md) | Регистрация, карта, телепорты, анимации, могилы, таверны и великие здания |
| [Техническая документация](docs/technical.md) | Архитектура Docker, настройки под RPi 4, Jenkins CI/CD, бэкапы Restic и скрипты |
| [Мониторинг Warden](docs/monitoring.md) | Архитектура `WardenLog` + `warden-monitor`, дашборд, Telegram, все 22 метрики Prometheus |
| [GreatBuildings (`v1.21`)](docs/plugins/great-buildings.md) | 10 исторических построек 1:1 (Грузия, Кипр, Израиль), команды, сиденья с подушками, архитектура |
| [HalloumiTrader (`v1.8`)](docs/plugins/halloumi-trader.md) | Торговцы халуми, таверны по биомам, меню мезе, постоялец, сиденья |
| [WardenLog (`v2.2`)](docs/plugins/warden-log.md) | Логирование событий в `events.jsonl`, фильтры, лимиты анти-лага и ротация логов |
| [HearthWard (`v1.0`) — для игроков](docs/plugins/hearth-ward.md) | Оберег очага: как защитить дом (`/ward`), команды, доступ и FAQ |
| [HearthWard (`v1.0`) — техописание](docs/plugins/hearth-ward-technical.md) | Архитектура, BFS-сканер комнат/крыши, формат `HWRD`, события защиты и тесты |
| [WorldAtlas (`v1.0`)](docs/plugins/world-atlas.md) | Своя лёгкая 2D веб-карта без NMS на порту `25581` со слоями маркеров |
| [Ресурспак «Халуми»](docs/resourcepack.md) | Иконки блюд 16×16 для Java и Bedrock (Geyser) |
| [TODO](docs/todo.md) | Открытые и выполненные задачи по инфраструктуре и безопасности |
