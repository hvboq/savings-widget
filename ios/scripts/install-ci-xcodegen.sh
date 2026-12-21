#!/usr/bin/env bash
set -euo pipefail

XCODEGEN_VERSION="2.49.1"
XCODEGEN_SHA256="85a9fc411a8d0c1679093b9cd56f6cc4d6b360758eb8a0819cc730e10730f63b"

install_dir="$(mktemp -d "${RUNNER_TEMP:?}/xcodegen.XXXXXX")"
trap 'rm -rf "$install_dir"' ERR
cd "$install_dir"
curl --fail --silent --show-error --location --retry 3 --tlsv1.2 --connect-timeout 15 --max-time 120 \
  --proto '=https' --proto-redir '=https' \
  "https://github.com/yonaskolb/XcodeGen/releases/download/${XCODEGEN_VERSION}/xcodegen.zip" -o xcodegen.zip
echo "${XCODEGEN_SHA256}  xcodegen.zip" | shasum -a 256 -c -
unzip -q xcodegen.zip
rm -f xcodegen.zip
test -x "$install_dir/xcodegen/bin/xcodegen"
trap - ERR
echo "$install_dir/xcodegen/bin" >> "${GITHUB_PATH:?}"
