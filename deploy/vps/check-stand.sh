#!/usr/bin/env bash
# Checks the public stand from outside, the way a phone in the hall sees it:
#   deploy/vps/check-stand.sh <DEMO_DOMAIN> <DEMO_ACCESS_KEY>
# Valid certificate, the app only with the key of the QR link, free demo clients, every internal port closed.
set -uo pipefail

DOMAIN="${1:?usage: deploy/vps/check-stand.sh <DEMO_DOMAIN> <DEMO_ACCESS_KEY>}"
KEY="${2:?usage: deploy/vps/check-stand.sh <DEMO_DOMAIN> <DEMO_ACCESS_KEY>}"
INTERNAL_PORTS=(3000 4317 4318 5432 6379 8000 8080 8081 8082 8083 8084 8085 8086 8087 8090 9092)
failures=0

check() {
  local description="$1" expected="$2" actual="$3"
  if [[ "$actual" == "$expected" ]]; then
    echo "ok    $description"
  else
    echo "FAIL  $description: expected $expected, got $actual"
    failures=$((failures + 1))
  fi
}

status() {
  curl --silent --output /dev/null --write-out '%{http_code}' --max-time 15 "$@"
}

check "HTTPS certificate is trusted, page without the key is refused" 403 "$(status "https://$DOMAIN/")"
check "API without the key is refused" 403 "$(status "https://$DOMAIN/api/v1/demo/clients")"
check "QR link stores the key and opens the app" 303 "$(status "https://$DOMAIN/?k=$KEY")"
check "app opens with the key" 200 "$(status --cookie "demo_access=$KEY" "https://$DOMAIN/")"
check "HTTP is redirected to HTTPS" 308 "$(status "http://$DOMAIN/")"

clients="$(curl --silent --max-time 30 --cookie "demo_access=$KEY" "https://$DOMAIN/api/v1/demo/clients")"
total="$(grep -o '"clientId"' <<<"$clients" | wc -l)"
busy="$(grep -o '"busy":true' <<<"$clients" | wc -l)"
echo "info  demo clients: $total, busy now: $busy"
[[ "$total" -gt 0 ]] || { echo "FAIL  no demo clients: $clients"; failures=$((failures + 1)); }

for port in "${INTERNAL_PORTS[@]}"; do
  if timeout 3 bash -c "</dev/tcp/$DOMAIN/$port" 2>/dev/null; then
    check "port $port closed" closed open
  fi
done
echo "ok    internal ports checked: ${INTERNAL_PORTS[*]}"

[[ "$failures" -eq 0 ]] && echo "Stand is ready" || echo "$failures check(s) failed"
exit "$failures"
