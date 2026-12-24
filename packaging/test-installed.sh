#!/usr/bin/env bash
# Run inside a clean target Linux VM or a disposable CI container.
set -euo pipefail

case "${1:-}" in
  /*.deb) package="$1" ;;
  *) echo "Pass an absolute .deb path." >&2; exit 2 ;;
esac
version="$(dpkg-deb -f "$package" Version)"
arch="$(dpkg-deb -f "$package" Architecture)"
test "$arch" = "$(dpkg --print-architecture)"
dpkg-deb --contents "$package"
DEBIAN_FRONTEND=noninteractive apt-get install -y "$package"
test "$(dpkg-query -W -f='${Version}' linuxcare-ai)" = "$version"

temp="$(mktemp -d)"
pid=
cleanup() {
  if [[ -n "$pid" ]]; then
    kill -TERM "$pid" 2>/dev/null || true
    wait "$pid" 2>/dev/null || true
  fi
  rm -r "$temp"
}
trap cleanup EXIT
export LINUXCARE_USERNAME=operator
export LINUXCARE_PASSWORD="$(python3 -c 'import secrets; print(secrets.token_urlsafe(32))')"
export LINUXCARE_AGENT_TOKEN="$(python3 -c 'import secrets; print(secrets.token_urlsafe(32))')"
export LINUXCARE_API_PORT=18080
export LINUXCARE_AGENT_PORT=18765
cd "$temp"
python3 /usr/lib/linuxcare-ai/start.py --installed --db h2 --smoke-test > startup.log 2>&1 &
pid=$!
deadline=$((SECONDS + 90))
until grep -q 'Smoke checks passed' startup.log; do
  if ! kill -0 "$pid" 2>/dev/null || (( SECONDS >= deadline )); then
    cat startup.log
    exit 1
  fi
  sleep 1
done
grep 'Smoke checks passed' startup.log
echo "Installed package smoke passed for $arch."
