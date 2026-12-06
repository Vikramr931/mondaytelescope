#!/usr/bin/env bash
# Tests every user-service API: register, login, and what the issued token contains.
# Needs only user-service (8083) running.
# There is no delete-user API yet, so every run leaves two test users behind. To clean up:
#   docker exec -it mt-postgres psql -U mt -d users_db -c "delete from users where email like 'user-%@mt.test';"
# Usage: ./scripts/test-user.sh

DIR=$(cd "$(dirname "$0")" && pwd)
source "$DIR/lib.sh"

EXPECTED_TTL=${EXPECTED_TTL:-3600}     # token lifetime in seconds (mt.jwt.ttl-minutes * 60)

section "Pre-flight"
preflight "$USER_URL"

RUN_ID=$(date +%s)
EMAIL="user-$RUN_ID@mt.test"
MIXED="User-$RUN_ID@MT.Test"        # same address in different capitals
EMAIL_B="user-$RUN_ID-b@mt.test"
PASSWORD='Str0ng#Pass1'

# ------------------------------------------------------------------- register
section "Register"

check "register a new customer (email sent in mixed case)" 201 POST "$USER_URL/auth/register" \
  "{\"email\":\"$MIXED\",\"password\":\"$PASSWORD\"}"
has   "email was stored in lowercase" "\"email\":\"$EMAIL\""
has   "role is CUSTOMER" '"role":"CUSTOMER"'
has   "response contains an id" '"id":"'
lacks "response never contains a password" "assword"
lacks "response never contains a hash" '$2a$'

check "same email again, different capitals" 409 POST "$USER_URL/auth/register" \
  "{\"email\":\"$EMAIL\",\"password\":\"$PASSWORD\"}"

# A client must never be able to pick its own role. The extra field is either ignored or rejected.
call POST "$USER_URL/auth/register" \
  "{\"email\":\"$EMAIL_B\",\"password\":\"$PASSWORD\",\"role\":\"ADMIN\"}"
case "$STATUS" in
  201) case "$BODY" in
         *'"role":"CUSTOMER"'*) pass "role field in the request was ignored, user is CUSTOMER [201]" ;;
         *)                     fail "a client managed to choose its role! Body: $BODY" ;;
       esac ;;
  400) pass "request with a role field was rejected [400]" ;;
  *)   fail "role field: expected 201 or 400, got $STATUS" ;;
esac
show_exchange

LONG_PASSWORD=$(printf 'a%.0s' $(seq 1 73))
check "email without @ is rejected" 400 POST "$USER_URL/auth/register" \
  "{\"email\":\"not-an-email\",\"password\":\"$PASSWORD\"}"
check "blank email is rejected" 400 POST "$USER_URL/auth/register" \
  "{\"email\":\"\",\"password\":\"$PASSWORD\"}"
check "password shorter than 8 is rejected" 400 POST "$USER_URL/auth/register" \
  "{\"email\":\"user-$RUN_ID-c@mt.test\",\"password\":\"short\"}"
check "password longer than 72 is rejected" 400 POST "$USER_URL/auth/register" \
  "{\"email\":\"user-$RUN_ID-c@mt.test\",\"password\":\"$LONG_PASSWORD\"}"
check "missing password is rejected" 400 POST "$USER_URL/auth/register" \
  "{\"email\":\"user-$RUN_ID-c@mt.test\"}"
check "missing email is rejected" 400 POST "$USER_URL/auth/register" \
  "{\"password\":\"$PASSWORD\"}"

# ---------------------------------------------------------------------- login
section "Login"

check "login with the email in mixed case" 200 POST "$USER_URL/auth/login" \
  "{\"email\":\"$MIXED\",\"password\":\"$PASSWORD\"}"
has   "response has an access token" '"accessToken":"'
has   "token type is Bearer" '"tokenType":"Bearer"'
has   "expiry is reported in seconds" "\"expiresInSeconds\":$EXPECTED_TTL"
USER_TOKEN=$(json_field accessToken)

if [ -z "$USER_TOKEN" ]; then
  echo "${RED}No token came back, so the token checks cannot run. Stopping.${RESET}"
  exit 1
fi

section "What is inside the customer token"
PAYLOAD=$(jwt_payload "$USER_TOKEN")
echo "  payload: $PAYLOAD"
BODY=$PAYLOAD
has   "issuer is mt-user-service" '"iss":"mt-user-service"'
has   "roles claim is exactly [ROLE_CUSTOMER]" '"roles":["ROLE_CUSTOMER"]'
has   "subject (user id) is present" '"sub":"'
has   "issued-at is present" '"iat":'
has   "expiry is present" '"exp":'
lacks "token does not contain the email" "$EMAIL"
lacks "token does not contain the password" "assword"
LIFETIME=$(jwt_lifetime "$USER_TOKEN")
[ "$LIFETIME" = "$EXPECTED_TTL" ] && pass "token lifetime is $LIFETIME seconds" \
  || fail "token lifetime is $LIFETIME seconds, expected $EXPECTED_TTL (set EXPECTED_TTL if you changed ttl-minutes)"

section "Login failures"

check "wrong password" 401 POST "$USER_URL/auth/login" \
  "{\"email\":\"$EMAIL\",\"password\":\"Wrong#Pass123\"}"
WRONG_PASSWORD_MESSAGE=$(json_field detail)
check "unknown email" 401 POST "$USER_URL/auth/login" \
  "{\"email\":\"nobody-$RUN_ID@mt.test\",\"password\":\"$PASSWORD\"}"
UNKNOWN_EMAIL_MESSAGE=$(json_field detail)
[ -n "$WRONG_PASSWORD_MESSAGE" ] && [ "$WRONG_PASSWORD_MESSAGE" = "$UNKNOWN_EMAIL_MESSAGE" ] \
  && pass "both failures give the identical message, so emails cannot be discovered" \
  || fail "messages differ: '$WRONG_PASSWORD_MESSAGE' vs '$UNKNOWN_EMAIL_MESSAGE'"
check "blank password" 400 POST "$USER_URL/auth/login" "{\"email\":\"$EMAIL\",\"password\":\"\"}"
check "missing email" 400 POST "$USER_URL/auth/login" "{\"password\":\"$PASSWORD\"}"
check "password with different capitals is wrong (passwords are case-sensitive)" 401 POST "$USER_URL/auth/login" \
  "{\"email\":\"$EMAIL\",\"password\":\"str0ng#pass1\"}"

# ---------------------------------------------------------------- the admin
section "The seeded admin"

check "admin can log in" 200 POST "$USER_URL/auth/login" \
  "{\"email\":\"$ADMIN_EMAIL\",\"password\":\"$ADMIN_PASSWORD\"}"
ADMIN_JWT=$(json_field accessToken)
BODY=$(jwt_payload "$ADMIN_JWT")
echo "  payload: $BODY"
has   "admin token has ROLE_ADMIN" '"roles":["ROLE_ADMIN"]'
lacks "admin token does not say CUSTOMER" "ROLE_CUSTOMER"

finish
