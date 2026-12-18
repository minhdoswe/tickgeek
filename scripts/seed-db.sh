#!/usr/bin/env bash
# Loads the blocked_name_words list into one environment's database.
#
#   scripts/seed-db.sh local | staging | prod
#
# The word list and the connection URLs live outside the repo, in ~/.tickgeek/
# (set TICKGEEK_SEED_DIR to use another folder):
#   blocked_name_words.sql   the SQL that inserts the words
#   <env>.env                one line: DB_URL=postgresql://user:pass@host:5432/db?sslmode=require
# DB_URL uses the psql form (postgresql://...), not the jdbc: form the app uses.
set -euo pipefail

SEED_DIR="${TICKGEEK_SEED_DIR:-$HOME/.tickgeek}"
SQL_FILE="$SEED_DIR/blocked_name_words.sql"

# Set by the functions below.
env_name=""
env_file=""
db_url=""

# Prints a message to stderr and stops the script.
die() {
  echo "$1" >&2
  exit "${2:-1}"
}

# Reads the environment name from the first argument. Anything but the three known names is refused.
parse_environment() {
  env_name="${1:-}"
  case "$env_name" in
    local | staging | prod) ;;
    *) die "usage: $0 local|staging|prod" 2 ;;
  esac
  env_file="$SEED_DIR/$env_name.env"
}

# Fails early, with a clear message, if psql or one of the two files is missing.
check_requirements() {
  command -v psql >/dev/null || die "psql is not installed"
  [ -f "$SQL_FILE" ] || die "missing $SQL_FILE"
  [ -f "$env_file" ] || die "missing $env_file (needs a DB_URL=... line)"
}

# Takes DB_URL out of the env file and checks it is in psql form.
load_db_url() {
  # Reads the line as text and does not source the file, so the file can't run commands.
  # sed prints only the line that starts with DB_URL= and removes that prefix:
  #   DB_URL=postgresql://u:p@host/db  ->  postgresql://u:p@host/db
  db_url="$(sed -n 's/^DB_URL=//p' "$env_file" | head -n 1)"
  [ -n "$db_url" ] || die "no DB_URL=... line in $env_file"

  case "$db_url" in
    postgres://* | postgresql://*) ;;
    *) die "DB_URL must start with postgresql:// (not jdbc:)" ;;
  esac
}

# Shows where the script is about to write, without the user name and password.
show_target() {
  # The first expression removes the scheme and the user:password@ part, the second removes ?options:
  #   postgresql://u:secret@db.example.com:5432/app?sslmode=require  ->  db.example.com:5432/app
  local target
  target="$(printf '%s' "$db_url" | sed -E 's#^[a-z]+://([^@/]*@)?##; s#\?.*$##')"
  echo "Environment: $env_name"
  echo "Database:    $target"
}

# For prod only: waits until you type "prod", so a wrong argument can't write to production.
confirm_if_prod() {
  [ "$env_name" = "prod" ] || return 0
  local answer
  read -r -p 'This writes to PRODUCTION. Type "prod" to continue: ' answer
  [ "$answer" = "prod" ] || die "cancelled"
}

# Runs the SQL file, then prints the row count so you can see that it worked.
# ON_ERROR_STOP makes psql stop at the first SQL error.
run_seed() {
  psql "$db_url" -v ON_ERROR_STOP=1 -f "$SQL_FILE"
  psql "$db_url" -tAc "SELECT count(*) || ' rows in blocked_name_words' FROM blocked_name_words"
}

main() {
  parse_environment "$@"
  check_requirements
  load_db_url
  show_target
  confirm_if_prod
  run_seed
}

main "$@"
