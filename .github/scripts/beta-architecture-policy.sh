#!/usr/bin/env bash
set -euo pipefail

fail() {
  echo "::error::$1"
  exit 1
}

EVENT_NAME="${GITHUB_EVENT_NAME:-}"
BASE_REF="${BASE_REF:-}"
HEAD_REF="${HEAD_REF:-}"
BASE_SHA="${BASE_SHA:-}"
HEAD_SHA="${HEAD_SHA:-}"
BEFORE_SHA="${BEFORE_SHA:-}"

if [[ "$EVENT_NAME" == "pull_request" ]]; then
  [[ "$BASE_REF" == "Beta" ]] || fail "Beta policy: pull request base must be Beta (got: $BASE_REF)."
  [[ "$HEAD_REF" != "Alpha" ]] || fail "Beta policy: Alpha must never open a pull request into Beta."
  [[ -n "$BASE_SHA" && -n "$HEAD_SHA" ]] || fail "Beta policy: missing pull request commit SHAs."
  RANGE="$BASE_SHA..$HEAD_SHA"
elif [[ "$EVENT_NAME" == "push" ]]; then
  [[ "${GITHUB_REF_NAME:-}" == "Beta" ]] || fail "Beta policy: push workflow may run only on Beta."
  [[ -n "$HEAD_SHA" ]] || fail "Beta policy: missing pushed commit SHA."
  if [[ -n "$BEFORE_SHA" && "$BEFORE_SHA" != "0000000000000000000000000000000000000000" ]]; then
    RANGE="$BEFORE_SHA..$HEAD_SHA"
  else
    RANGE=""
  fi
else
  fail "Beta policy: unsupported event '$EVENT_NAME'."
fi

if [[ -n "$RANGE" ]]; then
  if ! git rev-parse --verify "$BASE_SHA^{commit}" >/dev/null 2>&1 && [[ "$EVENT_NAME" == "pull_request" ]]; then
    fail "Beta policy: PR base commit is unavailable in checkout."
  fi
  MERGES="$(git rev-list --merges "$RANGE" 2>/dev/null || true)"
  [[ -z "$MERGES" ]] || fail "Beta policy: merge commits are prohibited in the Beta change range. Rebuild the change on a linear Beta-based history."
fi

echo "Beta branch policy passed for event=$EVENT_NAME."
