#!/usr/bin/env bash
# Runs all test scripts one after the other.
# Needs user-service (8083), catalog-service (8081), inventory-service (8082) and order-service (8084) running.
# Usage: ./scripts/test-all.sh

DIR=$(cd "$(dirname "$0")" && pwd)

"$DIR/test-user.sh";      user=$?
"$DIR/test-catalog.sh";   catalog=$?
"$DIR/test-inventory.sh"; inventory=$?
"$DIR/test-order.sh";     order=$?

echo
echo "== Overall =="
report() { [ "$2" -eq 0 ] && echo "  $1 passed" || echo "  $1 FAILED (exit $2)"; }
report "user-service:     " "$user"
report "catalog-service:  " "$catalog"
report "inventory-service:" "$inventory"
report "order-service:    " "$order"

[ "$user" -eq 0 ] && [ "$catalog" -eq 0 ] && [ "$inventory" -eq 0 ] && [ "$order" -eq 0 ]
