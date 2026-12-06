#!/usr/bin/env bash
# Runs all test scripts one after the other.
# Needs user-service (8083), catalog-service (8081) and inventory-service (8082) running.
# Usage: ./scripts/test-all.sh

DIR=$(cd "$(dirname "$0")" && pwd)

"$DIR/test-user.sh";      user=$?
"$DIR/test-catalog.sh";   catalog=$?
"$DIR/test-inventory.sh"; inventory=$?

echo
echo "== Overall =="
report() { [ "$2" -eq 0 ] && echo "  $1 passed" || echo "  $1 FAILED (exit $2)"; }
report "user-service:     " "$user"
report "catalog-service:  " "$catalog"
report "inventory-service:" "$inventory"

[ "$user" -eq 0 ] && [ "$catalog" -eq 0 ] && [ "$inventory" -eq 0 ]
