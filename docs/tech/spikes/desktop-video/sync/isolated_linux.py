"""Linux CI harness only. A container here is not a desktop deployment decision."""
from pathlib import Path
import os
import re
import selectors
import subprocess as sp
import sys
import time
import uuid

HERE = Path(__file__).resolve().parent


def build(work):
    # The build context contains no media, checkout, or parent classes.
    context = work / "image"
    context.mkdir()
    for name in ("Dockerfile", "restrict.py"):
        (context / name).write_bytes((HERE / name).read_bytes())
    iid = work / "decoder.iid"
    sp.run(["docker", "build", "--iidfile", iid, context], check=True, timeout=360)
    return iid.read_text("ascii").strip()


def _wait(proc):
    # Bound diagnostics and never pass through runner commands, paths or arbitrary text.
    deadline = time.monotonic() + 60
    prefix = bytearray()
    with selectors.DefaultSelector() as selector:
        selector.register(proc.stderr, selectors.EVENT_READ)
        while True:
            if time.monotonic() >= deadline or not selector.select(deadline - time.monotonic()):
                raise sp.TimeoutExpired("decoder", 60)
            chunk = os.read(proc.stderr.fileno(), 65536)
            if not chunk:
                break
            prefix.extend(chunk[:4096 - len(prefix)])
    for line in prefix.splitlines():
        if line == b"Outside read, app write and IPv4 TCP socket denied" or re.fullmatch(rb"libVLC 3\.\d{1,5}\.\d{1,5}", line):
            print(line.decode("ascii"), file=sys.stderr)
    return proc.wait(timeout=max(0, deadline - time.monotonic()))


def run(java, classes, runtime, outside, size, parent, full_hd):
    name = "pixroost-av-" + uuid.uuid4().hex
    command = [
        "docker", "run", "--rm", "-i", "--name", name,
        "--read-only", "--log-driver=none", "--network=none", "--cap-drop=ALL", "--security-opt=no-new-privileges",
        "--pids-limit=128", "--memory=1g", "--user=65534:65534",
        "--tmpfs=/tmp:rw,noexec,nosuid,nodev,size=16m",
        "--mount", f"type=bind,src={classes},dst=/app,readonly",
        runtime, str(outside), str(size), "hd" if full_hd else "small",
    ]
    try:
        proc = sp.Popen(command, stdin=parent.stdout, stdout=parent.stdin, stderr=sp.PIPE)
        parent.stdin.close()
        parent.stdout.close()
        try:
            code = _wait(proc)
        except sp.TimeoutExpired:
            proc.kill()
            proc.wait(timeout=5)
            raise
        finally:
            proc.stderr.close()
        if code:
            raise RuntimeError(f"Isolated decoder exited with {code}")
    finally:
        sp.run(["docker", "rm", "--force", name], check=False, timeout=15,
               stdout=sp.DEVNULL, stderr=sp.DEVNULL)
