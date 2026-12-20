# Task & Expense Tracker: ручное тестирование веб- и мобильного приложения

Учебный стенд для практики ручного тестирования: REST API, веб-клиент, Android-клиент и проверки на iOS
(Mobile Safari, iOS Simulator), а также тестовая документация по нему.

## QA-артефакты

| Документ | Содержание |
|---|---|
| [01_checklist.md](qa-artifacts/01_checklist.md) | Чек-лист: функциональные проверки, тест-дизайн, API, мобильная специфика, анализ трафика |
| [04_ios_testing_checklist.md](qa-artifacts/04_ios_testing_checklist.md) | Чек-лист iOS: Mobile Safari, Safe Area, клавиатура, touch targets, жизненный цикл, Proxyman, логи `xcrun simctl` / Console.app |
| [02_test_cases.md](qa-artifacts/02_test_cases.md) | 8 детальных тест-кейсов (позитивные и негативные, с техниками тест-дизайна) |
| [03_bug_reports.md](qa-artifacts/03_bug_reports.md) | 12 баг-репортов (BUG-09…12 для iOS) с severity/priority, шагами и гипотезами причин |
| [postman_collection.json](qa-artifacts/postman_collection.json) | Postman Collection v2.1: все эндпоинты, граничные значения, проверки `pm.test` |
| [logs/](qa-artifacts/logs/) | HTTP-трассы дефектов API |
| [screenshots/](qa-artifacts/screenshots/) | Скриншоты дефектов |

**Результат:** 12 дефектов (BUG-09…12 относятся к iOS: BUG-12 подтверждён скриншотом Simulator из GitHub Actions, BUG-09…11 найдены анализом кода и замерами вёрстки). Основные 8 дефектов: 3 Critical (падения и блокировка UI на Android), 2 Major (потеря копейки в сумме,
расхождение итогов между клиентами), 3 Minor. BUG-03…06 найдены анализом кода, остальные воспроизведены на стенде.

## Структура проекта

```
├── docker-compose.yml
├── .github/workflows/          # проверка API, сборки Android и прогон iOS Simulator в GitHub Actions
├── qa-artifacts/               # тестовая документация
├── backend/
│   ├── Dockerfile
│   ├── requirements.txt
│   └── app/
│       ├── main.py             # API + SQLite
│       └── static/             # веб-клиент (index.html, app.js, style.css)
└── android/                    # Kotlin, Jetpack Compose, Retrofit
```

| Часть | Технологии | Где |
|-------|------------|-----|
| REST API | Python, FastAPI, SQLite, Swagger UI | `backend/` |
| Веб-клиент | HTML/JS/CSS, раздаётся FastAPI | `backend/app/static/` |
| Android | Kotlin, Compose, Retrofit/Moshi | `android/` |
| iOS | Mobile Safari в Xcode iOS Simulator, Safari Web Inspector, Proxyman, `xcrun simctl`, Console.app | `qa-artifacts/04_ios_testing_checklist.md`, `.github/workflows/ios-simulator.yml` |

## 1. Запуск backend и веб-клиента

### Вариант A: Docker

```bash
docker compose up --build
```

### Вариант B: локальный Python (3.10+)

```bash
cd backend
python3 -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt
uvicorn app.main:app --reload --port 8000
```

После запуска доступны:

- веб-клиент: <http://localhost:8000/>
- Swagger UI: <http://localhost:8000/docs>
- проверка состояния: <http://localhost:8000/api/health>

Данные лежат в Docker-томе `tracker-data` или в `backend/data/` при локальном запуске. Чтобы сбросить их,
выполните `docker compose down -v` или удалите `backend/data/`.

### Эндпоинты

| Метод | Путь | Примечание |
|-------|------|------------|
| GET/POST | `/api/expenses` | список / создание |
| GET/PUT/DELETE | `/api/expenses/{id}` | |
| POST | `/api/expenses/{id}/receipt` | multipart `file`, изображение до 5 МБ |
| GET | `/api/summary` | итог, количество, суммы по категориям |
| GET/POST | `/api/tasks` | |
| PATCH/DELETE | `/api/tasks/{id}` | тело PATCH `{"done": true}` |

Ограничения по документации (см. Swagger): title 1–100 символов, amount больше 0 и не больше 1 000 000.

## 2. Запуск Android-приложения

Нужны Android Studio (Koala или новее), JDK 17 и эмулятор с API 26+ (для запроса на уведомления API 33+).

1. Откройте папку `android/` в Android Studio и дождитесь синхронизации Gradle. Studio создаст Gradle wrapper.
2. Запустите backend (раздел 1).
3. Запустите конфигурацию `app` на эмуляторе.

Эмулятор обращается к `localhost` компьютера по адресу **`10.0.2.2`**, поэтому по умолчанию используется
`http://10.0.2.2:8000/`. Значение задаётся в `app/build.gradle.kts` как `BuildConfig.BASE_URL`.

- **Физическое устройство:** укажите IP компьютера в локальной сети:
  `./gradlew installDebug -PBASE_URL=http://192.168.1.20:8000/`
- **Геопозиция на эмуляторе:** *Extended controls (⋯) → Location → Send*, чтобы появилась последняя известная позиция.
- **Камера эмулятора:** работает виртуальная сцена по умолчанию, меняется в *Extended controls → Camera*.

Разрешения приложения: `CAMERA` (фото чека), `ACCESS_FINE/COARSE_LOCATION` (геотег расхода),
`POST_NOTIFICATIONS` (уведомление после сохранения), `INTERNET`.

## 3. Анализ трафика в Charles или Proxyman

Приложение работает по HTTP, поэтому для базовой настройки сертификат не нужен.

### Charles

1. Proxy → Proxy Settings: порт `8888`, включить *Enable transparent HTTP proxying*.
2. В эмуляторе: Settings → Network & internet → Internet → (сеть Wi-Fi) → Edit → Proxy → Manual.
   Host `10.0.2.2`, port `8888`.
   Либо запустить эмулятор из терминала: `emulator -avd <AVD_NAME> -http-proxy http://127.0.0.1:8888`.
3. Трафик идёт на `10.0.2.2:8000`. Если его не видно, добавьте этот адрес в *Proxy → Recording Settings → Include*.

### Proxyman

1. Порт по умолчанию `9090`.
2. *Certificate → Install for Android → Emulator* настраивает прокси автоматически.
3. Либо настройте прокси вручную, как описано выше, с портом `9090`.

### HTTPS и пользовательские сертификаты

Для расшифровки HTTPS (если перед backend стоит TLS-прокси) установите корневой сертификат Charles или Proxyman
как пользовательский. Debug-сборки доверяют таким сертификатам через `res/xml/network_security_config.xml`.

### Полезные возможности прокси

- **Breakpoints:** подменить статус ответа на `500`, испортить JSON или удалить поле.
- **Throttling:** Charles → Proxy → Throttle Settings; Proxyman → Tools → Network Conditions.
- **Map Local / Rewrite:** вернуть заготовленный ответ, имитируя медленный или неисправный сервер.
- **Compose / Repeat:** повторить или изменить запрос, сравнить трафик Android и веб-клиента.

## 4. Postman и Newman

Импортируйте [qa-artifacts/postman_collection.json](qa-artifacts/postman_collection.json). Переменная `baseUrl`
по умолчанию равна `http://localhost:8000`. Папки запускаются сверху вниз. Запросы загрузки чека берут файлы из
`qa-artifacts/fixtures/`:

```bash
npx newman run qa-artifacts/postman_collection.json --working-dir qa-artifacts/fixtures
```

Проверки, задевающие известные дефекты, ожидаемо падают.

## 5. iOS: Mobile Safari и Simulator

Нативного iOS-клиента нет, поэтому iOS-покрытие относится к веб-клиенту в Mobile Safari. Чек-лист: [04_ios_testing_checklist.md](qa-artifacts/04_ios_testing_checklist.md), дефекты BUG-09…12 в [03_bug_reports.md](qa-artifacts/03_bug_reports.md).

Инструменты: Xcode iOS Simulator, Safari Web Inspector, Proxyman (Charles), Console.app и `xcrun simctl`.

### Локальный запуск (нужен Xcode)

```bash
xcrun simctl boot "iPhone 17 Pro" && open -a Simulator
xcrun simctl openurl booted http://localhost:8000/
xcrun simctl io booted screenshot qa-artifacts/screenshots/ios_web_home.png
xcrun simctl spawn booted log show --last 1m --style compact --predicate 'process == "MobileSafari"'
```

Симулятор использует сеть macOS, поэтому адрес `localhost:8000` работает без `10.0.2.2`, как в Android.

### Прогон в GitHub Actions (без установки Xcode)

Workflow [ios-simulator.yml](.github/workflows/ios-simulator.yml) на `macos-latest` поднимает FastAPI, загружает симулятор iPhone, открывает приложение в Mobile Safari, делает скриншоты и собирает логи. Запуск: *Actions -> ios-simulator -> Run workflow*. Результаты лежат в артефакте `ios-evidence`.

### Proxyman на iOS

Для HTTPS: установить корневой сертификат (*Certificate -> Install Certificate on iOS*) и включить полное доверие в *Settings -> General -> About -> Certificate Trust Settings*. Подробности и сценарии в разделе 3 iOS-чек-листа.
