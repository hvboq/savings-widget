#!/usr/bin/env bash
set -euo pipefail
export LC_ALL=C

if [ "$#" -ne 2 ]; then
  printf 'Usage: %s <release-tag> <expected-sha>\n' "$0" >&2
  exit 2
fi

release_tag="$1"
expected_sha="$2"
repo="${GITHUB_REPOSITORY:-}"

if [ -z "$repo" ] || ! [[ "$repo" =~ ^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$ ]]; then
  printf '::error::유효하지 않은 GITHUB_REPOSITORY 값입니다: %s\n' "$repo" >&2
  exit 1
fi

if ! [[ "$release_tag" =~ ^v[0-9A-Za-z][0-9A-Za-z._+-]{0,63}$ ]] || [[ "$release_tag" == *".."* ]]; then
  printf '::error::유효하지 않은 릴리스 태그 형식입니다. (v로 시작, 최대 65자, '\''..'\'' 없는 [0-9A-Za-z._+-] 만 허용)\n' >&2
  exit 1
fi

sha_regex='^([0-9a-f]{40}|[0-9a-f]{64})$'

if ! [[ "$expected_sha" =~ $sha_regex ]]; then
  printf '::error::유효하지 않은 기대 커밋 SHA 형식입니다: %s\n' "$expected_sha" >&2
  exit 1
fi

encoded_tag="${release_tag//+/%2B}"
tag_ref_jq='(if type == "array" then .[] else . end) | "\(.ref) \(.object.type) \(.object.sha)"'

set +e
tag_ref_output="$(gh api "repos/${repo}/git/ref/tags/${encoded_tag}" --jq "$tag_ref_jq" 2>&1)"
tag_ref_status=$?
set -e

tag_exists=false
tag_obj_type=""
tag_obj_sha=""

if [ "$tag_ref_status" -eq 0 ]; then
  while IFS=' ' read -r ref_path obj_type obj_sha; do
    if [ "$ref_path" = "refs/tags/${release_tag}" ]; then
      tag_exists=true
      tag_obj_type="$obj_type"
      tag_obj_sha="$obj_sha"
      break
    fi
  done <<< "$tag_ref_output"
elif printf '%s\n' "$tag_ref_output" | grep -iE 'http 404|404 not found|"status"[[:space:]]*:[[:space:]]*"404"' >/dev/null; then
  tag_exists=false
else
  printf '%s\n' "$tag_ref_output" >&2
  printf '::error::원격 태그(%s) 조회에 실패했습니다 (exit=%s).\n' "$release_tag" "$tag_ref_status" >&2
  exit 1
fi

if [ "$tag_exists" != "true" ]; then
  printf 'exists=false\n'
  exit 0
fi

deref_hops=0
while [ "$tag_obj_type" = "tag" ]; do
  deref_hops=$((deref_hops + 1))
  if [ "$deref_hops" -gt 5 ]; then
    printf '::error::원격 태그(%s)의 annotated tag 중첩 한도를 초과했습니다.\n' "$release_tag" >&2
    exit 1
  fi
  if ! [[ "$tag_obj_sha" =~ $sha_regex ]]; then
    printf '::error::원격 태그(%s)의 SHA 형식이 유효하지 않습니다: %s\n' "$release_tag" "$tag_obj_sha" >&2
    exit 1
  fi
  if ! tag_obj_output="$(gh api "repos/${repo}/git/tags/${tag_obj_sha}" --jq '"\(.object.type) \(.object.sha)"' 2>&1)"; then
    printf '%s\n' "$tag_obj_output" >&2
    printf '::error::원격 태그(%s) 오브젝트(%s) 조회에 실패했습니다.\n' "$release_tag" "$tag_obj_sha" >&2
    exit 1
  fi
  IFS=' ' read -r tag_obj_type tag_obj_sha <<< "$tag_obj_output"
done

if [ "$tag_obj_type" != "commit" ] || ! [[ "$tag_obj_sha" =~ $sha_regex ]]; then
  printf '::error::원격 태그(%s)가 유효한 커밋을 가리키지 않습니다 (%s %s).\n' "$release_tag" "$tag_obj_type" "$tag_obj_sha" >&2
  exit 1
fi

if [ "$tag_obj_sha" != "$expected_sha" ]; then
  printf '::error::원격 태그 %s이(가) 현재 커밋(%s)이 아닌 다른 커밋(%s)을 가리키고 있습니다.\n' "$release_tag" "$expected_sha" "$tag_obj_sha" >&2
  exit 1
fi

printf 'exists=true\n'
