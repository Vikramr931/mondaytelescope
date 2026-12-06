#!/usr/bin/env bash
# Tests checkout and order history in order-service:
#   AC-5 duplicate submit, AC-6 price change after checkout, AC-7 order ownership.
# Needs order-service (8084), catalog-service (8081) and user-service (8083) running.
# There is no delete-order API, so every run leaves a few orders for the two test customers. To clean up (dev only):
#   docker exec -it mt-postgres psql -U mt -d orders_db -c "delete from idempotency_keys; delete from orders;"
# Usage: ./scripts/test-checkout.sh

DIR=$(cd "$(dirname "$0")" && pwd)
source "$DIR/lib.sh"

ORDERS=${ORDER_URL:-http://localhost:8084}
CATALOG=${CATALOG_URL:-http://localhost:8081}

section "Pre-flight"
preflight "$ORDERS"
preflight "$CATALOG"
setup_auth     # every call below acts as admin unless a check says otherwise

RUN_ID=$(date +%s)
NAME="MT Checkout Test Tee $RUN_ID"

# first_id: prints the first "id":"<uuid>" found on stdin
first_id() { grep -o '"id":"[0-9a-f-]\{36\}"' | head -1 | cut -d'"' -f4; }
# count_orders_of customer|customer2: how many orders that customer has
count_orders_of() {
  set_identity "$1"
  call GET "$ORDERS/orders"
  echo "$BODY" | grep -o '"status":"' | wc -l | tr -d ' '
}
new_key() { uuidgen | tr 'A-Z' 'a-z'; }

# ------------------------------------------------------------------- test data
section "Test data: a product with 3 SKUs (as admin)"

check_as admin "create product" 201 POST "$CATALOG/products" \
  "{\"name\":\"$NAME\",\"category\":\"TSHIRT\",\"skus\":[{\"size\":\"M\",\"color\":\"Black\",\"price\":999.00},{\"size\":\"L\",\"color\":\"Black\",\"price\":1499.50},{\"size\":\"XL\",\"color\":\"Black\",\"price\":2000.00}]}"
PRODUCT_ID=$(json_ids | sed -n '1p')
SKU1=$(json_ids | sed -n '2p')
SKU2=$(json_ids | sed -n '3p')
SKU3=$(json_ids | sed -n '4p')
if [ -z "$PRODUCT_ID" ] || [ -z "$SKU1" ] || [ -z "$SKU2" ] || [ -z "$SKU3" ]; then
  echo "${RED}Could not read ids from the create response. Stopping.${RESET}"
  exit 1
fi
echo "  product=$PRODUCT_ID skus=$SKU1 (999.00), $SKU2 (1499.50), $SKU3 (2000.00)"

check_as customer  "reset: empty customer 1 cart" 204 DELETE "$ORDERS/cart"
check_as customer2 "reset: empty customer 2 cart" 204 DELETE "$ORDERS/cart"

# -------------------------------------------------------------------- security
section "Security: checkout and orders are for customers only"

KS="security-test-$RUN_ID"
check_as_with_header nobody  "Idempotency-Key: $KS" "checkout without a token" 401 POST "$ORDERS/checkout"
check_as_with_header garbage "Idempotency-Key: $KS" "checkout with a garbage token" 401 POST "$ORDERS/checkout"
check_as_with_header forged  "Idempotency-Key: $KS" "checkout with a forged token" 401 POST "$ORDERS/checkout"
check_as_with_header admin   "Idempotency-Key: $KS" "admin cannot check out" 403 POST "$ORDERS/checkout"
check_as nobody  "order list without a token" 401 GET "$ORDERS/orders"
check_as forged  "order list with a forged token" 401 GET "$ORDERS/orders"
check_as admin   "admin has no order list" 403 GET "$ORDERS/orders"
check_as nobody  "one order without a token" 401 GET "$ORDERS/orders/$(new_key)"
check_as admin   "admin cannot read an order" 403 GET "$ORDERS/orders/$(new_key)"

# ------------------------------------------------------------------ validation
section "Checkout: request rules (as customer 1)"

check_as customer "missing Idempotency-Key header" 400 POST "$ORDERS/checkout"
check_as_with_header customer "Idempotency-Key: short" "key shorter than 8 characters" 400 POST "$ORDERS/checkout"
check_as_with_header customer "Idempotency-Key: has spaces in it" "key with spaces" 400 POST "$ORDERS/checkout"
check_as_with_header customer "Idempotency-Key: $(printf 'a%.0s' $(seq 1 101))" "key longer than 100 characters" 400 POST "$ORDERS/checkout"
check_as_with_header customer "Idempotency-Key: empty-$RUN_ID" "checkout with an empty cart" 409 POST "$ORDERS/checkout"
has   "message says the cart is empty" "cart is empty"

# --------------------------------------------------------- the happy path
section "Checkout: success (as customer 1)"

set_identity customer
check "add SKU 1 x 2" 200 PUT "$ORDERS/cart/items/$SKU1" '{"quantity":2}'
check "add SKU 2 x 1" 200 PUT "$ORDERS/cart/items/$SKU2" '{"quantity":1}'
has   "cart total is 3497.50" '"total":3497.50'

BEFORE=$(count_orders_of customer)
set_identity customer
K1=$(new_key)
check_with_header "Idempotency-Key: $K1" "checkout" 202 POST "$ORDERS/checkout"
O1=$(json_field id)
echo "  order 1 = $O1"
has        "status is PENDING (stock and payment come in Milestone 6)" '"status":"PENDING"'
has        "no cancel reason" '"cancelReason":null'
has        "currency is INR" '"currency":"INR"'
has        "total is 3497.50" '"total":3497.50'
has        "line 1 has the product name" "$NAME"
has        "line 1 has the price at checkout" '"unitPrice":999.00'
has        "line 1 total is 1998.00" '"lineTotal":1998.00'
has        "line 2 has the price at checkout" '"unitPrice":1499.50'
has_header "Location points to the new order" Location "/orders/$O1"
has_header "first call is not a replay" Idempotent-Replayed false
check "the cart was emptied by the checkout" 200 GET "$ORDERS/cart"
has   "no items left" '"items":[]'
AFTER=$(count_orders_of customer)
[ "$AFTER" = "$((BEFORE + 1))" ] && pass "exactly one order was created" || fail "orders went from $BEFORE to $AFTER, expected +1"

# ----------------------------------------------------------- AC-5 duplicate submit
section "AC-5: submitting the same checkout twice (as customer 1)"

set_identity customer
check_with_header "Idempotency-Key: $K1" "same key again" 202 POST "$ORDERS/checkout"
[ "$(json_field id)" = "$O1" ] && pass "returns the same order id" || fail "order id changed: $(json_field id) instead of $O1"
has_header "marked as a replay" Idempotent-Replayed true
has        "same total" '"total":3497.50'
AFTER=$(count_orders_of customer)
[ "$AFTER" = "$((BEFORE + 1))" ] && pass "still exactly one order" || fail "orders went from $BEFORE to $AFTER, expected +1"

set_identity customer
check "customer fills the cart again" 200 PUT "$ORDERS/cart/items/$SKU1" '{"quantity":1}'
check_with_header "Idempotency-Key: $K1" "old key with a different cart" 202 POST "$ORDERS/checkout"
[ "$(json_field id)" = "$O1" ] && pass "still returns the ORIGINAL order" || fail "got a different order: $(json_field id)"
check "cart" 200 GET "$ORDERS/cart"
has   "a replay does not touch the new cart" "\"skuId\":$SKU1"

K2=$(new_key)
check_with_header "Idempotency-Key: $K2" "a NEW key creates a NEW order" 202 POST "$ORDERS/checkout"
O2=$(json_field id)
[ -n "$O2" ] && [ "$O2" != "$O1" ] && pass "order 2 ($O2) is different from order 1" || fail "expected a new order id, got '$O2'"
has_header "not a replay" Idempotent-Replayed false
has   "order 2 total is 999.00" '"total":999.00'
check "cart emptied again" 200 GET "$ORDERS/cart"
has   "no items left" '"items":[]'

# ---------------------------------------------------- AC-5 at the same moment
section "AC-5: ten identical checkouts at the same moment (as customer 1)"

set_identity customer
check "add SKU 1 x 1" 200 PUT "$ORDERS/cart/items/$SKU1" '{"quantity":1}'
BEFORE_PAR=$(count_orders_of customer)
K4=$(new_key)

for i in $(seq 1 10); do
  (
    code=$(curl -s -o "$TMP/par_$i.body" -D "$TMP/par_$i.hdr" -w '%{http_code}' -X POST "$ORDERS/checkout" \
           -H "Authorization: Bearer $CUSTOMER_TOKEN" -H "Idempotency-Key: $K4")
    echo "$code" > "$TMP/par_$i.code"
  ) &
done
wait

ACCEPTED=$(cat "$TMP"/par_*.code | grep -c '^202$')
DISTINCT_IDS=$(for i in $(seq 1 10); do first_id < "$TMP/par_$i.body"; done | sort -u | wc -l | tr -d ' ')
FRESH=$(grep -il '^idempotent-replayed: false' "$TMP"/par_*.hdr | wc -l | tr -d ' ')
REPLAYS=$(grep -il '^idempotent-replayed: true' "$TMP"/par_*.hdr | wc -l | tr -d ' ')
O4=$(first_id < "$TMP/par_1.body")
echo "  results: ${ACCEPTED} x 202, ${DISTINCT_IDS} distinct order id(s), ${FRESH} real checkout(s), ${REPLAYS} replay(s)"
[ "$ACCEPTED" = "10" ]     && pass "all ten requests were accepted" || fail "expected 10 x 202, got $ACCEPTED"
[ "$DISTINCT_IDS" = "1" ]  && pass "all ten returned the same order id" || fail "expected 1 distinct order id, got $DISTINCT_IDS"
[ "$FRESH" = "1" ]         && pass "exactly one request did the real work" || fail "expected 1 real checkout, got $FRESH"
[ "$REPLAYS" = "9" ]       && pass "the other nine were replays" || fail "expected 9 replays, got $REPLAYS"
AFTER_PAR=$(count_orders_of customer)
[ "$AFTER_PAR" = "$((BEFORE_PAR + 1))" ] && pass "exactly one order exists for the ten requests" || fail "orders went from $BEFORE_PAR to $AFTER_PAR, expected +1"
set_identity customer
check "cart after the race" 200 GET "$ORDERS/cart"
has   "cart is empty" '"items":[]'

# ------------------------------------------------------------- AC-6 price change
section "AC-6: the order keeps the price from checkout (as customer 1)"

set_identity customer
check "add SKU 2 (1499.50) x 1" 200 PUT "$ORDERS/cart/items/$SKU2" '{"quantity":1}'
K3=$(new_key)
check_with_header "Idempotency-Key: $K3" "checkout" 202 POST "$ORDERS/checkout"
O3=$(json_field id)
has "order 3 total is 1499.50" '"total":1499.50'

check_as admin "admin raises the price of SKU 2 to 1999.00" 200 PUT "$CATALOG/skus/$SKU2/price" '{"price":1999.00}'
check_as customer "read order 3 after the price change" 200 GET "$ORDERS/orders/$O3"
has   "unit price is still 1499.50" '"unitPrice":1499.50'
has   "total is still 1499.50" '"total":1499.50'
lacks "the new price appears nowhere in the order" '1999.00'

check_as customer "a new cart line uses the current price" 200 PUT "$ORDERS/cart/items/$SKU2" '{"quantity":1}'
has   "cart shows the new price 1999.00" '"unitPrice":1999.00'
check_as customer "remove that line again" 204 DELETE "$ORDERS/cart/items/$SKU2"

check_as admin "admin deletes SKU 2 from the catalog" 204 DELETE "$CATALOG/products/$PRODUCT_ID/skus/$SKU2"
check_as customer "read order 3 after the SKU is gone" 200 GET "$ORDERS/orders/$O3"
has   "the order still shows the product name" "$NAME"
has   "the order still shows the size" '"size":"L"'
has   "the order still shows the price" '"unitPrice":1499.50'

# --------------------------------------------------------- unavailable items
section "Checkout: an item removed from the catalog blocks the checkout (as customer 1)"

set_identity customer
check "add SKU 1 x 1" 200 PUT "$ORDERS/cart/items/$SKU1" '{"quantity":1}'
check "add SKU 3 x 1" 200 PUT "$ORDERS/cart/items/$SKU3" '{"quantity":1}'
check_as admin "admin deletes SKU 3 from the catalog" 204 DELETE "$CATALOG/products/$PRODUCT_ID/skus/$SKU3"
BEFORE_BLOCKED=$(count_orders_of customer)
check_as_with_header customer "Idempotency-Key: $(new_key)" "checkout is refused" 409 POST "$ORDERS/checkout"
has   "the message names the unavailable SKU" "$SKU3"
AFTER_BLOCKED=$(count_orders_of customer)
[ "$AFTER_BLOCKED" = "$BEFORE_BLOCKED" ] && pass "no order was created" || fail "orders went from $BEFORE_BLOCKED to $AFTER_BLOCKED"
check_as customer "cart after the refused checkout" 200 GET "$ORDERS/cart"
has   "the available item is still in the cart" "\"skuId\":$SKU1"
has   "the unavailable item is still in the cart" "\"skuId\":$SKU3"
check_as customer "remove the unavailable item" 204 DELETE "$ORDERS/cart/items/$SKU3"
check_as customer "empty the cart" 204 DELETE "$ORDERS/cart"

# ------------------------------------------------- keys belong to one customer
section "The same key from another customer is a different checkout (as customer 2)"

set_identity customer2
check "customer 2 adds SKU 1 x 1" 200 PUT "$ORDERS/cart/items/$SKU1" '{"quantity":1}'
check_with_header "Idempotency-Key: $K1" "customer 2 uses customer 1's key" 202 POST "$ORDERS/checkout"
O5=$(json_field id)
[ -n "$O5" ] && [ "$O5" != "$O1" ] && pass "customer 2 got their own new order, not customer 1's" || fail "customer 2 received order '$O5' (customer 1's order is $O1)"
has_header "it was a real checkout, not a replay" Idempotent-Replayed false

# --------------------------------------------------------- AC-7 ownership
section "AC-7: customers can only see their own orders"

check_as customer2 "customer 2 reads customer 1's order" 404 GET "$ORDERS/orders/$O1"
has   "the answer does not reveal that the order exists" "not found"
check_as customer2 "customer 2 reads customer 1's order 3" 404 GET "$ORDERS/orders/$O3"
check_as customer2 "customer 2 reads their own order" 200 GET "$ORDERS/orders/$O5"
check_as customer  "customer 1 reads customer 2's order" 404 GET "$ORDERS/orders/$O5"
check_as customer  "an order id that does not exist" 404 GET "$ORDERS/orders/$(new_key)"
check_as customer  "an order id that is not a UUID" 400 GET "$ORDERS/orders/abc"
check_as customer2 "customer 2's list" 200 GET "$ORDERS/orders"
has   "contains customer 2's order" "$O5"
lacks "does not contain customer 1's order 1" "$O1"
lacks "does not contain customer 1's order 4" "$O4"
check_as customer  "customer 1's list" 200 GET "$ORDERS/orders"
lacks "does not contain customer 2's order" "$O5"

# ------------------------------------------------------------------- history
section "Order history (as customer 1)"

check_as customer "list orders" 200 GET "$ORDERS/orders"
has   "contains order 1" "$O1"
has   "contains order 2" "$O2"
has   "contains order 3" "$O3"
has   "contains order 4" "$O4"
# Orders were created in this sequence: O1, O2, O4 (the parallel test), O3 (the price test).
# "Newest first" therefore means the list shows O3, O4, O2, O1 in that order.
ORDER_IDS=$(echo "$BODY" | grep -o '"id":"[0-9a-f-]\{36\}"' | cut -d'"' -f4)
position_of() { echo "$ORDER_IDS" | grep -n "^$1$" | head -1 | cut -d: -f1; }
P3=$(position_of "$O3"); P4=$(position_of "$O4"); P2=$(position_of "$O2"); P1=$(position_of "$O1")
echo "  positions in the list: order 3 = $P3, order 4 = $P4, order 2 = $P2, order 1 = $P1"
if [ -n "$P3" ] && [ -n "$P4" ] && [ -n "$P2" ] && [ -n "$P1" ] && [ "$P3" -lt "$P4" ] && [ "$P4" -lt "$P2" ] && [ "$P2" -lt "$P1" ]; then
  pass "orders are listed newest first (order 3, then 4, then 2, then 1)"
else
  fail "orders are not newest first: positions are 3=$P3, 4=$P4, 2=$P2, 1=$P1"
fi
has   "orders carry their items" '"productName":'
check_as customer "read order 1 directly" 200 GET "$ORDERS/orders/$O1"
has   "order 1 is still 3497.50" '"total":3497.50'
has   "order 1 is still PENDING" '"status":"PENDING"'

# --------------------------------------------------------------------- cleanup
section "Cleanup"

check_as customer  "empty customer 1 cart" 204 DELETE "$ORDERS/cart"
check_as customer2 "empty customer 2 cart" 204 DELETE "$ORDERS/cart"
check_as admin "delete the test product from the catalog" 204 DELETE "$CATALOG/products/$PRODUCT_ID"

finish
