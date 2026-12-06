#!/usr/bin/env bash
# Tests order-service: the cart (checkout and orders are added in the next step).
# Needs order-service (8084), catalog-service (8081) and user-service (8083) running.
# It creates its own product in the catalog and deletes everything at the end.
# Usage: ./scripts/test-order.sh

DIR=$(cd "$(dirname "$0")" && pwd)
source "$DIR/lib.sh"

ORDERS=${ORDER_URL:-http://localhost:8084}
CATALOG=${CATALOG_URL:-http://localhost:8081}

section "Pre-flight"
preflight "$ORDERS"
preflight "$CATALOG"
setup_auth     # every call below acts as admin unless a check says otherwise

RUN_ID=$(date +%s)
NAME="MT Cart Test Tee $RUN_ID"

# start from empty carts, in case an earlier run was interrupted
check_as customer  "reset: empty customer 1 cart" 204 DELETE "$ORDERS/cart"
check_as customer2 "reset: empty customer 2 cart" 204 DELETE "$ORDERS/cart"

# ------------------------------------------------------------------- test data
section "Test data: a product in the catalog (as admin)"

check "create product with 3 SKUs" 201 POST "$CATALOG/products" \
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

# --------------------------------------------------------------------- security
section "Security: only customers have a cart"

check_as nobody   "no token" 401 GET "$ORDERS/cart"
check_as garbage  "garbage token" 401 GET "$ORDERS/cart"
check_as forged   "forged token" 401 GET "$ORDERS/cart"
check_as admin    "admin has no cart (403)" 403 GET "$ORDERS/cart"
check_as admin    "admin cannot add items" 403 PUT "$ORDERS/cart/items/$SKU1" '{"quantity":1}'
check_as nobody   "add without a token" 401 PUT "$ORDERS/cart/items/$SKU1" '{"quantity":1}'
check_as nobody   "remove without a token" 401 DELETE "$ORDERS/cart/items/$SKU1"
check_as nobody   "clear without a token" 401 DELETE "$ORDERS/cart"
check_as nobody   "health endpoint is public" 200 GET "$ORDERS/actuator/health"

# ------------------------------------------------------------------- the cart
section "Cart: empty, add, change (as customer 1)"

set_identity customer
check "a new cart is empty" 200 GET "$ORDERS/cart"
has   "currency is INR" '"currency":"INR"'
has   "no items" '"items":[]'
has   "total is 0.00" '"total":0.00'
has   "empty cart is not ready for checkout" '"readyForCheckout":false'

check "add SKU 1 x 2" 200 PUT "$ORDERS/cart/items/$SKU1" '{"quantity":2}'
has   "line shows the product name" "$NAME"
has   "line shows the size" '"size":"M"'
has   "line shows the current catalog price" '"unitPrice":999.00'
has   "quantity is 2" '"quantity":2'
has   "line total is price x quantity" '"lineTotal":1998.00'
has   "cart total is 1998.00" '"total":1998.00'
has   "cart is ready for checkout" '"readyForCheckout":true'

check "add SKU 2 x 1" 200 PUT "$ORDERS/cart/items/$SKU2" '{"quantity":1}'
has   "total is 1998.00 + 1499.50" '"total":3497.50'

check "same request again changes nothing (idempotent)" 200 PUT "$ORDERS/cart/items/$SKU2" '{"quantity":1}'
has   "total is still 3497.50" '"total":3497.50'

check "set SKU 1 to 3 (replaces the quantity, does not add)" 200 PUT "$ORDERS/cart/items/$SKU1" '{"quantity":3}'
has   "quantity is now 3, not 5" '"quantity":3'
has   "line total is 2997.00" '"lineTotal":2997.00'
has   "total is 2997.00 + 1499.50" '"total":4496.50'

check "get the cart" 200 GET "$ORDERS/cart"
has   "contains SKU 1" "\"skuId\":$SKU1"
has   "contains SKU 2" "\"skuId\":$SKU2"
has   "total survives a reload" '"total":4496.50'

# ------------------------------------------------------------------ validation
section "Cart: validation (as customer 1)"

check "quantity 0 is rejected" 400 PUT "$ORDERS/cart/items/$SKU1" '{"quantity":0}'
check "quantity 11 is rejected (limit is 10)" 400 PUT "$ORDERS/cart/items/$SKU1" '{"quantity":11}'
check "negative quantity is rejected" 400 PUT "$ORDERS/cart/items/$SKU1" '{"quantity":-1}'
check "missing quantity is rejected" 400 PUT "$ORDERS/cart/items/$SKU1" '{}'
check "quantity that is not a number is rejected" 400 PUT "$ORDERS/cart/items/$SKU1" '{"quantity":"abc"}'
check "unknown SKU is rejected" 404 PUT "$ORDERS/cart/items/999999999" '{"quantity":1}'
check "cart after the rejected requests" 200 GET "$ORDERS/cart"
has   "quantity of SKU 1 is unchanged" '"quantity":3'
has   "total is unchanged" '"total":4496.50'
lacks "the unknown SKU was not saved" '"skuId":999999999'

# -------------------------------------------------------------------- ownership
section "Cart: each customer sees only their own (customer 2)"

check_as customer2 "customer 2 starts with an empty cart" 200 GET "$ORDERS/cart"
has   "no items for customer 2" '"items":[]'
check_as customer2 "customer 2 adds SKU 1 x 1" 200 PUT "$ORDERS/cart/items/$SKU1" '{"quantity":1}'
has   "customer 2 has quantity 1" '"quantity":1'
has   "customer 2 total is 999.00" '"total":999.00'
check_as customer  "customer 1 cart is unaffected" 200 GET "$ORDERS/cart"
has   "customer 1 still has quantity 3 of SKU 1" '"quantity":3'
has   "customer 1 total is still 4496.50" '"total":4496.50'
check_as customer2 "customer 2 cannot remove customer 1's SKU 2" 404 DELETE "$ORDERS/cart/items/$SKU2"
check_as customer  "customer 1 still has SKU 2" 200 GET "$ORDERS/cart"
has   "SKU 2 is still in customer 1's cart" "\"skuId\":$SKU2"

# ---------------------------------------------------------------- price changes
section "Cart: shows the current catalog price"

check "admin raises the price of SKU 1 to 1299.00" 200 PUT "$CATALOG/skus/$SKU1/price" '{"price":1299.00}'
check_as customer "customer 1 cart after the price change" 200 GET "$ORDERS/cart"
has   "unit price is the new price" '"unitPrice":1299.00'
has   "line total uses the new price (3 x 1299.00)" '"lineTotal":3897.00'
has   "total is 3897.00 + 1499.50" '"total":5396.50'

# ----------------------------------------------------- SKU removed from catalog
section "Cart: a SKU removed from the catalog is flagged, not hidden"

check_as customer "customer 1 adds SKU 3 x 1" 200 PUT "$ORDERS/cart/items/$SKU3" '{"quantity":1}'
has   "cart is ready for checkout" '"readyForCheckout":true'
check "admin deletes SKU 3 from the catalog" 204 DELETE "$CATALOG/products/$PRODUCT_ID/skus/$SKU3"
check_as customer "cart after the SKU disappeared" 200 GET "$ORDERS/cart"
has   "the line is marked unavailable" '"available":false'
has   "the cart is no longer ready for checkout" '"readyForCheckout":false'
has   "the other lines still add up (unavailable line not counted)" '"total":5396.50'
check_as customer "customer 1 can still remove the unavailable line" 204 DELETE "$ORDERS/cart/items/$SKU3"
check_as customer "cart is ready again" 200 GET "$ORDERS/cart"
has   "ready for checkout" '"readyForCheckout":true'

# ---------------------------------------------------------------------- removing
section "Cart: remove and clear"

check_as customer "remove SKU 2" 204 DELETE "$ORDERS/cart/items/$SKU2"
check_as customer "cart after removing SKU 2" 200 GET "$ORDERS/cart"
lacks "SKU 2 is gone" "\"skuId\":$SKU2"
has   "SKU 1 is still there" "\"skuId\":$SKU1"
check_as customer "remove SKU 2 again" 404 DELETE "$ORDERS/cart/items/$SKU2"
check_as customer "clear the cart" 204 DELETE "$ORDERS/cart"
check_as customer "cart is empty after clear" 200 GET "$ORDERS/cart"
has   "no items" '"items":[]'
check_as customer "clearing an empty cart is fine" 204 DELETE "$ORDERS/cart"
check_as customer2 "customer 2's cart was not touched by that" 200 GET "$ORDERS/cart"
has   "customer 2 still has SKU 1" "\"skuId\":$SKU1"

# --------------------------------------------------------------------- cleanup
section "Cleanup"

check_as customer2 "empty customer 2 cart" 204 DELETE "$ORDERS/cart"
check "delete the test product from the catalog" 204 DELETE "$CATALOG/products/$PRODUCT_ID"

finish
