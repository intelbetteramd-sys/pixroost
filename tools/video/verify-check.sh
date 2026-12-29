#!/usr/bin/env bash
# Build the user kit without VLC, then exercise the local-only installer it produces.
set -euo pipefail
test "${GITHUB_ACTIONS:-}" = true
test "${PIXROOST_RUNNER:-}" = github-hosted
export PYTHONDONTWRITEBYTECODE=1
work=$(mktemp -d "$RUNNER_TEMP/video-kit.XXXXXXXX")
kit="$work/kit"
mkdir -p "$kit/tools/video" "$kit/docs/tech/spikes/desktop-video/sync"
cp -a apps/desktop/build/compose/binaries/main/app/Pixroost "$kit/image"
cp LICENSE NOTICE "$kit/"
cp tools/video/{linux-kit.py,candidate.py,prepare.py,NOTICES.txt} "$kit/tools/video/"
cp apps/desktop/build/decoder-test/repeated.mp4 "$kit/tools/video/"
cp docs/tech/spikes/desktop-video/sync/{Dockerfile,restrict.py,run.py} "$kit/docs/tech/spikes/desktop-video/sync/"
cd "$kit"
python3 -B tools/video/linux-kit.py build --image image --output "$work/first"
cp "$work/first/inventory.json" .
if find image -type f \( -name 'libvlc*' -o -name '*_plugin.so' -o -name 'plugins.dat' \) | grep .; then exit 1; fi
tar -czf "$RUNNER_TEMP/pixroost-video-check-linux-amd64.tar.gz" image tools docs inventory.json LICENSE NOTICE
# Exercise the exact rebuild instructions and compare the inventory before installation.
python3 -B tools/video/linux-kit.py build --image image --expected inventory.json --output "$work/checked"
root=/opt/pixroost-video-check
test ! -e "$root"
sudo apt-get install -y --no-install-recommends "$work/checked/pixroost-video-check.deb"
check() {
    local status=0
    timeout 90 "$1/bin/Pixroost" --check-video-installation || status=$?
    echo "Installed launcher check: $status (expected $2)"
    test "$status" = "$2"
}
check "$work/checked/root/opt/pixroost-video-check" 3
check "$root" 0
