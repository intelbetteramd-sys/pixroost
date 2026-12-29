"""Build a private hardware trial. No binaries from this directory go into public releases."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess as sp
import zipfile

from prepare import modules

ROOT = Path(__file__).resolve().parents[2]
NUGET = "3da3f37ee2b2b10e5c788d830a3b513658c36521ea1b0f966ed86eb69f41ef3c"
LGPL = "dc626520dcd53a22f727af3ee42c770e56c97a64fe3adb063799d8ab032fe551"
STAMP = "META-INF/pixroost-video-check"
SAMPLE = ROOT / "tools/video/repeated.mp4"


def checksum(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def extract_engine(archive, target):
    if checksum(archive) != NUGET:
        raise ValueError("Unexpected VideoLAN.LibVLC.Windows 3.0.24 package")
    target.mkdir()
    with zipfile.ZipFile(archive) as z:
        for name in ("libvlc.dll", "libvlccore.dll", *modules("dll")):
            file = target / name
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_bytes(z.read("build/x64/" + name))


def seal(image, inventory, sample):
    win = os.name == "nt"
    lib = image if win else image / "lib"
    runtime, app, engine = lib / "runtime", lib / "app", lib / "engine"
    java = runtime / "bin" / ("java.exe" if win else "java")
    jar, = [p for p in app.glob("desktop-*.jar") if re.fullmatch("desktop-[0-9a-f]+[.]jar", p.name)]
    worker, = app.glob("pixroost-decoder*.jar")
    if not engine.is_dir() or not java.is_file() or sample.stat().st_size > 65536:
        raise ValueError("Expected decoder image and a small generated calibration clip")
    # Keep the worker off the parent application classpath.
    config = app / "Pixroost.cfg"
    lines = config.read_text(encoding="utf-8").splitlines()
    worker_line, = [line for line in lines if line.startswith("app.classpath=") and line.endswith(worker.name)]
    lines.remove(worker_line)
    config.write_text("\n".join(lines) + "\n", encoding="utf-8")
    (lib / "worker").mkdir()
    worker = worker.rename(lib / "worker/pixroost-decoder.jar")
    digest = sp.check_output([java, "-cp", jar, "app.pixroost.desktop.video.RuntimeInventory",
                              engine, worker, runtime], text=True, timeout=120).strip()
    if not re.fullmatch("[0-9a-f]{64}", digest):
        raise ValueError("Invalid runtime inventory")
    with zipfile.ZipFile(jar, "a") as z:
        if STAMP + ".sha256" in z.namelist():
            raise ValueError("Input must be an unmodified application image")
        for suffix, data in [(".sha256", digest.encode("ascii")), (".mp4", sample.read_bytes())]:
            z.writestr(zipfile.ZipInfo(STAMP + suffix), data)
    notices = image / "legal"
    notices.mkdir()
    for name in ("LICENSE", "NOTICE"):
        shutil.copyfile(ROOT / name, notices / name)
    shutil.copyfile(ROOT / "tools/video/NOTICES.txt", notices / "video.txt")
    manifest = {"schema": 1, "runtime": digest, "app": checksum(jar), "worker": checksum(worker),
                "libraries": {p.relative_to(engine).as_posix(): checksum(p)
                              for p in sorted(engine.rglob("*")) if p.is_file()}}
    if win:
        manifest["package"] = NUGET
    else:
        manifest["debian"] = checksum(image / "debian-licenses/packages.tsv")
    inventory.write_text(json.dumps(manifest, sort_keys=True, indent=2) + "\n", encoding="utf-8")
    shutil.copyfile(inventory, notices / "inventory.json")


def windows(args):
    if os.name != "nt" or checksum(args.license) != LGPL:
        raise ValueError("Windows and the upstream LGPL text required")
    if args.output.resolve().is_relative_to(args.image.resolve()):
        raise ValueError("Choose an output outside the original image")
    args.output.mkdir()
    image = args.output.resolve() / "stage"
    shutil.copytree(args.image, image)
    extract_engine(args.nuget, image / "engine")
    seal(image, args.output / "inventory.json", args.sample)
    shutil.copyfile(args.license, image / "legal/COPYING.LIB")
    if args.compiler:
        sp.run([args.compiler, "/Q", "/DStage=" + str(image), "/O" + str(args.output.resolve()),
                ROOT / "tools/video/check.iss"], check=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest="action", required=True)
    linux = commands.add_parser("seal")
    linux.add_argument("--inventory", type=Path, required=True)
    win = commands.add_parser("windows")
    for cmd in (linux, win):
        cmd.add_argument("--image", type=Path, required=True)
        cmd.add_argument("--sample", type=Path, default=SAMPLE)
    for opt in ("output", "nuget", "license"):
        win.add_argument("--" + opt, type=Path, required=True)
    win.add_argument("--compiler", type=Path)
    opts = parser.parse_args()
    if opts.action == "windows":
        windows(opts)
    else:
        seal(opts.image.resolve(), opts.inventory, opts.sample)
