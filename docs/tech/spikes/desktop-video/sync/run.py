"""Build the isolated A/V timing fixture. No user-supplied media or decoder path."""
import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess as sp
import tempfile
import zipfile

HERE = Path(__file__).resolve().parent
WINDOWS = os.name == "nt"
VLC_SHA256 = "fcf30850371ad10c9373cc4f0f4501e7dee49e3e9ae9f20c72fb2661a1ca6323"


def generate(ffmpeg, clip, full_hd):
    # A white patch and a short DC plateau begin 600 ms into each second.
    # The parent measures the threshold crossing, then substitutes silence.
    resolution = "1920x1080" if full_hd else "640x360"
    video = (f"testsrc2=duration=16:size={resolution}:rate=30,"
             "drawbox=x=0:y=ih/4:w=iw:h=ih/2:c=black:t=fill")
    # Center is the pulse, the four other cells carry its second number (0..15).
    gate = "between(mod(t,1),0.599,0.72)"
    for cell, bit in enumerate((0, 1, None, 2, 3)):
        enabled = gate if bit is None else f"{gate}*mod(floor(t/{1 << bit}),2)"
        video += f",drawbox=x=iw*{cell}/5:y=ih/3:w=iw/5:h=ih/3:c=white:t=fill:enable='{enabled}'"
    gate = "between(mod(n,48000),28800,30719)"
    audio = f"aevalsrc='if({gate},0.25,0)|if({gate},(floor(n/48000)+1)/20,0)':s=48000:d=16"
    sp.run([ffmpeg, "-nostdin", "-loglevel", "error", "-f", "lavfi", "-i", video,
            "-f", "lavfi", "-i", audio, "-ac", "2", "-c:a", "aac", "-profile:a", "aac_low",
            "-c:v", "libx264", "-preset", "ultrafast", "-pix_fmt", "yuv420p", "-profile:v", "baseline", "-threads", "2",
            "-b:v", "8M", "-minrate", "8M", "-maxrate", "8M", "-bufsize", "8M",
            "-x264-params", "nal-hrd=cbr", "-g", "30", "-movflags", "+faststart", clip],
           check=True, timeout=90)


def run(args, work):
    java = Path(shutil.which("java")).resolve(strict=True)
    javac = java.with_name("javac.exe" if WINDOWS else "javac")
    clip = work / "fixture.mp4"
    outside = work / "outside.txt"
    outside.write_bytes(b"denied")
    classes = work / "child"
    provider = work / "parent"
    for folder, sources in [(classes, ["DecoderProbe.java", "IsolationChecks.java"]),
                            (provider, ["SyncProbe.java", "AudioSink.java", "AudioSinkTest.java"])]:
        folder.mkdir()
        sp.run([javac, "--release", "25", "-d", folder, *(HERE / s for s in sources)], check=True, timeout=45)
    sp.run([java, "-cp", provider, "AudioSinkTest"], check=True, timeout=10)
    generate(args.ffmpeg, clip, args.full_hd)
    if WINDOWS:
        import windows as backend
        with args.vlc_zip.open("rb") as stream:
            if hashlib.file_digest(stream, "sha256").hexdigest() != VLC_SHA256:
                raise ValueError("Unexpected VLC archive")
            stream.seek(0)
            with zipfile.ZipFile(stream) as archive:
                archive.extractall(work)
        runtime = work / "vlc-3.0.24"
    else:
        import isolated_linux as backend
        runtime = backend.build(work)
    for _ in range(args.repeat):
        process = sp.Popen([java, "-cp", provider, "SyncProbe", clip, args.output,
                            "hd" if args.full_hd else "small", "control" if args.control else "stress"],
                           stdin=sp.PIPE, stdout=sp.PIPE)
        try:
            backend.run(java, classes, runtime, outside, clip.stat().st_size, process, args.full_hd)
            if process.wait(timeout=10):
                raise RuntimeError("Parent failed")
        finally:
            if process.poll() is None:
                process.kill()
                process.wait(timeout=5)
            process.stdin.close()
            process.stdout.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--control", action="store_true", help="No injected delay, reject any PCM trimming")
    parser.add_argument("--full-hd", action="store_true")
    parser.add_argument("--ffmpeg", default="ffmpeg")
    parser.add_argument("--output", choices=["device", "software"], default="software")
    parser.add_argument("--repeat", type=int, choices=range(1, 11), default=1)
    if WINDOWS:
        parser.add_argument("--vlc-zip", type=Path, required=True)
    options = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="pixroost-av-") as directory:
        run(options, Path(directory).resolve())
