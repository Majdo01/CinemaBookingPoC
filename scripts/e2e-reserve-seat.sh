#!/usr/bin/env bash
#
# End-to-end check for the Reserve a Seat flow:
#
#   Blazor client (same REST calls) -> C# Web API -> gRPC -> Java Spring Boot
#   -> PostgreSQL
#
# What it verifies
#   1. A student can reserve one free seat and gets HTTP 201 with the saved
#      reservation, including its generated id and student details.
#   2. The row in PostgreSQL contains the student's name and a normalised
#      (trimmed, lower-case) email address.
#   3. GET /api/screenings/{id}/reservations returns the reservation.
#   4. A second student cannot take the same seat            -> 409.
#   5. The same student cannot reserve the screening twice    -> 409, even when
#      the email is sent with different capitalisation.
#   6. The same student may reserve a different screening     -> 201.
#   7. Invalid input is rejected with 400, unknown screenings with 404.
#   8. With the Java gRPC server stopped the API answers 503 and nothing is
#      saved.
#   9. The database constraints from V3 and V4 exist.
#
# Usage
#   bash scripts/e2e-reserve-seat.sh
#
# Prerequisites
#   - PostgreSQL running with the cinema_booking database (Flyway migrates it
#     when the Java application starts).
#   - .NET SDK and a JDK on PATH; psql is either on PATH or installed under
#     "C:\Program Files\PostgreSQL\<version>\bin".
#   - Ports 5287 (API) and 9090 (gRPC) must be free; the script starts both
#     services itself and stops only the processes it started.
#
# The script only creates rows whose movie title starts with "E2E " and deletes
# exactly those rows (and their reservations) again before it exits. Seed data
# is never touched.

set -uo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
API_DIR="$ROOT_DIR/CinemaApi"
JAVA_DIR="$ROOT_DIR/CinemaApplication/cinema-application"

API_URL="${API_URL:-http://localhost:5287}"
API_PORT="${API_PORT:-5287}"
GRPC_PORT="${GRPC_PORT:-9090}"

DB_HOST="${DB_HOST:-localhost}"
DB_PORT="${DB_PORT:-5432}"
DB_NAME="${DB_NAME:-cinema_booking}"
DB_USER="${DB_USER:-postgres}"
DB_PASSWORD="${DB_PASSWORD:-admin}"

TMP_DIR="$(mktemp -d)"
JAVA_LOG="$TMP_DIR/java.log"
API_LOG="$TMP_DIR/api.log"
JAR="$JAVA_DIR/target/cinema-application-0.0.1-SNAPSHOT.jar"

JAVA_PID=""
API_PID=""
PSQL=""
CREATED_IDS=()
CHECKS=0
FAILURES=0

# ---------------------------------------------------------------- utilities --

record_pass() { CHECKS=$((CHECKS + 1)); printf 'PASS  %s\n' "$1"; }
record_fail() { CHECKS=$((CHECKS + 1)); FAILURES=$((FAILURES + 1)); printf 'FAIL  %s\n' "$1"; }

assert_equals() {
  if [ "$1" = "$2" ]; then
    record_pass "$3 ($2)"
  else
    record_fail "$3 (expected '$1', got '$2')"
  fi
}

assert_contains() {
  case "$2" in
    *"$1"*) record_pass "$3" ;;
    *) record_fail "$3 (expected to find '$1' in '$2')" ;;
  esac
}

port_open() { (exec 3<>"/dev/tcp/127.0.0.1/$1") >/dev/null 2>&1; }

wait_for_port() {
  local port="$1" seconds="$2" waited=0
  while [ "$waited" -lt "$seconds" ]; do
    port_open "$port" && return 0
    sleep 1
    waited=$((waited + 1))
  done
  return 1
}

wait_for_port_closed() {
  local port="$1" seconds="$2" waited=0
  while [ "$waited" -lt "$seconds" ]; do
    port_open "$port" || return 0
    sleep 1
    waited=$((waited + 1))
  done
  return 1
}

find_psql() {
  if command -v psql >/dev/null 2>&1; then
    command -v psql
    return 0
  fi

  local candidate
  for candidate in "/c/Program Files/PostgreSQL/"*/bin/psql.exe; do
    if [ -x "$candidate" ]; then
      printf '%s\n' "$candidate"
      return 0
    fi
  done

  return 1
}

sql() {
  PGPASSWORD="$DB_PASSWORD" "$PSQL" \
    -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" -tAc "$1" 2>/dev/null
}

STATUS=""
BODY=""
LOCATION=""

request() {
  local method="$1" url="$2" data="${3-}"
  local body_file="$TMP_DIR/body.json"
  local header_file="$TMP_DIR/headers.txt"

  : > "$body_file"
  : > "$header_file"

  if [ -n "$data" ]; then
    STATUS=$(curl -sS -D "$header_file" -o "$body_file" -w '%{http_code}' \
      -X "$method" -H 'Content-Type: application/json' \
      --data "$data" "$url" 2>/dev/null) || STATUS=000
  else
    STATUS=$(curl -sS -D "$header_file" -o "$body_file" -w '%{http_code}' \
      -X "$method" "$url" 2>/dev/null) || STATUS=000
  fi

  BODY="$(cat "$body_file")"
  LOCATION="$(tr -d '\r' < "$header_file" | sed -n 's/^[Ll]ocation: *//p' | head -1)"
}

json_id() {
  printf '%s' "$1" |
    sed -n 's/.*"id"[[:space:]]*:[[:space:]]*\([0-9][0-9]*\).*/\1/p' |
    head -1
}

stop_process() {
  local pid="${1-}"
  [ -z "$pid" ] && return 0
  kill -0 "$pid" 2>/dev/null || return 0
  kill "$pid" 2>/dev/null
  local waited=0
  while kill -0 "$pid" 2>/dev/null && [ "$waited" -lt 15 ]; do
    sleep 1
    waited=$((waited + 1))
  done
}

delete_created_rows() {
  [ "${#CREATED_IDS[@]}" -eq 0 ] && return 0
  [ -z "$PSQL" ] && return 0

  local ids
  ids="$(IFS=,; printf '%s' "${CREATED_IDS[*]}")"
  sql "DELETE FROM reservations WHERE screening_id IN ($ids)" >/dev/null
  sql "DELETE FROM screenings WHERE id IN ($ids) AND movie_title LIKE 'E2E %'" >/dev/null
  printf 'Cleaned up test screening(s) with id %s\n' "$ids"
}

cleanup() {
  stop_process "$API_PID"
  stop_process "$JAVA_PID"
  delete_created_rows
  rm -rf "$TMP_DIR"
}
trap cleanup EXIT

# ------------------------------------------------------------ prerequisites --

printf '== Prerequisites ==\n'

PSQL="$(find_psql)" || {
  printf 'psql was not found. Add it to PATH or install PostgreSQL.\n' >&2
  exit 2
}

command -v curl >/dev/null 2>&1 || { printf 'curl is required.\n' >&2; exit 2; }
command -v dotnet >/dev/null 2>&1 || { printf 'The .NET SDK is required.\n' >&2; exit 2; }
command -v java >/dev/null 2>&1 || { printf 'A JDK is required.\n' >&2; exit 2; }

if ! [ "$(sql 'SELECT 1')" = "1" ]; then
  printf 'Cannot query PostgreSQL at %s:%s (database %s).\n' \
    "$DB_HOST" "$DB_PORT" "$DB_NAME" >&2
  exit 2
fi

if port_open "$API_PORT"; then
  printf 'Port %s is already in use; stop the running Cinema API first.\n' \
    "$API_PORT" >&2
  exit 2
fi

if port_open "$GRPC_PORT"; then
  printf 'Port %s is already in use; stop the running Java application first.\n' \
    "$GRPC_PORT" >&2
  exit 2
fi

printf 'PostgreSQL reachable, ports %s and %s are free.\n' "$API_PORT" "$GRPC_PORT"

# ---------------------------------------------------------- schema checks --

printf '\n== Database constraints ==\n'

assert_equals "1" \
  "$(sql "SELECT count(*) FROM pg_constraint WHERE conname = 'uq_reservations_screening_seat'")" \
  "Unique constraint on (screening_id, seat_number) still exists"

assert_equals "1" \
  "$(sql "SELECT count(*) FROM pg_constraint WHERE conname = 'uq_reservations_screening_student_email'")" \
  "Unique constraint on (screening_id, student_email) exists"

assert_equals "1" \
  "$(sql "SELECT count(*) FROM pg_constraint WHERE conname = 'fk_reservations_screening'")" \
  "Foreign key to screenings still exists"

assert_equals "4" \
  "$(sql "SELECT max(version::int) FROM flyway_schema_history WHERE success")" \
  "Flyway applied all four migrations"

assert_equals "3" \
  "$(sql "SELECT count(*) FROM information_schema.columns
          WHERE table_name = 'reservations'
            AND column_name IN ('first_name', 'last_name', 'student_email')
            AND is_nullable = 'NO'")" \
  "Student columns exist and are NOT NULL"

# -------------------------------------------------------------- start stack --

printf '\n== Starting the Java application ==\n'

if ! (cd "$JAVA_DIR" && ./mvnw -B -q -DskipTests package); then
  printf 'The Java application could not be built.\n' >&2
  exit 2
fi

if [ ! -f "$JAR" ]; then
  printf 'Expected jar not found: %s\n' "$JAR" >&2
  exit 2
fi

(cd "$JAVA_DIR" && exec java -jar "$JAR") > "$JAVA_LOG" 2>&1 &
JAVA_PID=$!

if ! wait_for_port "$GRPC_PORT" 90; then
  printf 'The Java gRPC server did not start. Log tail:\n' >&2
  tail -30 "$JAVA_LOG" >&2
  exit 2
fi

printf 'Java gRPC server is listening on %s.\n' "$GRPC_PORT"

printf '\n== Starting the C# Web API ==\n'

if ! (cd "$API_DIR" && dotnet build --nologo -v quiet); then
  printf 'The C# Web API could not be built.\n' >&2
  exit 2
fi

(cd "$API_DIR" && exec dotnet run --no-build --urls "$API_URL") > "$API_LOG" 2>&1 &
API_PID=$!

if ! wait_for_port "$API_PORT" 90; then
  printf 'The C# Web API did not start. Log tail:\n' >&2
  tail -30 "$API_LOG" >&2
  exit 2
fi

printf 'C# Web API is listening on %s.\n' "$API_URL"

# --------------------------------------------------------------- fixtures --

MARKER="E2E $(date +%Y%m%d%H%M%S)"
LAST_SCREENING_ID=""

# Sets LAST_SCREENING_ID; never prints to stdout, because it is called from
# places that would otherwise swallow the assertion output.
create_screening() {
  local title="$1"
  request POST "$API_URL/api/screenings" \
    "{\"movieTitle\":\"$title\",\"startTime\":\"2030-06-15T19:30:00\",\"room\":\"Sal E2E\"}"
  assert_equals "201" "$STATUS" "POST screening '$title' returns 201"
  LAST_SCREENING_ID="$(json_id "$BODY")"
  if [ -n "$LAST_SCREENING_ID" ]; then
    CREATED_IDS+=("$LAST_SCREENING_ID")
  else
    record_fail "created screening '$title' returns a generated id (body: $BODY)"
  fi
}

printf '\n== Fixtures ==\n'

create_screening "$MARKER Movie"
SCREENING_ID="$LAST_SCREENING_ID"

create_screening "$MARKER Other Movie"
SECOND_SCREENING_ID="$LAST_SCREENING_ID"

request GET "$API_URL/api/screenings"
assert_equals "200" "$STATUS" "GET /api/screenings returns 200"
assert_contains "$MARKER Movie" "$BODY" "List Screenings still returns the new screening"

request GET "$API_URL/api/screenings/$SCREENING_ID/reservations"
assert_equals "200" "$STATUS" "GET reservations of a fresh screening returns 200"
assert_equals "[]" "$BODY" "A fresh screening has no reservations"

# --------------------------------------------------------------- happy path --

printf '\n== Happy path ==\n'

request POST "$API_URL/api/screenings/$SCREENING_ID/reservations" \
  '{"firstName":"Ada","lastName":"Lovelace","studentEmail":"Ada@VIA.dk","seatNumber":"B3"}'

assert_equals "201" "$STATUS" "Reserving one seat returns 201"
assert_equals "/api/screenings/$SCREENING_ID/reservations" "$LOCATION" \
  "201 Created advertises the reservation collection"

RESERVATION_ID="$(json_id "$BODY")"
if [ -n "$RESERVATION_ID" ]; then
  record_pass "POST response contains generated reservation id $RESERVATION_ID"
else
  record_fail "POST response contains a generated reservation id (body: $BODY)"
fi

assert_contains '"screeningId":' "$BODY" "POST response contains the screening id"
assert_contains '"seatNumber":"B3"' "$BODY" "POST response contains the saved seat"
assert_contains '"firstName":"Ada"' "$BODY" "POST response returns the first name"
assert_contains '"lastName":"Lovelace"' "$BODY" "POST response returns the last name"
assert_contains '"studentEmail":"ada@via.dk"' "$BODY" \
  "POST response returns the normalised student email"

assert_equals "1" \
  "$(sql "SELECT count(*) FROM reservations
          WHERE screening_id = $SCREENING_ID
            AND seat_number = 'B3'
            AND first_name = 'Ada'
            AND last_name = 'Lovelace'
            AND student_email = 'ada@via.dk'")" \
  "PostgreSQL stores the reservation with its student details"

request GET "$API_URL/api/screenings/$SCREENING_ID/reservations"
assert_equals "200" "$STATUS" "GET reservations returns 200"
assert_contains '"seatNumber":"B3"' "$BODY" "GET reservations returns the reserved seat"
case "$BODY" in
  *'"studentEmail"'*) record_fail "GET reservations must not expose the student's email" ;;
  *) record_pass "GET reservations does not expose the student's email" ;;
esac

# ------------------------------------------------------------------ conflicts --

printf '\n== Duplicate protection ==\n'

request POST "$API_URL/api/screenings/$SCREENING_ID/reservations" \
  '{"firstName":"Grace","lastName":"Hopper","studentEmail":"grace@via.dk","seatNumber":"B3"}'
assert_equals "409" "$STATUS" "Another student cannot take an occupied seat"
assert_contains "already reserved" "$BODY" "The conflict explains the occupied seat"

request POST "$API_URL/api/screenings/$SCREENING_ID/reservations" \
  '{"firstName":"Ada","lastName":"Lovelace","studentEmail":"  ADA@via.DK  ","seatNumber":"C4"}'
assert_equals "409" "$STATUS" "The same student cannot reserve the screening twice"
assert_contains "already has a reservation" "$BODY" \
  "The conflict explains the duplicate student"
assert_equals "0" \
  "$(sql "SELECT count(*) FROM reservations
          WHERE screening_id = $SCREENING_ID AND seat_number = 'C4'")" \
  "The rejected duplicate created no row"

request POST "$API_URL/api/screenings/$SECOND_SCREENING_ID/reservations" \
  '{"firstName":"Ada","lastName":"Lovelace","studentEmail":"ada@via.dk","seatNumber":"B3"}'
assert_equals "201" "$STATUS" "The same student may reserve a different screening"

# --------------------------------------------------------- invalid requests --

printf '\n== Invalid requests ==\n'

request POST "$API_URL/api/screenings/$SCREENING_ID/reservations" \
  '{"firstName":"Ada","lastName":"Lovelace","studentEmail":"not-an-email","seatNumber":"D5"}'
assert_equals "400" "$STATUS" "An invalid email returns 400"
assert_contains "studentEmail" "$BODY" "The message names the email field"

request POST "$API_URL/api/screenings/$SCREENING_ID/reservations" \
  '{"firstName":"","lastName":"Lovelace","studentEmail":"grace@via.dk","seatNumber":"D5"}'
assert_equals "400" "$STATUS" "An empty first name returns 400"
assert_contains "firstName" "$BODY" "The message names the first name field"

request POST "$API_URL/api/screenings/$SCREENING_ID/reservations" \
  '{"firstName":"Grace","lastName":"Hopper","studentEmail":"grace@via.dk"}'
assert_equals "400" "$STATUS" "A missing seat returns 400"

request POST "$API_URL/api/screenings/999999/reservations" \
  '{"firstName":"Ada","lastName":"Lovelace","studentEmail":"ada@via.dk","seatNumber":"A1"}'
assert_equals "404" "$STATUS" "An unknown screening returns 404"

request GET "$API_URL/api/screenings/999999/reservations"
assert_equals "404" "$STATUS" "GET reservations of an unknown screening returns 404"

assert_equals "1" \
  "$(sql "SELECT count(*) FROM reservations WHERE screening_id = $SCREENING_ID")" \
  "Rejected requests created no extra rows"

# --------------------------------------------------- Java server unavailable --

printf '\n== Java gRPC server unavailable ==\n'

stop_process "$JAVA_PID"
JAVA_PID=""

if wait_for_port_closed "$GRPC_PORT" 30; then
  record_pass "Java gRPC server stopped"
else
  record_fail "Java gRPC server stopped"
fi

request POST "$API_URL/api/screenings/$SCREENING_ID/reservations" \
  '{"firstName":"Grace","lastName":"Hopper","studentEmail":"grace@via.dk","seatNumber":"E6"}'
assert_equals "503" "$STATUS" "POST returns 503 while the gRPC server is down"

request GET "$API_URL/api/screenings/$SCREENING_ID/reservations"
assert_equals "503" "$STATUS" "GET returns 503 while the gRPC server is down"

assert_equals "0" \
  "$(sql "SELECT count(*) FROM reservations
          WHERE screening_id = $SCREENING_ID AND seat_number = 'E6'")" \
  "No row was created while the gRPC server was down"

# ------------------------------------------------------------------ summary --

printf '\n== Summary ==\n'
printf '%s checks, %s failure(s)\n' "$CHECKS" "$FAILURES"

if [ "$FAILURES" -ne 0 ]; then
  printf 'End-to-end run FAILED.\n'
  exit 1
fi

printf 'End-to-end run passed.\n'
exit 0
