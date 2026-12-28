#!/usr/bin/env bash
# Disposable hosted runner. Extract the pinned distribution libraries for a native bwrap launch.
set -euo pipefail
test "${GITHUB_ACTIONS:-}" = true
test "${RUNNER_OS:-}" = Linux
work="$(mktemp -d "$RUNNER_TEMP/pixroost-deb.XXXXXXXX")"
debs=(apps/desktop/build/compose/binaries/main/deb/*.deb)
test "${#debs[@]}" -eq 1
dpkg-deb --contents "${debs[0]}" > "$work/files"
if grep -Ei '/(libvlc[^/]*|plugins\.dat|[^/]*_plugin\.so)( -> .*|$)' "$work/files"; then
    echo 'Unexpected native VLC payload' >&2
    exit 1
fi
package="$(dpkg-deb --field "${debs[0]}" Package)"
# Minimal hosted images lack the standard XDG directory used by jpackage's desktop menu script.
sudo install -d /usr/share/desktop-directories
sudo apt-get install --no-install-recommends -y "./${debs[0]}"
launcher="$(dpkg-query -L "$package" | grep -E '^/opt/[^/]+/bin/[^/]+$' | head -1)"
test -x "$launcher"
image="$(dirname "$(dirname "$launcher")")/lib"
test -x "$image/runtime/bin/java"
# No mount of the checkout or the media source into a container. No container process runs.
mkdir "$work/image"
cp docs/tech/spikes/desktop-video/sync/{Dockerfile,restrict.py} "$work/image/"
docker build --iidfile "$work/id" "$work/image"
cid="$(docker create "$(cat "$work/id")")"
trap 'docker rm "$cid" >/dev/null' EXIT
docker cp "$cid:/usr/lib/x86_64-linux-gnu" "$work/libs"
encoders=("$RUNNER_TEMP"/fixture-tools/imageio_ffmpeg/binaries/ffmpeg-linux-*)
test "${#encoders[@]}" -eq 1
test -x "${encoders[0]}"
python3 -B tools/video/prepare.py --ffmpeg "${encoders[0]}" --image "$image" --libs "$work/libs" --output apps/desktop/build/decoder-test
# No relaxation of host namespace policy is permitted. Exercise the exact packaged JVM first.
fixture="$PWD/apps/desktop/build/decoder-test"
test -x "$fixture/engine/ld-linux-x86-64.so.2"
test -x "$fixture/jre/bin/java"
test -f "$fixture/engine/libvlc.so.5"
test -f "$fixture/engine/libseccomp.so.2"
/usr/bin/bwrap --unshare-all --die-with-parent --new-session --cap-drop ALL --clearenv \
    --setenv LANG C.UTF-8 --setenv HOME /tmp --proc /proc --dev /dev --tmpfs /tmp \
    --ro-bind "$fixture/engine" /usr/lib/x86_64-linux-gnu --symlink usr/lib /lib \
    --symlink /usr/lib/x86_64-linux-gnu/ld-linux-x86-64.so.2 /lib64/ld-linux-x86-64.so.2 \
    --ro-bind "$fixture/jre" /runtime --ro-bind "$fixture/worker/pixroost-decoder.jar" /worker.jar \
    --chdir / -- /runtime/bin/java -XX:-UsePerfData -version
# The normal app starts with the release allowlist empty, independent of the test dependency tree.
xvfb-run -a bash -euc '
    "$1" &
    pid=$!
    trap "kill $pid 2>/dev/null || true" EXIT
    sleep 12
    kill -0 "$pid"
' check "$launcher"
