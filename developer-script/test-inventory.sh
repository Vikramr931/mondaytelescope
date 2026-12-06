#!/usr/bin/env bash
# Tests every inventory-service API, including who may call what.
# Needs inventory-service (8082) and user-service (8083) running.
# It uses made-up SKU ids, because inventory has its own database and never reads the catalog.
# Usage: ./scripts/test-inventory.sh

DIR=$(cd "$(dirname "$0")" && pwd)
source "$DIR/lib.sh"

INVENTORY=${INVENTORY_URL:-http://localhost:8082}

section "Pre-flight"
preflight "$INVENTORY"
setup_auth     # every call below acts as admin unless a check says otherwise

# High, run-specific ids so the test never touches real stock rows.
RUN_ID=$(date +%s)
SKU_A=$((900000000 + RUN_ID % 100000000))
SKU_B=$((SKU_A + 1))
UNKNOWN_SKU=$((SKU_A + 5000))
echo "  test SKUs: A=$SKU_A B=$SKU_B unknown=$UNKNOWN_SKU"

# ------------------------------------------------------------------------ stock
section "Stock: set and read (as admin)"

check "stock of a SKU with no record" 404 GET "$INVENTORY/stock/$SKU_A"
check "set stock to 5" 200 PUT "$INVENTORY/stock/$SKU_A" '{"available":5}'
has   "available is 5" '"available":5'
has   "reserved starts at 0" '"reserved":0'
check "get stock" 200 GET "$INVENTORY/stock/$SKU_A"
has   "get returns the same values" '"available":5'
check "negative stock is rejected" 400 PUT "$INVENTORY/stock/$SKU_A" '{"available":-5}'
check "stock after the rejected request" 200 GET "$INVENTORY/stock/$SKU_A"
has   "rejected request changed nothing" '"available":5'
check "overwrite stock to 8" 200 PUT "$INVENTORY/stock/$SKU_A" '{"available":8}'
has   "available is now 8" '"available":8'
check "set stock back to 5" 200 PUT "$INVENTORY/stock/$SKU_A" '{"available":5}'

# ------------------------------------------------------------------- security
section "Security: every stock and reservation endpoint is admin-only"

ORDER_S=$(uuidgen | tr 'A-Z' 'a-z')
for who in nobody customer forged garbage; do
  case "$who" in
    customer) expected=403 ;;
    *)        expected=401 ;;
  esac
  echo "  -- as: $who (expecting $expected)"
  check_as "$who" "$who: read stock" "$expected" GET "$INVENTORY/stock/$SKU_A"
  check_as "$who" "$who: set stock" "$expected" PUT "$INVENTORY/stock/$SKU_A" '{"available":99}'
  check_as "$who" "$who: reserve" "$expected" POST "$INVENTORY/internal/reservations" \
    "{\"orderId\":\"$ORDER_S\",\"skuId\":$SKU_A,\"quantity\":1}"
  check_as "$who" "$who: release" "$expected" POST "$INVENTORY/internal/reservations/release" \
    "{\"orderId\":\"$ORDER_S\",\"skuId\":$SKU_A}"
  check_as "$who" "$who: delete stock" "$expected" DELETE "$INVENTORY/stock/$SKU_A"
done

check_as nobody "health endpoint is public" 200 GET "$INVENTORY/actuator/health"
check "stock after all the rejected calls" 200 GET "$INVENTORY/stock/$SKU_A"
has   "nothing was changed (available still 5)" '"available":5'
has   "nothing was reserved (reserved still 0)" '"reserved":0'

# ------------------------------------------------------------ reserve / release
section "Reserve and release (as admin)"

ORDER_A=$(uuidgen | tr 'A-Z' 'a-z')
check "reserve 2 units" 200 POST "$INVENTORY/internal/reservations" \
  "{\"orderId\":\"$ORDER_A\",\"skuId\":$SKU_A,\"quantity\":2}"
has   "reservation status is RESERVED" '"status":"RESERVED"'
check "get stock after reserve" 200 GET "$INVENTORY/stock/$SKU_A"
has   "available dropped to 3" '"available":3'
has   "reserved rose to 2" '"reserved":2'

check "same reserve again (idempotent)" 200 POST "$INVENTORY/internal/reservations" \
  "{\"orderId\":\"$ORDER_A\",\"skuId\":$SKU_A,\"quantity\":2}"
check "get stock after duplicate reserve" 200 GET "$INVENTORY/stock/$SKU_A"
has   "stock not reserved twice (available)" '"available":3'
has   "stock not reserved twice (reserved)" '"reserved":2'

ORDER_B=$(uuidgen | tr 'A-Z' 'a-z')
check "reserve more than available" 409 POST "$INVENTORY/internal/reservations" \
  "{\"orderId\":\"$ORDER_B\",\"skuId\":$SKU_A,\"quantity\":10}"
check "reserve quantity above the limit of 10" 400 POST "$INVENTORY/internal/reservations" \
  "{\"orderId\":\"$ORDER_B\",\"skuId\":$SKU_A,\"quantity\":11}"
check "reserve quantity 0" 400 POST "$INVENTORY/internal/reservations" \
  "{\"orderId\":\"$ORDER_B\",\"skuId\":$SKU_A,\"quantity\":0}"
check "reserve unknown SKU" 404 POST "$INVENTORY/internal/reservations" \
  "{\"orderId\":\"$ORDER_B\",\"skuId\":$UNKNOWN_SKU,\"quantity\":1}"
check "reserve with missing orderId" 400 POST "$INVENTORY/internal/reservations" \
  "{\"skuId\":$SKU_A,\"quantity\":1}"
check "reserve with an invalid orderId" 400 POST "$INVENTORY/internal/reservations" \
  "{\"orderId\":\"not-a-uuid\",\"skuId\":$SKU_A,\"quantity\":1}"
check "stock after the failed reserves" 200 GET "$INVENTORY/stock/$SKU_A"
has   "failed reserves changed nothing" '"available":3'
has   "failed reserves left reserved untouched" '"reserved":2'

check "release the reservation (compensation)" 200 POST "$INVENTORY/internal/reservations/release" \
  "{\"orderId\":\"$ORDER_A\",\"skuId\":$SKU_A}"
has   "status is RELEASED" '"status":"RELEASED"'
check "stock after release" 200 GET "$INVENTORY/stock/$SKU_A"
has   "available is back to 5" '"available":5'
has   "reserved is back to 0" '"reserved":0'
check "release twice (idempotent)" 200 POST "$INVENTORY/internal/reservations/release" \
  "{\"orderId\":\"$ORDER_A\",\"skuId\":$SKU_A}"
check "stock after duplicate release" 200 GET "$INVENTORY/stock/$SKU_A"
has   "stock not released twice" '"available":5'
check "release a reservation that does not exist" 404 POST "$INVENTORY/internal/reservations/release" \
  "{\"orderId\":\"$ORDER_B\",\"skuId\":$SKU_A}"
check "release with missing skuId" 400 POST "$INVENTORY/internal/reservations/release" \
  "{\"orderId\":\"$ORDER_A\"}"

# ---------------------------------------------------------------- the last item
section "The last-item race (10 parallel buyers, stock of 1)"

check "set stock of SKU B to 1" 200 PUT "$INVENTORY/stock/$SKU_B" '{"available":1}'

for i in $(seq 1 10); do
  oid=$(uuidgen | tr 'A-Z' 'a-z')
  echo "$oid" > "$TMP/race_$i.order"
  (
    code=$(curl -s -o "$TMP/race_$i.body" -w '%{http_code}' -X POST "$INVENTORY/internal/reservations" \
           -H "Authorization: Bearer $ADMIN_TOKEN" \
           -H 'Content-Type: application/json' \
           -d "{\"orderId\":\"$oid\",\"skuId\":$SKU_B,\"quantity\":1}")
    echo "$code" > "$TMP/race_$i.code"
  ) &
done
wait

OK_COUNT=$(cat "$TMP"/race_*.code | grep -c '^200$')
CONFLICT_COUNT=$(cat "$TMP"/race_*.code | grep -c '^409$')
if [ "$VERBOSE" = "1" ]; then
  for i in $(seq 1 10); do
    echo "       ${CYAN}buyer $i -> POST $INVENTORY/internal/reservations   [as: admin token]${RESET}"
    echo "          payload:  {\"orderId\":\"$(cat "$TMP/race_$i.order")\",\"skuId\":$SKU_B,\"quantity\":1}"
    echo "       ${CYAN}<- $(cat "$TMP/race_$i.code")${RESET}"
    echo "          response: $(cut_text "$(cat "$TMP/race_$i.body")")"
  done
fi
echo "  results: ${OK_COUNT} accepted, ${CONFLICT_COUNT} rejected with 409"
[ "$OK_COUNT" = "1" ]       && pass "exactly one buyer got the last item" || fail "expected exactly 1 success, got $OK_COUNT"
[ "$CONFLICT_COUNT" = "9" ] && pass "the other nine were rejected"        || fail "expected 9 conflicts, got $CONFLICT_COUNT"

check "stock after the race" 200 GET "$INVENTORY/stock/$SKU_B"
has   "available is exactly 0, never negative" '"available":0'
has   "reserved is exactly 1" '"reserved":1'

WINNER=""
for f in "$TMP"/race_*.code; do
  if [ "$(cat "$f")" = "200" ]; then WINNER=$(cat "${f%.code}.order"); fi
done

# ----------------------------------------------------------------- delete stock
section "Delete stock (as admin)"

check "cannot delete stock with an active reservation" 409 DELETE "$INVENTORY/stock/$SKU_B"
check "stock still exists after the rejected delete" 200 GET "$INVENTORY/stock/$SKU_B"
check "release the winning reservation" 200 POST "$INVENTORY/internal/reservations/release" \
  "{\"orderId\":\"$WINNER\",\"skuId\":$SKU_B}"
check "delete stock after release" 204 DELETE "$INVENTORY/stock/$SKU_B"
check "deleted stock is gone" 404 GET "$INVENTORY/stock/$SKU_B"
check "delete the same stock again" 404 DELETE "$INVENTORY/stock/$SKU_B"
check "delete stock that only has released history" 204 DELETE "$INVENTORY/stock/$SKU_A"
check "stock of SKU A is gone" 404 GET "$INVENTORY/stock/$SKU_A"
check "delete stock that never existed" 404 DELETE "$INVENTORY/stock/$UNKNOWN_SKU"

finish
