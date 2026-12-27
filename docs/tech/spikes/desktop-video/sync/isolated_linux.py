"""Linux CI harness only. A container here is not a desktop deployment decision."""
from pathlib import Path
import subprocess as sp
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


def run(java, classes, runtime, outside, size, parent):
    name = "pixroost-av-" + uuid.uuid4().hex
    command = [
        "docker", "run", "--rm", "-i", "--name", name,
        "--read-only", "--network=none", "--cap-drop=ALL", "--security-opt=no-new-privileges",
        "--pids-limit=128", "--memory=1g", "--user=65534:65534",
        "--tmpfs=/tmp:rw,noexec,nosuid,nodev,size=16m",
        "--mount", f"type=bind,src={classes},dst=/app,readonly",
        runtime, str(outside), str(size),
    ]
    try:
        proc = sp.Popen(command, stdin=parent.stdout, stdout=parent.stdin)
        parent.stdin.close()
        parent.stdout.close()
        try:
            code = proc.wait(timeout=60)
        except sp.TimeoutExpired:
            proc.kill()
            proc.wait(timeout=5)
            raise
        if code:
            raise RuntimeError(f"Isolated decoder exited with {code}")
    finally:
        sp.run(["docker", "rm", "--force", name], check=False, timeout=15,
               stdout=sp.DEVNULL, stderr=sp.DEVNULL)
