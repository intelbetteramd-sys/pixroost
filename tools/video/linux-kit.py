"""Assemble a private Linux amd64 video check package locally. Never publish the result."""
import argparse
import json
import os
from pathlib import Path
import platform
import shutil
import subprocess as sp
import tempfile

import prepare

HERE = Path(__file__).resolve().parent
SYNC = HERE.parents[1] / "docs/tech/spikes/desktop-video/sync"
PACKAGE = "pixroost-video-check"
CONTROL = f"""Package: {PACKAGE}
Version: 1.0-1
Architecture: amd64
Maintainer: Pixroost <pixroost@localhost>
Depends: bubblewrap, libc6, libgcc-s1, libstdc++6, zlib1g, libasound2t64 | libasound2, libfontconfig1, libfreetype6,
 libgl1, libx11-6, libxext6, libxi6, libxrender1, libxrandr2, libxtst6, libxinerama1, libxcursor1
Description: Pixroost desktop video check for private local testing
"""

# Dereference Debian's shared copyright links inside the image, before exporting any files.
EXPORT = r"""
RUN set -eu; mkdir /licenses; \
    dpkg-query -W -f='${binary:Package}\t${Version}\n' > /licenses/packages.tsv; \
    cp -RL /usr/share/common-licenses /licenses/; \
    cd /usr/share/doc; cp -L --parents */copyright /licenses/
"""


def engine(image, work):
    context = work / "context"
    context.mkdir()
    shutil.copyfile(SYNC / "restrict.py", context / "restrict.py")
    recipe = (SYNC / "Dockerfile").read_text(encoding="utf-8")
    (context / "Dockerfile").write_text(recipe + EXPORT, encoding="utf-8")
    iid = work / "id"
    sp.run(["docker", "build", "--platform=linux/amd64", "--iidfile", iid, context], check=True)
    cid = sp.check_output(["docker", "create", iid.read_text().strip()], text=True).strip()
    try:
        libs = work / "libs"
        sp.run(["docker", "cp", f"{cid}:/usr/lib/x86_64-linux-gnu", libs], check=True)
        sp.run(["docker", "cp", f"{cid}:/licenses", image / "debian-licenses"], check=True)
        prepare.linux(image / "lib", libs)
    finally:
        sp.run(["docker", "rm", cid], check=True, stdout=sp.DEVNULL)


def load(path):
    with path.open(encoding="utf-8") as stream:
        return json.load(stream)


def build(source, output, expected, *, inventory_only=False):
    if inventory_only:
        if os.getenv("GITHUB_ACTIONS") != "true" or os.getenv("PIXROOST_RUNNER") != "github-hosted":
            raise SystemExit("A hosted CI run is required for the initial inventory")
    elif not expected:
        raise SystemExit("A reference inventory is required")
    if platform.system() != "Linux" or platform.machine() != "x86_64":
        raise SystemExit("Linux amd64 required")
    source = source.resolve(strict=True)
    output = output.absolute()
    if output.resolve().is_relative_to(source):
        raise SystemExit("Choose an output directory outside the source image")
    launchers = (source / "bin/Pixroost", source / "lib/runtime/bin/java")
    if not all(path.is_file() and os.access(path, os.X_OK) for path in launchers):
        raise SystemExit("Expected executable bin/Pixroost and lib/runtime/bin/java")
    if len(list((source / "lib/app").glob("pixroost-decoder*.jar"))) != 1:
        raise SystemExit("Expected one decoder JAR. Use the decoder verification image.")
    reference = load(expected) if expected else None
    output.mkdir()
    root = output.resolve() / "root"
    image = root / "usr/lib" / PACKAGE
    shutil.copytree(source, image, symlinks=True)
    for path in image.rglob("*"):
        if path.is_symlink() and (path.readlink().is_absolute() or not path.resolve(strict=True).is_relative_to(image)):
            raise SystemExit(f"Non-portable image link: {path}")
    if (image / "lib").is_symlink() or (image / "lib/engine").exists() or (image / "debian-licenses").exists():
        raise SystemExit("Expected an unmodified jpackage image")
    with tempfile.TemporaryDirectory(dir=root.parent) as work:
        engine(image, Path(work))
    inventory = output / "inventory.json"
    sp.run(["python3", "-B", HERE / "candidate.py", "seal", "--image", image, "--inventory", inventory], check=True)
    if inventory_only:
        return
    actual = load(inventory)
    if actual != reference:
        raise SystemExit("Inventory differs from CI. Package refused.")
    desktop = root / "usr/share/applications/pixroost-video-check.desktop"
    desktop.parent.mkdir(parents=True)
    desktop.write_text("""[Desktop Entry]
Type=Application
Name=Pixroost Video Check
Exec=/usr/lib/pixroost-video-check/bin/Pixroost
Terminal=false
Categories=Graphics;Photography;
""", encoding="utf-8")
    # Do not preserve a builder's group-writable cache permissions in an administrative installation.
    for path in [root, *root.rglob("*")]:
        if not path.is_symlink():
            path.chmod(path.stat().st_mode & 0o755)
    (root / "DEBIAN").mkdir()
    (root / "DEBIAN/control").write_text(CONTROL, encoding="utf-8")
    sp.run(["dpkg-deb", "--root-owner-group", "-Zgzip", "-z3", "--build", root, output / f"{PACKAGE}.deb"], check=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=["build", "inventory"])
    parser.add_argument("--image", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--expected", type=Path, help="Require a matching CI inventory before packaging")
    args = parser.parse_args()
    os.umask(0o022)
    if (args.command == "build") != bool(args.expected):
        parser.error("build requires --expected; inventory does not accept it")
    build(args.image, args.output, args.expected, inventory_only=args.command == "inventory")
