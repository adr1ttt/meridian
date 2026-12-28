#!/usr/bin/env bash
# Walks through the main order flows against a running stack.
# Needs curl, jq and DEMO_USERS=true.
set -euo pipefail

API=${API:-http://localhost:8080}
STOOL=5e1f0000-0000-4000-8000-000000000019
SUNDIAL=5e1f0000-0000-4000-8000-000000000008
ADDRESS='{"name":"Demo Customer","line1":"1 Harbour Street","city":"Lisbon","postcode":"1100-001","country":"Portugal"}'

pass() { printf '  ok    %s\n' "$1"; }
fail() { printf '  FAIL  %s\n' "$1"; exit 1; }
expect() { [ "$2" = "$3" ] && pass "$1" || fail "$1: expected '$3', got '$2'"; }

request() { # method path body [extra curl args]
  local method=$1 path=$2 body=$3; shift 3
  curl -sS -X "$method" "$API$path" -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
    ${body:+-d "$body"} "$@"
}
login() {
  curl -sSf "$API/api/auth/login" -H 'Content-Type: application/json' \
    -d "{\"email\":\"$1\",\"password\":\"meridian-demo\"}" | jq -r .tokens.accessToken
}
available() { curl -sS "$API/api/inventory?ids=$1" | jq '.[0].available'; }
place() { request POST /api/orders "{\"items\":[{\"productId\":\"$1\",\"quantity\":$2}],\"address\":$ADDRESS}" -H "Idempotency-Key: $3"; }
pay() { request POST "/api/payments/$1" "{\"cardToken\":\"$2\"}" -H "Idempotency-Key: $3"; }
wait_for() { # order status
  for _ in $(seq 60); do
    local status; status=$(request GET "/api/orders/$1" '' | jq -r .status)
    [ "$status" = "$2" ] && return 0
    sleep 0.25
  done
  fail "order $1 stayed $status, wanted $2"
}

TOKEN=$(login customer@meridian.test)
run=$(date +%s)

echo 'Paid order'
before=$(available $STOOL)
order=$(place $STOOL 2 "paid-$run" | jq -r .id)
wait_for "$order" AWAITING_PAYMENT
expect 'stock is held while unpaid' "$(available $STOOL)" $((before - 2))
expect 'same checkout twice gives one order' "$(place $STOOL 2 "paid-$run" | jq -r .id)" "$order"
expect 'same key with another cart is refused' "$(place $STOOL 1 "paid-$run" | jq -r .code)" idempotency_key_reused
for _ in 1 2 3 4 5; do pay "$order" tok_visa "click-$run" > /dev/null & done; wait
wait_for "$order" CONFIRMED
expect 'five clicks make one charge' "$(request GET "/api/payments/$order" '' | jq '[.attempts[] | select(.status == "SUCCEEDED")] | length')" 1
expect 'another key cannot pay again' "$(pay "$order" tok_visa "again-$run" | jq -r .code)" already_paid
expect 'invoice was issued' "$(request GET "/api/orders/$order" '' | jq -r '.invoice.number | startswith("INV-")')" true

echo 'Declined card'
before=$(available $STOOL)
order=$(place $STOOL 1 "declined-$run" | jq -r .id)
wait_for "$order" AWAITING_PAYMENT
for try in 1 2 3; do pay "$order" tok_declined "declined-$try-$run" > /dev/null; done
wait_for "$order" CANCELLED
sleep 1
expect 'stock is back after three declines' "$(available $STOOL)" "$before"

echo 'Cancelled by the customer'
order=$(place $STOOL 1 "cancel-$run" | jq -r .id)
wait_for "$order" AWAITING_PAYMENT
request POST "/api/orders/$order/cancel" '' > /dev/null
wait_for "$order" CANCELLED
sleep 1
expect 'stock is back after cancelling' "$(available $STOOL)" "$before"

echo 'Twenty checkouts, one unit left'
TOKEN=$(login admin@meridian.test)
held=$(request GET "/api/inventory/levels?ids=$SUNDIAL" '' | jq '.[0].reserved')
request PUT "/api/inventory/$SUNDIAL" "{\"onHand\":$((held + 1))}" > /dev/null
TOKEN=$(login customer@meridian.test)
for i in $(seq 20); do place $SUNDIAL 1 "race-$i-$run" | jq -r .id & done > "/tmp/meridian-race-$run"; wait
won=0; lost=0
while read -r id; do
  for _ in $(seq 60); do
    status=$(request GET "/api/orders/$id" '' | jq -r .status)
    [ "$status" != PENDING ] && break
    sleep 0.25
  done
  case $status in
    CANCELLED) lost=$((lost + 1)) ;;
    *) won=$((won + 1)); winner=$id ;;
  esac
done < "/tmp/meridian-race-$run"
rm -f "/tmp/meridian-race-$run"
expect 'one checkout got it' "$won" 1
expect 'the rest were told it sold out' "$lost" 19
expect 'nothing is left' "$(available $SUNDIAL)" 0
wait_for "$winner" AWAITING_PAYMENT
request POST "/api/orders/$winner/cancel" '' > /dev/null
wait_for "$winner" CANCELLED

echo 'All good.'
