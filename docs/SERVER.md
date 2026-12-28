# Собственный сервер WireGuard
Бюджет: 3000 ₽. Покупки не совершены. Для стартового теста ориентир по лимиту расходов — до 500–1000 ₽ в месяц за небольшой VPS с публичным IPv4, UDP и Ubuntu LTS; конкретные тарифы нужно перепроверить у провайдера. Остальное — резерв. Не оплачивайте VPS, пока не проверили допустимые способы оплаты и условия использования.

## Настройка
Предполагается выделенный чистый VPS под вашим контролем. Установите Ubuntu 24.04 LTS, войдите через SSH, обновите пакеты и установите WireGuard:
```sh
sudo apt update
sudo apt install wireguard
sudo install -d -m 700 /etc/wireguard
sudo sh -c 'umask 077; wg genkey > /etc/wireguard/server.key; wg pubkey < /etc/wireguard/server.key > /etc/wireguard/server.pub'
```
Отдельно на доверенном устройстве создайте клиентскую пару командой `wg genkey` и `wg pubkey`; серверу передайте только публичный ключ клиента. Узнайте имя внешнего интерфейса VPS (`ip route show default`). Включите IPv4 forwarding, а затем настройте /etc/wireguard/wg0.conf (права 600):
```ini
[Interface]
Address = 10.77.0.1/24
ListenPort = 51820
PrivateKey = SERVER_PRIVATE_KEY
PostUp = iptables -A FORWARD -i %i -o WAN_INTERFACE -j ACCEPT; iptables -A FORWARD -i WAN_INTERFACE -o %i -m conntrack --ctstate RELATED,ESTABLISHED -j ACCEPT; iptables -t nat -A POSTROUTING -s 10.77.0.0/24 -o WAN_INTERFACE -j MASQUERADE
PostDown = iptables -D FORWARD -i %i -o WAN_INTERFACE -j ACCEPT; iptables -D FORWARD -i WAN_INTERFACE -o %i -m conntrack --ctstate RELATED,ESTABLISHED -j ACCEPT; iptables -t nat -D POSTROUTING -s 10.77.0.0/24 -o WAN_INTERFACE -j MASQUERADE

[Peer]
PublicKey = CLIENT_PUBLIC_KEY
AllowedIPs = 10.77.0.2/32
```
Замените все заглушки, в том числе WAN_INTERFACE, на реальные значения. Разрешите входящий UDP 51820 в firewall провайдера и ОС; сохраните разрешённый SSH, не отключайте firewall целиком. Если конфигурация firewall управляется другим сервисом, согласуйте правила с ним. Включите маршрутизацию IPv4:
```sh
echo 'net.ipv4.ip_forward=1' | sudo tee /etc/sysctl.d/90-wireguard.conf
sudo sysctl --system
sudo systemctl enable --now wg-quick@wg0
sudo wg show
```

Создайте на доверенном устройстве клиентский .conf:
```ini
[Interface]
PrivateKey = CLIENT_PRIVATE_KEY
Address = 10.77.0.2/32, fd77::2/128
DNS = 1.1.1.1

[Peer]
PublicKey = SERVER_PUBLIC_KEY
Endpoint = SERVER_PUBLIC_IP:51820
AllowedIPs = 0.0.0.0/0, ::/0
PersistentKeepalive = 25
```
IPv6 направляется в туннель, но предложенный сервер не маршрутизирует его: IPv6-сайты без IPv4 не заработают. Для полноценной IPv6-сети потребуется отдельная настройка. Проверьте DNS, IPv4/IPv6 и доступность сервера перед использованием. Импортируйте файл в VPN Radar, не отправляя ключи в публичный GitHub. Клиенту и серверу нужны разные приватные ключи. Для нового устройства создайте отдельную пару ключей и IP.
