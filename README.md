# VPN Radar • Android 0.1.2

Персональная тестовая версия Android-клиента для **собственного WireGuard-сервера**. Использует официальную библиотеку [WireGuard](https://www.wireguard.com/embedding/), не имитирует VPN.

## Персональное подключение
- Настройки публичного сервера Амстердам (`95.142.32.211:51820`) встроены, а приватный ключ генерируется на устройстве и сохраняется в зашифрованном виде.
- Нажмите «Настроить Амстердам», передайте отображённый **открытый** ключ администратору. Администратор проверяет соответствие открытого ключа сервера и регистрирует ключ устройства в WireGuard, выделяя `10.77.0.2/32, fd77:77:77::2/128`. Этот тестовый профиль рассчитан на одно устройство; не активируйте одновременно два устройства на одном адресе.
- Только после регистрации ключа нажмите «Подключить». Состояние туннеля не подтверждает handshake. Удаление профиля требует повторной активации. Импорт .conf по-прежнему доступен.
- Закрытого ключа клиента, паролей и готового общего секрета в APK или репозитории нет.

## Android TV
- VPN Radar отображается в меню приложений Android TV / Google TV через `LEANBACK_LAUNCHER`, с баннером 320 × 180 px и обычной иконкой. Сенсорный экран не требуется.
- На обычном Android сохраняется стандартный запуск. Версия 0.1.2 сохраняет тот же идентификатор приложения; при несовпадении отладочной подписи требуется удалить старую версию (это удаляет сохранённый профиль).
- Проверка CI включает разрешение и запуск обоих launcher intents и отдельный запуск на образе Android TV.

## Возможности
- Импорт клиентского профиля WireGuard (.conf) через системный выбор файла.
- Подключение/отключение через Android VPN API и GoBackend без root.
- Локальное шифрование сохранённого профиля AES-256-GCM с ключом Android Keystore.
- Статус поднятого туннеля. Статус не подтверждает handshake или доступность интернета.
- Системное разрешение VPN, без аккаунта, рекламы и серверной телеметрии приложения.

Android 8.0+ (API 26). Тестовая сборка не является коммерческим релизом. Автоподключение, подтверждение handshake, kill switch, список серверов и восстановление после перезапуска процесса пока не реализованы. Не предполагается использование в качестве гарантированного средства защиты от утечек.

## Сборка
Требуются JDK 17, Android SDK Platform 36, Build Tools 36.0.0 и Gradle 8.13. В Android Studio откройте корневую папку проекта. Из командной строки:

```sh
gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`.
В GitHub Actions на каждый push в main, PR или ручной запуск выполняются тесты, lint, сборка и проверка подписи, затем установка, проверка стартового экрана, генерации открытого ключа и его сохранения после перезапуска на эмуляторе API 34. APK и SHA-256 находятся в артефакте **VPN-Radar-0.1.2-TV-debug** успешного запуска.

## Проверка на Android
1. Установить debug APK на тестовое устройство. Для adb: `adb install -r app/build/outputs/apk/debug/app-debug.apk`.
2. Включить приложение: оно не должно показывать активный VPN без профиля.
3. Импортировать повреждённый или пустой профиль: должен появиться отказ.
4. Импортировать настоящий клиентский профиль собственного сервера.
5. Нажать «Подключить», подтвердить системное окно. Проверить значок VPN, доступность сети, внешний IP, DNS, IPv6 и handshake на сервере (`sudo wg show`).
6. Выключить VPN; проверить восстановление исходной сети и IP. Перезапустить приложение и проверить состояние.
7. Проверить отказ в системном разрешении, отсутствие связи с сервером и переключение Wi-Fi/мобильной сети.

Не публикуйте рабочие приватные ключи, конфигурации и пароли в Git. Debug APK подписывается отладочным ключом и предназначен для ручного тестирования. Для стабильных обновлений нужна постоянная отдельная release-подпись.

Сервер: [инструкция и бюджет](docs/SERVER.md).

## 0.1.3 adaptive test build (unmerged)

- Uses the existing WireGuard backend and encrypted local configuration. TV identification uses
  Android UI mode and feature flags; two-column layout at 720 dp, single column otherwise.
  Device model is taken from Android Build metadata. TV buttons have large touch/focus targets.
- A 4 × 4 physical-pixel in-app indicator is hidden for user-off, muted amber while starting,
  muted green for recent authenticated peer traffic/handshake plus an available underlying
  network, muted red when unconfirmed/lost. This is not a DNS/public-IP leak test; idle peers
  without keepalive may show unconfirmed. No system-wide overlay permission is requested.
- Periodic monitor runs while the process survives. WireGuard handles roaming and handshakes;
  restart of a down tunnel is attempted only with consent and app in foreground, backoff
  limited to 60 s. No deliberate TUN teardown on stale handshake. No guaranteed kill switch
  or restart after force-stop/reboot; use Android VPN controls where supported.
- Traffic counters display actual recent WireGuard bytes per second, not available bandwidth.
- Device/plan screen shows this device and agreed CAD pricing (2/3/4/5 slots: 4.99/6.74/8.48/10.98;
  phones: 1/1/2/3). No payment or cross-device activation occurs. A real authenticated account
  service, payment validation, unique WireGuard addresses per device, and peer revocation
  are required before selling access; the old personal configuration is single-device test only.
- `server/device_policy.py` is a tested SQLite quota primitive for future authenticated
  server integration; it is not deployed, does not authenticate users or verify payments,
  and must not be exposed as an API without those layers.

## 0.1.4 — developer-only import
The default debug APK and release builds do not show or accept the .conf import action.
For internal development only: `gradle -PdeveloperTools=true :app:assembleDebug`.
The internal debug variant uses package ID `com.vpnradar.android.developer` and is
not uploaded as a public artifact. The commercial user flow still needs server provisioning.

### 0.1.4 — home layout and subscription
- More saturated navy, blue and turquoise palette; connection corner indicator remains muted.
- Handset home has no scroll container. In portrait the connection section targets 65% of the
  usable window height (excluding insets and outer padding); in landscape it uses 65% of the
  content width. The server and device controls remain on the home screen with compact buttons;
  the height may shrink on short displays to keep controls visible. The full public key and
  long status messages are accessible by tapping their compact lines. TV and tablets retain
  their adaptive layout.
- Paid and trial entitlements display a compact expiry date. Missing or expired entitlements
  display an amber notice and action. Unknown account status is explicitly distinguished from
  unpaid status. The default is unknown, with a plan preview only; real billing, server-supplied
  entitlements and subscription enforcement are not implemented. No artificial expiry is used.


## 0.1.5 — профиль в меню разработчика
- На пользовательском экране нет кнопок ручной настройки, удаления и импорта профиля.
- При первом нажатии «Подключить» создаётся локальный персональный профиль, затем появляется
  доступная на телефоне и TV ссылка на открытый ключ. После ручной регистрации ключа на сервере
  повторное нажатие подключает VPN. Существующий профиль сохраняется.
- Внутренний debug-вариант с `-PdeveloperTools=true` имеет отдельный пакет и меню
  «Инструменты разработчика» с настройкой Амстердама, импортом .conf и удалением профиля.
  Меню недоступно при активном туннеле.
- Это тестовая активация; автоматическая регистрация на сервере, уникальные адреса
  для нескольких устройств и биллинг ещё не реализованы.


## 0.1.6 — диагностика и восстановление (ветка разработки)
- Рабочая 0.1.5 сохранена в `stable/0.1.5-tv-tested`. Не изменены пакет, формат профиля и серверные параметры.
- Нажатие на статус VPN открывает диагностику: отсутствие исходной сети, отсутствие разрешения, ожидание подтверждения сервера, повторное подключение или подтверждённая активность WireGuard. Это не проверка общего интернет-доступа и не kill switch.
- Повторные попытки запуска упавшего туннеля ограничены 2–60 секундами и не сбрасываются просто после создания TUN. Сброс после подтверждённой активности peer. Принудительный перезапуск живого туннеля при устаревшем handshake не выполняется.
- GitHub Actions запускает сборку, тесты и проверки для ветки `development/0.1.6`. Результат APK: `VPN-Radar-0.1.6-TV-debug`.
- Проверка на Xiaomi Mi Box S: обновление с сохранением профиля при той же подписи, подключение, YouTube, выключение/включение Wi-Fi, восстановление, отключение по кнопке. Не удалять рабочий APK и профиль ради тестирования.
- Следом: общая панель управления и регистрация Android, Android TV, iOS/iPadOS, tvOS, macOS, Windows. Клиенты Apple и Windows пока не реализованы.
