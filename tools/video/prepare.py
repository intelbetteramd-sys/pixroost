"""Build a private diagnostic installation, never an installer or a VLC redistributable."""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess as sp
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "docs/tech/spikes/desktop-video/sync"))
from run import generate, VLC_SHA256

# No file, network, playlist, metadata, device, scripting or discovery modules.
PLUGINS = {
    "access": ["access_imem", "imem"],
    "demux": ["mp4"],
    "codec": ["avcodec"],
    "packetizer": ["packetizer_h264", "packetizer_mpeg4audio", "packetizer_copy"],
    "audio_filter": ["audio_format", "simple_channel_mixer", "trivial_channel_mixer", "ugly_resampler"],
    "audio_mixer": ["float_mixer", "integer_mixer"],
    "audio_output": ["amem"],
    "stream_filter": ["cache_block", "cache_read", "prefetch"],
    "video_chroma": ["swscale", "i420_rgb"],
    "video_output": ["vmem"],
}


def modules(ext):
    for group, names in PLUGINS.items():
        for name in names:
            yield f"plugins/{group}/lib{name}_plugin.{ext}"


def windows(root, archive):
    with archive.open("rb") as stream:
        if hashlib.sha256(stream.read()).hexdigest() != VLC_SHA256:
            raise ValueError("Unexpected VLC archive")
        stream.seek(0)
        with zipfile.ZipFile(stream) as z:
            for name in ["libvlc.dll", "libvlccore.dll", *modules("dll")]:
                target = root / "engine" / name
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(z.read("vlc-3.0.24/" + name))
    # These are disposable runtime files only. The media folder is never granted.
    for directory in ("jre", "worker", "engine"):
        sp.run([Path(os.environ["SystemRoot"]) / "System32/icacls.exe", root / directory,
                "/grant", "*S-1-15-2-2:(OI)(CI)(RX)", "/T", "/Q"], check=True, stdout=sp.DEVNULL)


def linux(root, lib):
    engine = root / "engine"
    engine.mkdir()
    # Resolve only regular libraries and in-tree package symlinks. No host paths in the staged tree.
    for source in lib.glob("*.so*"):
        if source.resolve().parent == lib and source.is_file():
            target = engine / source.name
            shutil.copyfile(source, target)
            # The ELF interpreter must retain execute permission even on a read-only mount.
            target.chmod(source.stat().st_mode & 0o755)
    for name in modules("so"):
        source = lib / "vlc" / name
        if not source.resolve(strict=True).is_relative_to(lib):
            raise ValueError("External plugin")
        target = engine / "vlc" / name
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(source, target)


def repeated_scene(ffmpeg, clip):
    # The scene at 5 s is identical to frame zero. It turns white 500 ms later.
    scene = ("color=black:size=640x360:rate=30:duration=8,"
             "drawbox=x=0:y=0:w=iw:h=ih:c=white:t=fill:enable='between(t,1,3)+gte(t,5.5)'")
    sp.run([ffmpeg, "-nostdin", "-loglevel", "error", "-f", "lavfi", "-i", scene,
            "-c:v", "libx264", "-preset", "ultrafast", "-profile:v", "baseline",
            "-threads", "2", "-g", "30", "-movflags", "+faststart", clip], check=True, timeout=60)


def prepare(args):
    root = args.output.resolve()
    root.mkdir()
    image = args.image.resolve(strict=True)
    (root / "worker").mkdir()
    jar, = (image / "app").glob("pixroost-decoder*.jar")
    if any("vlc" in f.name.lower() or "_plugin." in f.name for f in image.rglob("*")):
        raise ValueError("Decoder libraries must not be in the app package")
    shutil.copyfile(jar, root / "worker/pixroost-decoder.jar")
    shutil.copytree(image / "runtime", root / "jre")
    if os.name == "nt":
        windows(root, args.vlc_zip)
    else:
        linux(root, args.libs.resolve(strict=True))
    repeated_scene(args.ffmpeg, root / "repeated.mp4")
    for name, hd in [("clip.mp4", False), ("hd.mp4", True)]:
        generate(args.ffmpeg, root / name, hd)
    sp.run([args.ffmpeg, "-nostdin", "-loglevel", "error", "-i", root / "clip.mp4",
            "-c:v", "copy", "-an", "-movflags", "+faststart", root / "silent.mp4"], check=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--ffmpeg", default="ffmpeg")
    parser.add_argument("--image", required=True, type=Path)
    parser.add_argument("--output", required=True, type=Path)
    parser.add_argument("--vlc-zip" if os.name == "nt" else "--libs", required=True, type=Path)
    prepare(parser.parse_args())
