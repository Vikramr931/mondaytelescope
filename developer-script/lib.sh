#!/usr/bin/env bash
# Shared helpers for the MT test scripts. This file is sourced, not run directly.
#
# Environment variables you can set:
#   VERBOSE=0            hide request/response details, show only PASS/FAIL lines
#   MAX_BODY=N           cut long payloads/responses after N characters (default 600)
#   USER_URL             user-service address     (default http://localhost:8083)
#   ADMIN_EMAIL / ADMIN_PASSWORD         the seeded admin  (default admin@mt.local / Admin#12345)
#   CUSTOMER_EMAIL / CUSTOMER_PASSWORD   the test customer (default test.customer@mt.local / Test#Pass12345)
#   CUSTOMER2_EMAIL / CUSTOMER2_PASSWORD a second test customer (default test.customer2@mt.local / Test#Pass12345)

TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT

VERBOSE=${VERBOSE:-1}
MAX_BODY=${MAX_BODY:-600}

USER_URL=${USER_URL:-http://localhost:8083}
ADMIN_EMAIL=${ADMIN_EMAIL:-admin@mt.local}
ADMIN_PASSWORD=${ADMIN_PASSWORD:-Admin#12345}
CUSTOMER_EMAIL=${CUSTOMER_EMAIL:-test.customer@mt.local}
CUSTOMER_PASSWORD=${CUSTOMER_PASSWORD:-Test#Pass12345}
CUSTOMER2_EMAIL=${CUSTOMER2_EMAIL:-test.customer2@mt.local}
CUSTOMER2_PASSWORD=${CUSTOMER2_PASSWORD:-Test#Pass12345}

PASS=0
FAIL=0
STATUS=""
BODY=""
REQ_METHOD=""
REQ_URL=""
REQ_DATA=""
REQ_AUTH=""
REQ_HEADER=""
EXTRA_HEADER=""     # one extra request header, e.g. "Idempotency-Key: abc"; set by check_with_header

# The identity used by call(): TOKEN is the bearer token, TOKEN_LABEL is only for display.
TOKEN=""
TOKEN_LABEL="no token"
ADMIN_TOKEN=""
CUSTOMER_TOKEN=""
CUSTOMER2_TOKEN=""
FORGED_TOKEN=""

GREEN=$'\033[32m'; RED=$'\033[31m'; BOLD=$'\033[1m'; CYAN=$'\033[36m'; RESET=$'\033[0m'

section() { echo; echo "${BOLD}== $1 ==${RESET}"; }
pass()    { PASS=$((PASS+1)); echo "  ${GREEN}PASS${RESET} $1"; }
fail()    { FAIL=$((FAIL+1)); echo "  ${RED}FAIL${RESET} $1"; }

# ------------------------------------------------------------------ HTTP helpers

# call METHOD URL [JSON]  -> sets STATUS (HTTP code) and BODY (response text).
# Sends "Authorization: Bearer $TOKEN" when TOKEN is not empty.
call() {
  local method=$1 url=$2 data=${3:-}
  REQ_METHOD=$method; REQ_URL=$url; REQ_DATA=$data; REQ_AUTH=$TOKEN_LABEL; REQ_HEADER=$EXTRA_HEADER
  local args=(-s -o "$TMP/body" -D "$TMP/headers" -w '%{http_code}' -X "$method" "$url")
  if [ -n "$TOKEN" ]; then args+=(-H "Authorization: Bearer $TOKEN"); fi
  if [ -n "$EXTRA_HEADER" ]; then args+=(-H "$EXTRA_HEADER"); fi
  if [ -n "$data" ]; then args+=(-H 'Content-Type: application/json' -d "$data"); fi
  STATUS=$(curl "${args[@]}")
  BODY=$(cat "$TMP/body")
}

# cut_text TEXT: shortens very long text so the output stays readable
cut_text() {
  local text=$1
  if [ "${#text}" -gt "$MAX_BODY" ]; then
    echo "${text:0:$MAX_BODY}... (cut, ${#text} characters in total)"
  else
    echo "$text"
  fi
}

# show_exchange: prints the last request and response (unless VERBOSE=0)
show_exchange() {
  [ "$VERBOSE" = "1" ] || return 0
  echo "       ${CYAN}-> $REQ_METHOD $REQ_URL   [as: $REQ_AUTH]${RESET}"
  if [ -n "$REQ_HEADER" ]; then
    echo "          header:   $REQ_HEADER"
  fi
  if [ -n "$REQ_DATA" ]; then
    echo "          payload:  $(cut_text "$REQ_DATA")"
  fi
  echo "       ${CYAN}<- $STATUS${RESET}"
  if [ -n "$BODY" ]; then
    echo "          response: $(cut_text "$BODY")"
  else
    echo "          response: (empty)"
  fi
}

# check "description" EXPECTED_STATUS METHOD URL [JSON]
check() {
  local desc=$1 expected=$2
  shift 2
  call "$@"
  if [ "$STATUS" = "$expected" ]; then
    pass "$desc [$STATUS]"
  else
    fail "$desc: expected $expected, got $STATUS"
  fi
  show_exchange
}

# check_with_header "Name: value" "description" EXPECTED_STATUS METHOD URL [JSON]
check_with_header() {
  EXTRA_HEADER=$1
  shift
  check "$@"
  EXTRA_HEADER=""
}

# check_as_with_header WHO "Name: value" "description" EXPECTED_STATUS METHOD URL [JSON]
check_as_with_header() {
  local who=$1 header=$2
  shift 2
  set_identity "$who"
  check_with_header "$header" "$@"
  set_identity admin
}

# header_of NAME: prints the value of a response header of the last call
header_of() {
  grep -i "^$1:" "$TMP/headers" | head -1 | cut -d: -f2- | tr -d ' \r\n'
}

# has_header "description" NAME EXPECTED: a response header of the last call must equal EXPECTED
has_header() {
  local actual
  actual=$(header_of "$2")
  if [ "$actual" = "$3" ]; then
    pass "$1"
  else
    fail "$1: header $2 is '$actual', expected '$3'"
  fi
}

# has "description" TEXT: the last response body must contain TEXT
has() {
  case "$BODY" in
    *"$2"*) pass "$1" ;;
    *)      fail "$1: expected the response to contain $2" ;;
  esac
}

# lacks "description" TEXT: the last response body must NOT contain TEXT
lacks() {
  case "$BODY" in
    *"$2"*) fail "$1: the response should not contain $2" ;;
    *)      pass "$1" ;;
  esac
}

# json_ids: prints every "id":N value found in the last body, one per line
json_ids() { echo "$BODY" | grep -o '"id":[0-9]*' | cut -d: -f2; }

# json_field NAME: prints a top-level string field of the last body
json_field() {
  echo "$BODY" | python3 -c "import sys,json;print(json.load(sys.stdin).get('$1',''))" 2>/dev/null
}

# ------------------------------------------------------------------ identities

# set_identity admin|customer|customer2|nobody|forged|garbage: chooses who the next calls act as
set_identity() {
  case "$1" in
    admin)    TOKEN=$ADMIN_TOKEN;    TOKEN_LABEL="admin token" ;;
    customer) TOKEN=$CUSTOMER_TOKEN; TOKEN_LABEL="customer token" ;;
    customer2) TOKEN=$CUSTOMER2_TOKEN; TOKEN_LABEL="second customer token" ;;
    forged)   TOKEN=$FORGED_TOKEN;   TOKEN_LABEL="forged token (customer token edited to say ROLE_ADMIN)" ;;
    garbage)  TOKEN="abc.def.ghi";   TOKEN_LABEL="garbage token" ;;
    nobody|*) TOKEN="";              TOKEN_LABEL="no token" ;;
  esac
}

# check_as WHO "description" EXPECTED_STATUS METHOD URL [JSON]
# Runs one check as the given identity, then switches back to admin.
check_as() {
  local who=$1
  shift
  set_identity "$who"
  check "$@"
  set_identity admin
}

# login_token EMAIL PASSWORD: prints the access token, or nothing if the login failed
login_token() {
  curl -s -X POST "$USER_URL/auth/login" -H 'Content-Type: application/json' \
    -d "{\"email\":\"$1\",\"password\":\"$2\"}" \
    | python3 -c "import sys,json;print(json.load(sys.stdin).get('accessToken',''))" 2>/dev/null
}

# forge_token TOKEN: prints a copy of TOKEN whose payload says ROLE_ADMIN but whose signature is the old one
forge_token() {
  python3 - "$1" <<'PY'
import sys, base64, json
h, p, s = sys.argv[1].split('.')
p += '=' * (-len(p) % 4)
claims = json.loads(base64.urlsafe_b64decode(p))
claims['roles'] = ['ROLE_ADMIN']
np = base64.urlsafe_b64encode(json.dumps(claims, separators=(',', ':')).encode()).rstrip(b'=').decode()
print(h + '.' + np + '.' + s)
PY
}

# jwt_payload TOKEN: prints the decoded payload as compact JSON
jwt_payload() {
  python3 - "$1" <<'PY'
import sys, base64, json
p = sys.argv[1].split('.')[1]
p += '=' * (-len(p) % 4)
print(json.dumps(json.loads(base64.urlsafe_b64decode(p)), separators=(',', ':')))
PY
}

# jwt_lifetime TOKEN: prints exp - iat in seconds
jwt_lifetime() {
  python3 - "$1" <<'PY'
import sys, base64, json
p = sys.argv[1].split('.')[1]
p += '=' * (-len(p) % 4)
c = json.loads(base64.urlsafe_b64decode(p))
print(c['exp'] - c['iat'])
PY
}

# setup_auth: logs in as admin and as the test customer, builds a forged token, then acts as admin.
# The test customer is created once and reused, because there is no delete-user API yet.
setup_auth() {
  section "Authentication setup (user-service at $USER_URL)"
  preflight "$USER_URL"

  ADMIN_TOKEN=$(login_token "$ADMIN_EMAIL" "$ADMIN_PASSWORD")
  if [ -z "$ADMIN_TOKEN" ]; then
    echo "${RED}Could not log in as $ADMIN_EMAIL. Check ADMIN_EMAIL/ADMIN_PASSWORD and the user-service log.${RESET}"
    exit 2
  fi

  # 201 the first time, 409 afterwards. Both are fine here.
  curl -s -o /dev/null -X POST "$USER_URL/auth/register" -H 'Content-Type: application/json' \
    -d "{\"email\":\"$CUSTOMER_EMAIL\",\"password\":\"$CUSTOMER_PASSWORD\"}"
  CUSTOMER_TOKEN=$(login_token "$CUSTOMER_EMAIL" "$CUSTOMER_PASSWORD")
  if [ -z "$CUSTOMER_TOKEN" ]; then
    echo "${RED}Could not log in as the test customer $CUSTOMER_EMAIL.${RESET}"
    exit 2
  fi

  curl -s -o /dev/null -X POST "$USER_URL/auth/register" -H 'Content-Type: application/json' \
    -d "{\"email\":\"$CUSTOMER2_EMAIL\",\"password\":\"$CUSTOMER2_PASSWORD\"}"
  CUSTOMER2_TOKEN=$(login_token "$CUSTOMER2_EMAIL" "$CUSTOMER2_PASSWORD")
  if [ -z "$CUSTOMER2_TOKEN" ]; then
    echo "${RED}Could not log in as the second test customer $CUSTOMER2_EMAIL.${RESET}"
    exit 2
  fi

  FORGED_TOKEN=$(forge_token "$CUSTOMER_TOKEN")
  set_identity admin
  echo "  logged in as admin ($ADMIN_EMAIL), customer ($CUSTOMER_EMAIL) and customer 2 ($CUSTOMER2_EMAIL); forged token prepared"
}

# preflight URL: stops the script if the service is not answering
preflight() {
  call GET "$1/actuator/health"
  if [ "$STATUS" != "200" ]; then
    echo "${RED}$1 is not reachable (status $STATUS). Start the service first.${RESET}"
    exit 2
  fi
  echo "  $1 is UP"
}

# finish: prints the summary and exits 0 (all passed) or 1 (something failed)
finish() {
  section "Summary"
  echo "  Passed: ${GREEN}$PASS${RESET}   Failed: ${RED}$FAIL${RESET}"
  [ "$FAIL" -eq 0 ] && exit 0 || exit 1
}
