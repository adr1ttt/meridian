#!/usr/bin/env bash
# Takes parts of the running stack down in the middle of an order and checks that it still finishes.
# Needs curl, jq, docker compose and DEMO_USERS=true.
set -euo pipefail
cd "$(dirname "$0")/.."

API=${API:-http://localhost:8080}
MUG=5e1f0000-0000-4000-8000-000000000013
ADDRESS='{"name":"Demo Customer","line1":"1 Harbour Street","city":"Lisbon","postcode":"1100-001","country":"Portugal"}'
TOKEN=$(curl -sSf "$API/api/auth/login" -H 'Content-Type: application/json' \
  -d '{"email":"customer@meridian.test","password":"meridian-demo"}' | jq -r .tokens.accessToken)

pass() { printf '  ok    %s\n' "$1"; }
fail() { printf '  FAIL  %s\n' "$1"; exit 1; }
status() { curl -sS "$API/api/orders/$1" -H "Authorization: Bearer $TOKEN" | jq -r .status; }
place() {
  curl -sS "$API/api/orders" -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
    -H "Idempotency-Key: $(date +%s%N)" -d "{\"items\":[{\"productId\":\"$MUG\",\"quantity\":1}],\"address\":$ADDRESS}" |
    jq -r .id
}
pay() {
  curl -sS -o /dev/null -w '%{http_code}' "$API/api/payments/$1" -H "Authorization: Bearer $TOKEN" \
    -H 'Content-Type: application/json' -H 'Idempotency-Key: pay' -d '{"cardToken":"tok_visa"}'
}
wait_for() {
  for _ in $(seq 240); do
    [ "$(status "$1")" = "$2" ] && return 0
    sleep 0.5
  done
  fail "order $1 stayed $(status "$1"), wanted $2"
}
# Whatever happens, leave the stack running.
trap 'docker compose start payment kafka redis postgres > /dev/null 2>&1' EXIT

echo 'Payment service is down'
docker compose stop payment > /dev/null 2>&1
order=$(place)
wait_for "$order" STOCK_RESERVED
pass 'the order is accepted and stock is held'
[ "$(pay "$order")" = 503 ] && pass 'paying answers 503 instead of hanging' || fail 'paying should answer 503'
docker compose start payment > /dev/null 2>&1
wait_for "$order" AWAITING_PAYMENT
pass 'the order moves on once it is back'
for _ in $(seq 40); do [ "$(pay "$order")" = 200 ] && break; sleep 0.5; done
wait_for "$order" CONFIRMED
pass 'and can be paid'

echo 'Kafka is down'
docker compose stop kafka > /dev/null 2>&1
order=$(place)
sleep 3
[ "$(status "$order")" = PENDING ] && pass 'the order waits in the outbox' || fail 'the order should be pending'
docker compose start kafka > /dev/null 2>&1
wait_for "$order" AWAITING_PAYMENT
pass 'the order moves on once it is back'
pay "$order" > /dev/null
wait_for "$order" CONFIRMED
pass 'and can be paid'

echo 'The database is down for 45 seconds right after a payment'
order=$(place)
wait_for "$order" AWAITING_PAYMENT
pay "$order" > /dev/null
docker compose stop postgres > /dev/null 2>&1
sleep 45
docker compose start postgres > /dev/null 2>&1
wait_for "$order" CONFIRMED
pass 'the paid order is still confirmed'

echo 'Redis is down'
docker compose stop redis > /dev/null 2>&1
code=$(curl -sS -o /dev/null -w '%{http_code}' "$API/api/products/tall-mug")
[ "$code" = 200 ] && pass 'the catalogue still answers, from the database' || fail "the catalogue answered $code"
docker compose start redis > /dev/null 2>&1

echo 'All good.'
