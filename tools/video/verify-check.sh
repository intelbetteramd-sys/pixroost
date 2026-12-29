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
python3 -B tools/video/linux-kit.py inventory --image image --output "$work/first"
test ! -e "$work/first/pixroost-video-check.deb"
if python3 -B tools/video/linux-kit.py build --image image --output "$work/unpinned"; then exit 1; fi
cp "$work/first/inventory.json" .
if find image -type f \( -name 'libvlc*' -o -name '*_plugin.so' -o -name 'plugins.dat' \) | grep .; then exit 1; fi
tar -czf "$RUNNER_TEMP/pixroost-video-check-linux-amd64.tar.gz" image tools docs inventory.json LICENSE NOTICE
# Exercise the exact rebuild instructions and compare the inventory before installation.
python3 -B tools/video/linux-kit.py build --image image --expected inventory.json --output "$work/checked"
root=/usr/lib/pixroost-video-check
test ! -e "$root"
sudo apt-get install -y --no-install-recommends "$work/checked/pixroost-video-check.deb"
check() {
    local status=0
    timeout 90 "$1/bin/Pixroost" --check-video-installation || status=$?
    echo "Installed launcher check: $status (expected $2)"
    test "$status" = "$2"
}
check "$work/checked/root/usr/lib/pixroost-video-check" 3
stat -c '%n %u %a' /usr/lib /usr /usr/bin /usr/bin/bwrap "$root" "$root/lib/runtime"
cmp inventory.json "$root/legal/inventory.json"
check "$root" 0
# Two disposable sentinels. First change the inventory, then test an untrusted file owner
# outside the inventory. No executable files are changed and permissions are never widened.
for probe in "$root/lib/engine/extra-module.test" "$root/legal/owner.test"; do
    owner=root
    if [[ "$probe" == */legal/* ]]; then owner=$(id -u); fi
    test ! -e "$probe"
    sudo install -m 0444 -o "$owner" /dev/null "$probe"
    check "$root" 3
    sudo unlink "$probe"
done
check "$root" 0
