# Чек-лист iOS: Task & Expense Tracker (Mobile Safari, iOS Simulator)

Объект: веб-клиент (`backend/app/static/`, раздаётся FastAPI) в Mobile Safari и REST API при обращении с iOS. Нативного iOS-клиента в проекте нет, поэтому iOS-покрытие относится к веб-клиенту, сетевому слою и поведению системы.
Условные обозначения те же, что в [01_checklist.md](01_checklist.md): `[ ]` не проверено, `[x]` проверено без замечаний, `[!]` найден дефект (номер в [03_bug_reports.md](03_bug_reports.md)).

Статус: прогон Simulator выполнен в GitHub Actions (iPhone 17 Pro, iOS 26.2; workflow `ios-simulator`), подтверждены загрузка страницы, запросы в журнале сервера и BUG-12 (скриншот). Остальные пункты в Safari вручную не прогонялись. `xcrun simctl` и Xcode на локальной машине, где готовился документ,, где готовился документ, отсутствуют (только Command Line Tools), поэтому прогон на симуляторе не выполнялся. Пункты `[!]` найдены анализом кода и подтверждены замерами вёрстки в Chromium с эмуляцией viewport 390x844. Движок WebKit эти замеры не заменяют: все `[!]` нужно перепроверить в Mobile Safari. Остальные пункты остаются `[ ]`.

## 0. Окружение и подготовка

| Параметр | Значение |
|---|---|
| Симулятор | iPhone 17 Pro (iOS 26.2, как в прогоне GitHub Actions) и iPhone SE (3rd gen) для малой ширины 375 pt |
| Браузер | Mobile Safari (в составе Simulator), Safari Web Inspector (Develop -> Simulator) |
| Backend | `uvicorn app.main:app --host 0.0.0.0 --port 8000` или `docker compose up` |
| URL с симулятора | `http://localhost:8000/` (симулятор делит сетевой стек с хостом macOS, адрес `10.0.2.2` из Android здесь не нужен) |
| URL с реального iPhone | `http://<IP-Mac-в-LAN>:8000/`, устройство и Mac в одной Wi-Fi сети |

Запуск:

```bash
xcrun simctl list devices available | grep -i "iPhone 17 Pro"
xcrun simctl boot "iPhone 17 Pro"
open -a Simulator
xcrun simctl openurl booted http://localhost:8000/
xcrun simctl io booted screenshot qa-artifacts/screenshots/ios_web_home.png
```

- [x] Симулятор загружается, `xcrun simctl openurl` открывает страницу в Mobile Safari (GitHub Actions, iPhone 17 Pro, iOS 26.2)
- [ ] `GET /api/health` открывается в Safari, JSON отображается без ошибок
- [ ] Safari Web Inspector подключается (Safari -> Settings -> Advanced -> Show features for web developers)

## 1. Mobile Safari и вёрстка

### 1.1 Viewport и Safe Area
В `index.html` задано `width=device-width, initial-scale=1` без `viewport-fit=cover`, в `style.css` нет `vh`, `dvh` и `env(safe-area-inset-*)`. Страница не должна заходить под чёлку и Home Indicator, пока `viewport-fit=cover` не добавлен.
- [ ] Портрет: шапка и форма не перекрыты Dynamic Island / строкой состояния
- [ ] Ландшафт (iPhone 17 Pro): боковые поля Safe Area не обрезают форму и список
- [ ] Нижняя панель Safari (свёрнутая и развёрнутая): последняя карточка прокручивается выше панели
- [ ] Если будет добавлен `viewport-fit=cover`: проверить `padding` через `env(safe-area-inset-*)` для шапки и нижнего края
- [ ] Высота на `100vh`/`100dvh` (при появлении в вёрстке): кнопка «Save expense» не уезжает под адресную строку или клавиатуру
- [ ] Масштабирование: двойной тап и pinch-zoom работают, горизонтальной прокрутки страницы нет

### 1.2 Клавиатура и поля ввода
- [!] Фокус в `Title`, `Amount`, `Date`, `Category`, `Task title`: Safari не увеличивает масштаб страницы (BUG-09) (по анализу кода)
- [ ] Поле `Amount` (`type=number`, `step=0.01`): открывается цифровая клавиатура; ввод `12.50` и `12,50` (регион Россия) даёт сумму 12.5
- [!] Поле `Date` (`type=date`): ширина и выравнивание как у остальных полей, не выходит за карточку (BUG-12), реальный прогон
- [ ] Поле `Date`: открывается нативный барабан даты, выбранная дата попадает в `spent_on`
- [ ] Поле `Category` (`select`): нативный picker iOS, выбор сохраняется
- [ ] Виртуальная клавиатура не перекрывает активное поле и кнопку «Save expense» (прокрутка к полю, кнопка «Готово»)
- [ ] Return на клавиатуре в `Title` отправляет форму либо переводит фокус (поведение согласовано)
- [ ] Автокоррекция и заглавная буква в `Title` (`autocapitalize`, `autocorrect`): не искажают ввод
- [ ] Длинный заголовок без пробелов (99 символов) на ширине 375 pt (BUG-08 в Mobile Safari)
- [ ] Эмодзи и кириллица в `Title` сохраняются и отображаются

### 1.3 Touch targets и жесты
Минимальная область нажатия по Apple HIG: 44x44 pt.
- [!] Кнопки вкладок Expenses / Tasks (высота 30 px), ссылка «API docs» (19 px) (BUG-10) (по анализу кода)
- [!] Кнопка удаления × (23x23 px) и чекбокс задачи (13x13 px): попадание пальцем без ошибок (BUG-10) (по анализу кода)
- [ ] Кнопки «Save expense» и «Add» (высота 35 px): нажатие с первого раза
- [ ] Двойной тап по «Save expense»: не создаётся дубль расхода
- [ ] Pull-to-refresh в Safari перезагружает страницу, список и итог обновляются
- [ ] Свайп назад от левого края: возврат на предыдущую страницу, состояние вкладки Tasks не теряется неожиданно
- [ ] Нет «залипания» `:hover`-состояний после тапа

### 1.4 Ориентация
- [ ] Портрет -> ландшафт -> портрет с заполненной формой: введённые значения сохраняются (в вебе, в отличие от Android BUG-05)
- [ ] Ландшафт: шапка с `flex-wrap` не занимает больше трети экрана
- [ ] Выбранная вкладка (Expenses / Tasks) сохраняется при повороте

### 1.5 Рендеринг и совместимость
- [ ] Шрифт `system-ui` отображается как SF Pro, переносы строк корректны
- [ ] Тёмная тема iOS (Settings -> Developer -> Dark Appearance): текст читаем (фон и цвета заданы явно, страница остаётся светлой)
- [ ] Крупный размер текста (Dynamic Type / Safari «aA» -> 150%): вёрстка не ломается
- [ ] Safari Private Browsing: страница работает, cookies и storage не требуются
- [ ] Версии iOS: 16.x, 17.x, 18.x (минимум одна устаревшая и одна текущая)
- [ ] Ссылка «receipt» (`target="_blank"`) открывает изображение в новой вкладке, возврат на список сохраняет состояние
- [ ] Ссылка «API docs» открывает Swagger UI (`/docs`), форма «Try it out» и загрузка файла работают с iOS

## 2. Жизненный цикл и системные сценарии

### 2.1 Фон и возврат
В `app.js` нет обработчиков `visibilitychange` и `pageshow`: данные загружаются один раз при открытии страницы.
- [!] Свернуть Safari (Home), изменить данные через API/другой клиент, вернуться: список и итог актуальны (BUG-11) (по анализу кода)
- [ ] Блокировка экрана на 1-2 минуты, разблокировка: страница работает, форма не потеряна
- [ ] Выгрузка вкладки системой (память): после возврата страница перезагружается без ошибки
- [ ] Переключение между вкладками Safari: состояние вкладок Expenses / Tasks
- [ ] Возврат из back-forward cache (кнопка «назад» после перехода на `/docs`): список не устарел (BUG-11)
- [ ] Открытие ссылки в режиме Split View / Slide Over (iPad): адаптивность 320-500 px

### 2.2 Разрешения и системные запросы
В веб-клиенте нет обращения к камере, геолокации и уведомлениям; этот блок проверяет отсутствие лишних запросов.
- [ ] При первом открытии нет системных запросов разрешений
- [ ] Safari не предлагает сохранить пароль или адрес в форме расхода (нет полей логина и адреса)
- [ ] Settings -> Safari -> Privacy: блокировка cookies и контент-блокировщик не ломают приложение
- [ ] Settings -> Privacy -> Local Network (реальное устройство, доступ по LAN IP): сообщение системы не мешает работе Safari

### 2.3 Сеть
- [ ] Режим полёта на открытой странице, затем «Save expense»: понятное сообщение «Could not save expense: …», введённые данные остаются
- [ ] Режим полёта при загрузке страницы: «Failed to load data: …», после возврата сети обновление страницы работает
- [ ] Переключение Wi-Fi <-> Cellular (реальное устройство): запрос не теряется
- [ ] Network Link Conditioner (Xcode Additional Tools) или Proxyman Network Conditions: профили 3G / Very Bad Network, все экраны работают, повторное нажатие не создаёт дубль
- [ ] Остановленный backend: ошибка видна, страница не зависает

## 3. Перехват трафика: Proxyman и Charles

### 3.1 Простой HTTP (стенд)
Backend работает по HTTP, поэтому для базового анализа корневой сертификат не нужен. Симулятор использует системные настройки прокси macOS.
- [ ] Proxyman запущен, включён macOS System Proxy (порт по умолчанию `9090`), Charles: `8888`
- [ ] Запросы Mobile Safari к `localhost:8000` видны в списке (в Proxyman добавить `localhost` в Allow List, если запросы к localhost скрыты; при необходимости использовать `http://<hostname-Mac>.local:8000/`)
- [ ] Набор запросов при открытии: `GET /`, `/style.css`, `/app.js`, `/api/expenses`, `/api/tasks` (`/api/summary` веб-клиент не вызывает)
- [ ] `User-Agent` содержит `iPhone; CPU iPhone OS 26_2 like Mac OS X ... Mobile/15E148 Safari/604.1`
- [ ] Повторный заход: условные запросы (`If-None-Match` / `If-Modified-Since`) для статики и ответы `304`

### 3.2 HTTPS и корневой сертификат (если перед backend стоит TLS)
Установка корневого сертификата Proxyman в Simulator: *Certificate -> Install Certificate on iOS -> Simulators -> Automatic Setup*.
Для реального устройства:
1. В Proxyman: *Certificate -> Install Certificate on iOS -> Physical Devices*, на iPhone настроить Wi-Fi -> HTTP Proxy -> Manual: IP Mac и порт `9090`.
2. В Safari открыть `http://proxyman.local`, скачать профиль сертификата.
3. *Settings -> General -> VPN & Device Management* -> установить загруженный профиль.
4. *Settings -> General -> About -> Certificate Trust Settings* -> включить полное доверие для корневого сертификата Proxyman (без этого HTTPS не расшифровывается).
5. В Proxyman включить SSL Proxying для нужного домена (правый клик -> Enable SSL Proxying).

- [ ] Профиль установлен, переключатель в Certificate Trust Settings включён
- [ ] HTTPS-запросы к backend расшифровываются: видны тело и заголовки
- [ ] После удаления профиля Safari показывает предупреждение о недоверенном сертификате (проверка, что доверие не осталось включённым)
- [ ] Приложения с certificate pinning перестают работать через прокси (для данного веб-клиента не применимо, но поведение зафиксировать)
- [ ] Charles: *Help -> SSL Proxying -> Install Charles Root Certificate on a Mobile Device or Remote Browser*, затем те же шаги 3-4

### 3.3 Breakpoints и подмена ответов
- [ ] Breakpoint на `GET /api/expenses`: статус `500` -> «Failed to load data: 500 Internal Server Error», страница не ломается
- [ ] Map Local: `{"detail":"not found"}` со статусом `404` на `POST /api/tasks` -> «Could not add task: not found»
- [ ] Rewrite: удалить поле `amount` из элемента списка -> поведение веб-клиента (`e.amount.toFixed` на `undefined`): ошибка в консоли, список не отрисован
- [ ] Rewrite: `amount: null` в ответе `GET /api/expenses` -> итог и список
- [ ] Breakpoint на запрос `POST /api/expenses`: подменить `amount` на `-5` -> `422`, сообщение в `#error`
- [ ] Repeat запроса `POST /api/expenses` из Proxyman: создаётся второй расход (идемпотентности нет)
- [ ] Сравнение заголовков и тела запросов веб-клиента на iOS и в Chrome на macOS

## 4. Сбор логов

### 4.1 Xcode Simulator
```bash
# потоковый вывод логов Mobile Safari и WebKit
xcrun simctl spawn booted log stream --level debug \
  --predicate 'process == "MobileSafari" OR process == "com.apple.WebKit.Networking"'

# ошибки сети и сбои за последнюю минуту
xcrun simctl spawn booted log show --last 1m --style compact \
  --predicate 'subsystem == "com.apple.network" AND messageType == error'

# журнал сбоев процесса (crash reports хоста для Simulator)
ls ~/Library/Logs/DiagnosticReports | grep -i -E "MobileSafari|WebKit"
```
- [ ] Лог содержит запросы к `localhost:8000` и ошибки при остановленном backend (`Connection refused`, `-1004`)
- [ ] Снят лог на момент воспроизведения каждого дефекта и приложен к баг-репорту

### 4.2 Console.app (реальное устройство и симулятор)
1. Подключить iPhone по кабелю (или выбрать Simulator в боковой панели), доверять компьютеру.
2. Console.app -> устройство в сайдбаре -> Start streaming.
3. Фильтр: `process:MobileSafari` или `process:com.apple.WebKit.Networking`; *Action -> Include Info Messages / Debug Messages*.
4. Сохранить фрагмент: выделить строки -> *File -> Save Selection…*.

- [ ] Фильтры сохранены (Save Search)
- [ ] Логи содержат метку времени, достаточную для сопоставления с трассой Proxyman

### 4.3 Safari Web Inspector
- [ ] Console: ошибки JS (`TypeError`, `Failed to fetch`)
- [ ] Network: время запросов, размер ответов, заголовки кэширования
- [ ] Elements: вычисленные размеры контролов и `font-size` полей (проверка BUG-09 / BUG-10)
- [ ] Responsive Design Mode: быстрые проверки на 375 / 390 / 430 pt (не заменяет Simulator)
- [ ] Storage: нет неожиданных cookies и localStorage

## 5. Сводка по дефектам

| Область | Дефект | Статус |
|---|---|---|
| Клавиатура и поля | BUG-09 | по анализу кода, нужна проверка в Safari |
| Touch targets | BUG-10 | размеры замерены в Chromium, нужна проверка в Safari |
| Жизненный цикл | BUG-11 | по анализу кода, нужна проверка в Safari |
| Вёрстка | BUG-12 | подтверждён скриншотом Simulator (GitHub Actions) |
| Остальные разделы | - | не проверено |
