#!/usr/bin/env bash
set -euo pipefail

if [[ "${EUID}" -ne 0 ]]; then
  echo "Run as root." >&2
  exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
NGINX_CONF_SOURCE="$SCRIPT_DIR/nginx-activemq.conf"
NGINX_CONF_TARGET="/etc/nginx/conf.d/activemq-http.conf"

if [[ ! -f "$NGINX_CONF_SOURCE" ]]; then
  echo "Missing nginx template: $NGINX_CONF_SOURCE" >&2
  exit 1
fi

if ! command -v curl >/dev/null 2>&1; then
  yum install -y curl
fi

HTTP_CODE="$(curl -sS -o /dev/null -w '%{http_code}' "http://127.0.0.1:8161/" || true)"
if [[ "$HTTP_CODE" != "200" && "$HTTP_CODE" != "401" ]]; then
  echo "ActiveMQ web console is not reachable on http://127.0.0.1:8161/ (HTTP $HTTP_CODE)" >&2
  exit 1
fi

if systemctl is-active --quiet firewalld; then
  firewall-cmd --permanent --add-service=http
  firewall-cmd --permanent --add-port=61613/tcp
  firewall-cmd --permanent --add-forward-port=port=80:proto=tcp:toport=8161
  firewall-cmd --reload
  echo "Server A setup complete via firewalld port forwarding."
  echo "ActiveMQ console should now be reachable at http://$(hostname -I | awk '{print $1}')/"
  echo "STOMP port 61613/tcp has been opened in firewalld."
  exit 0
fi

if yum list available nginx >/dev/null 2>&1; then
  yum install -y nginx
  install -m 0644 "$NGINX_CONF_SOURCE" "$NGINX_CONF_TARGET"
  nginx -t
  systemctl enable --now nginx
  systemctl reload nginx
  echo "Server A setup complete via nginx."
  echo "ActiveMQ console should now be reachable at http://$(hostname -I | awk '{print $1}')/"
  echo "Remember to open 80/tcp and 61613/tcp if you are not using firewalld."
  exit 0
fi

echo "firewalld is not active and nginx is unavailable from yum." >&2
echo "Use http://$(hostname -I | awk '{print $1}'):8161/ directly, or install a reverse proxy manually." >&2
exit 1
