#!/usr/bin/env bash
# Tests every catalog-service API, including who may call what.
# Needs catalog-service (8081) and user-service (8083) running.
# Usage: ./scripts/test-catalog.sh

DIR=$(cd "$(dirname "$0")" && pwd)
source "$DIR/lib.sh"

CATALOG=${CATALOG_URL:-http://localhost:8081}

section "Pre-flight"
preflight "$CATALOG"
setup_auth     # every call below acts as admin unless a check says otherwise

RUN_ID=$(date +%s)
NAME="MT Test Tee $RUN_ID"

# ---------------------------------------------------------------- create / read
section "Create and read (as admin)"

check "create product with 3 SKUs" 201 POST "$CATALOG/products" \
  "{\"name\":\"$NAME\",\"description\":\"test product\",\"category\":\"TSHIRT\",\"skus\":[{\"size\":\"M\",\"color\":\"Black\",\"price\":999.00},{\"size\":\"L\",\"color\":\"Black\",\"price\":999.00},{\"size\":\"XL\",\"color\":\"Black\",\"price\":1099.50}]}"
has "price keeps two decimals" '"price":999.00'
has "second price keeps its decimals" '"price":1099.50'

PRODUCT_ID=$(json_ids | sed -n '1p')
SKU1=$(json_ids | sed -n '2p')
SKU2=$(json_ids | sed -n '3p')
SKU3=$(json_ids | sed -n '4p')
if [ -z "$PRODUCT_ID" ] || [ -z "$SKU1" ] || [ -z "$SKU2" ] || [ -z "$SKU3" ]; then
  echo "${RED}Could not read ids from the create response. Stopping.${RESET}"
  exit 1
fi
echo "  product=$PRODUCT_ID skus=$SKU1,$SKU2,$SKU3"

check "get product by id" 200 GET "$CATALOG/products/$PRODUCT_ID"
has   "response contains the product name" "$NAME"
has   "response contains all three sizes" '"size":"XL"'
check "get unknown product" 404 GET "$CATALOG/products/999999999"
check "list all products" 200 GET "$CATALOG/products"
has   "list contains the product" "$NAME"
check "list by category TSHIRT" 200 GET "$CATALOG/products?category=TSHIRT"
has   "category list contains the product" "$NAME"
check "list by category with no matches" 200 GET "$CATALOG/products?category=NOPE_$RUN_ID"
lacks "no-match list does not contain the product" "$NAME"

# ------------------------------------------------------------------- security
section "Security: who may do what"

SEC_NAME="Sec $NAME"
SEC_BODY="{\"name\":\"$SEC_NAME\",\"category\":\"TSHIRT\",\"skus\":[{\"size\":\"M\",\"color\":\"Black\",\"price\":500}]}"

echo "  -- reading is public"
check_as nobody   "read list without a token" 200 GET "$CATALOG/products"
check_as nobody   "read one product without a token" 200 GET "$CATALOG/products/$PRODUCT_ID"
check_as customer "customer can read" 200 GET "$CATALOG/products/$PRODUCT_ID"

echo "  -- an invalid token is rejected even on a public endpoint"
check_as garbage "garbage token on a read" 401 GET "$CATALOG/products"
check_as forged  "forged token on a read" 401 GET "$CATALOG/products"

echo "  -- creating a product needs ROLE_ADMIN"
check_as nobody   "create without a token" 401 POST "$CATALOG/products" "$SEC_BODY"
check_as customer "create as customer" 403 POST "$CATALOG/products" "$SEC_BODY"
check_as forged   "create with a forged admin token" 401 POST "$CATALOG/products" "$SEC_BODY"
check_as garbage  "create with a garbage token" 401 POST "$CATALOG/products" "$SEC_BODY"
check "list after the rejected creates" 200 GET "$CATALOG/products"
lacks "no rejected create saved anything" "$SEC_NAME"

echo "  -- deleting needs ROLE_ADMIN"
check_as nobody   "delete product without a token" 401 DELETE "$CATALOG/products/$PRODUCT_ID"
check_as customer "delete product as customer" 403 DELETE "$CATALOG/products/$PRODUCT_ID"
check_as forged   "delete product with a forged token" 401 DELETE "$CATALOG/products/$PRODUCT_ID"
check_as nobody   "delete SKU without a token" 401 DELETE "$CATALOG/products/$PRODUCT_ID/skus/$SKU3"
check_as customer "delete SKU as customer" 403 DELETE "$CATALOG/products/$PRODUCT_ID/skus/$SKU3"
check_as forged   "delete SKU with a forged token" 401 DELETE "$CATALOG/products/$PRODUCT_ID/skus/$SKU3"
check "product still exists after the rejected deletes" 200 GET "$CATALOG/products/$PRODUCT_ID"
has   "all three SKUs are still there" '"size":"XL"'

check_as nobody "health endpoint is public" 200 GET "$CATALOG/actuator/health"

# ------------------------------------------------------ validation / constraints
section "Validation and constraints (as admin)"

check "duplicate product name is rejected" 409 POST "$CATALOG/products" \
  "{\"name\":\"$NAME\",\"category\":\"TSHIRT\",\"skus\":[{\"size\":\"S\",\"color\":\"Red\",\"price\":500}]}"
check "price 0 is rejected" 400 POST "$CATALOG/products" \
  "{\"name\":\"Bad $RUN_ID\",\"category\":\"TSHIRT\",\"skus\":[{\"size\":\"M\",\"color\":\"Black\",\"price\":0}]}"
check "negative price is rejected" 400 POST "$CATALOG/products" \
  "{\"name\":\"Bad $RUN_ID\",\"category\":\"TSHIRT\",\"skus\":[{\"size\":\"M\",\"color\":\"Black\",\"price\":-10}]}"
check "price with 3 decimals is rejected" 400 POST "$CATALOG/products" \
  "{\"name\":\"Bad $RUN_ID\",\"category\":\"TSHIRT\",\"skus\":[{\"size\":\"M\",\"color\":\"Black\",\"price\":99.999}]}"
check "missing price is rejected" 400 POST "$CATALOG/products" \
  "{\"name\":\"Bad $RUN_ID\",\"category\":\"TSHIRT\",\"skus\":[{\"size\":\"M\",\"color\":\"Black\"}]}"
check "blank name is rejected" 400 POST "$CATALOG/products" \
  "{\"name\":\"\",\"category\":\"TSHIRT\",\"skus\":[{\"size\":\"M\",\"color\":\"Black\",\"price\":500}]}"
check "blank category is rejected" 400 POST "$CATALOG/products" \
  "{\"name\":\"Bad $RUN_ID\",\"category\":\"\",\"skus\":[{\"size\":\"M\",\"color\":\"Black\",\"price\":500}]}"
check "size longer than 10 characters is rejected" 400 POST "$CATALOG/products" \
  "{\"name\":\"Bad $RUN_ID\",\"category\":\"TSHIRT\",\"skus\":[{\"size\":\"XXXXXXXXXXX\",\"color\":\"Black\",\"price\":500}]}"
check "missing SKUs is rejected" 400 POST "$CATALOG/products" \
  "{\"name\":\"Bad $RUN_ID\",\"category\":\"TSHIRT\"}"
check "empty SKU list is rejected" 400 POST "$CATALOG/products" \
  "{\"name\":\"Bad $RUN_ID\",\"category\":\"TSHIRT\",\"skus\":[]}"
check "duplicate size+color is rejected" 409 POST "$CATALOG/products" \
  "{\"name\":\"Dup $RUN_ID\",\"category\":\"TSHIRT\",\"skus\":[{\"size\":\"M\",\"color\":\"Black\",\"price\":500},{\"size\":\"M\",\"color\":\"Black\",\"price\":500}]}"
check "list after failed creates" 200 GET "$CATALOG/products"
lacks "failed create left nothing behind (transaction rolled back)" "Dup $RUN_ID"

# ----------------------------------------------------------- SKU lookup and price
section "SKU batch lookup (public) and price update (admin)"

echo "  -- batch lookup"
check_as nobody "batch lookup without a token (public)" 200 GET "$CATALOG/skus?ids=$SKU1,$SKU2"
has   "result contains the product name" "$NAME"
has   "result contains the size" '"size":"M"'
has   "result contains the color" '"color":"Black"'
has   "result contains the current price" '"price":999.00'
has   "result contains the product id" "\"productId\":$PRODUCT_ID"
check "lookup with an unknown id in the list" 200 GET "$CATALOG/skus?ids=$SKU1,999999999"
has   "the existing SKU is returned" "\"id\":$SKU1"
lacks "the unknown id is simply left out" '"id":999999999'
check "lookup with only unknown ids" 200 GET "$CATALOG/skus?ids=999999998,999999999"
has   "the result is an empty list" '[]'
check "lookup with duplicate ids" 200 GET "$CATALOG/skus?ids=$SKU1,$SKU1,$SKU1"
check "lookup without the ids parameter" 400 GET "$CATALOG/skus"
check "lookup with a non-numeric id" 400 GET "$CATALOG/skus?ids=abc"
check "lookup with 51 ids (limit is 50)" 400 GET "$CATALOG/skus?ids=$(seq -s, 1 51)"
check_as garbage "lookup with a garbage token" 401 GET "$CATALOG/skus?ids=$SKU1"

echo "  -- price update"
check "admin changes the price of SKU $SKU1" 200 PUT "$CATALOG/skus/$SKU1/price" '{"price":1299.00}'
has   "response shows the new price" '"price":1299.00'
check "lookup shows the new price" 200 GET "$CATALOG/skus?ids=$SKU1,$SKU2"
has   "SKU $SKU1 now costs 1299.00" '"price":1299.00'
has   "SKU $SKU2 is unchanged at 999.00" '"price":999.00'
check "same price again (nothing to change)" 200 PUT "$CATALOG/skus/$SKU1/price" '{"price":1299.0}'
check "price 0 is rejected" 400 PUT "$CATALOG/skus/$SKU1/price" '{"price":0}'
check "price with 3 decimals is rejected" 400 PUT "$CATALOG/skus/$SKU1/price" '{"price":10.999}'
check "negative price is rejected" 400 PUT "$CATALOG/skus/$SKU1/price" '{"price":-5}'
check "missing price is rejected" 400 PUT "$CATALOG/skus/$SKU1/price" '{}'
check "price update for an unknown SKU" 404 PUT "$CATALOG/skus/999999999/price" '{"price":500}'

echo "  -- price update security"
check_as nobody   "price update without a token" 401 PUT "$CATALOG/skus/$SKU1/price" '{"price":1.00}'
check_as customer "price update as customer" 403 PUT "$CATALOG/skus/$SKU1/price" '{"price":1.00}'
check_as forged   "price update with a forged admin token" 401 PUT "$CATALOG/skus/$SKU1/price" '{"price":1.00}'
check_as garbage  "price update with a garbage token" 401 PUT "$CATALOG/skus/$SKU1/price" '{"price":1.00}'
check "lookup after the rejected updates" 200 GET "$CATALOG/skus?ids=$SKU1"
has   "price is still 1299.00" '"price":1299.00'

# ----------------------------------------------------------------- delete SKU
section "Delete SKU (as admin)"

check "delete SKU $SKU3" 204 DELETE "$CATALOG/products/$PRODUCT_ID/skus/$SKU3"
check "get product after SKU delete" 200 GET "$CATALOG/products/$PRODUCT_ID"
lacks "XL variant is gone" '"size":"XL"'
has   "other variants remain" '"size":"M"'
check "delete the same SKU again" 404 DELETE "$CATALOG/products/$PRODUCT_ID/skus/$SKU3"
check "delete SKU of unknown product" 404 DELETE "$CATALOG/products/999999999/skus/$SKU1"

check "create single-SKU product" 201 POST "$CATALOG/products" \
  "{\"name\":\"$NAME single\",\"category\":\"CAP\",\"skus\":[{\"size\":\"M\",\"color\":\"Blue\",\"price\":299}]}"
SINGLE_ID=$(json_ids | sed -n '1p')
SINGLE_SKU=$(json_ids | sed -n '2p')
check "cannot delete the last SKU of a product" 409 DELETE "$CATALOG/products/$SINGLE_ID/skus/$SINGLE_SKU"
check "product still exists after rejected delete" 200 GET "$CATALOG/products/$SINGLE_ID"

# -------------------------------------------------------------- delete product
section "Delete product (as admin)"

check "delete product" 204 DELETE "$CATALOG/products/$SINGLE_ID"
check "deleted product is gone" 404 GET "$CATALOG/products/$SINGLE_ID"
check "delete product again" 404 DELETE "$CATALOG/products/$SINGLE_ID"

# --------------------------------------------------------------------- cleanup
section "Cleanup"

check "delete the test product" 204 DELETE "$CATALOG/products/$PRODUCT_ID"
check "test product is gone" 404 GET "$CATALOG/products/$PRODUCT_ID"
check "its SKUs were deleted with it" 404 DELETE "$CATALOG/products/$PRODUCT_ID/skus/$SKU1"

finish
