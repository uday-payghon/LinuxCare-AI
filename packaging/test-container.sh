#!/usr/bin/env bash
# Run the package installation test in a disposable Linux container.
set -euo pipefail

if [[ $# -ne 3 ]]; then
  echo "Usage: $0 ubuntu:24.04|debian:13-slim arm64|amd64 path-to-package" >&2
  exit 2
fi
case "$1" in ubuntu:24.04|debian:13-slim) image="$1" ;; *) exit 2 ;; esac
case "$2" in arm64|amd64) arch="$2" ;; *) exit 2 ;; esac
root="$(cd "$(dirname "$0")" && pwd)"
package_dir="$(cd "$(dirname "$3")" && pwd)"
package="$(basename "$3")"
docker run --rm --platform "linux/$arch" --init \
  --mount "type=bind,source=$root/test-installed.sh,target=/checks/test-installed.sh,readonly" \
  --mount "type=bind,source=$package_dir,target=/checks/packages,readonly" \
  "$image" bash -c 'apt-get update && bash /checks/test-installed.sh "$1"' -- "/checks/packages/$package"
