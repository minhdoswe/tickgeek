#!/usr/bin/env bash
# Sends release/backend-image to the VPS over SSH, then prints a short verdict.
# Exits with ssh's code, which is deploy.sh's code unless the connection failed.
set -euo pipefail

readonly EXIT_UNHEALTHY=1
readonly EXIT_REJECTED=2
readonly EXIT_SSH_FAILED=255
readonly CONNECT_TIMEOUT_SECONDS=20
# How deploy.sh starts the lines that announce a step or explain a failure.
readonly STEP_PATTERN='^(pulling|restarting) '
readonly REASON_PATTERN='^(FAILED|rejected):'

work_dir=$(mktemp -d)
trap 'rm -rf "$work_dir"' EXIT
log="$work_dir/deploy.log"

run_remote_deploy() {
  printf '%s\n' "$SSH_PRIVATE_KEY" > "$work_dir/key"
  printf '%s\n' "$SSH_KNOWN_HOSTS" > "$work_dir/known_hosts"
  chmod 600 "$work_dir/key"

  # The VPS runs deploy.sh whatever we send; this line is its only input.
  ssh -i "$work_dir/key" \
    -o IdentitiesOnly=yes -o BatchMode=yes -o ConnectTimeout="$CONNECT_TIMEOUT_SECONDS" \
    -o StrictHostKeyChecking=yes -o UserKnownHostsFile="$work_dir/known_hosts" \
    "$SSH_USER@$SSH_HOST" "$DEPLOY_ENVIRONMENT $(cat release/backend-image)" 2>&1 | tee "$log"
}

last_line_matching() {
  grep -E "$1" "$log" | tail -n 1 || true
}

failure_meaning() {
  case "$1" in
    "$EXIT_UNHEALTHY") echo "deploy.sh failed" ;;
    "$EXIT_REJECTED") echo "request rejected" ;;
    "$EXIT_SSH_FAILED") echo "SSH connection failed" ;;
    *) echo "unexpected error" ;;
  esac
}

# Workflow commands need %, CR and LF escaped.
escape_annotation() {
  local text=${1//'%'/'%25'}
  text=${text//$'\r'/'%0D'}
  printf '%s' "${text//$'\n'/'%0A'}"
}

report_success() {
  local title="✅ ${DEPLOY_ENVIRONMENT^} deployed"
  echo "$title"
  echo "### $title" >> "$GITHUB_STEP_SUMMARY"
}

report_failure() {
  local exit_code=$1 title step reason
  title="${DEPLOY_ENVIRONMENT^} deploy failed (exit $exit_code: $(failure_meaning "$exit_code"))"
  step=$(last_line_matching "$STEP_PATTERN")
  reason=$(last_line_matching "$REASON_PATTERN")
  [[ -n "$reason" ]] || reason=$(last_line_matching '[^[:space:]]')
  step=${step:-none reported}
  reason=${reason:-no output}

  printf '\n❌ %s\n   Last step: %s\n   Reason:    %s\n' "$title" "$step" "$reason"
  # Indented by four spaces so Markdown shows the server's text as it is.
  printf '### ❌ %s\n\n    Last step: %s\n    Reason:    %s\n' \
    "$title" "$step" "$reason" >> "$GITHUB_STEP_SUMMARY"
  echo "::error title=$(escape_annotation "$title")::$(escape_annotation "$reason")"
}

exit_code=0
run_remote_deploy || exit_code=$?
if ((exit_code == 0)); then
  report_success
else
  report_failure "$exit_code"
fi
exit "$exit_code"
