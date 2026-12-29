"""Advertise a tray on a private Xvfb display but never embed the icon."""
import ctypes as c
import os
from pathlib import Path
import subprocess
import sys

if os.environ.get("GITHUB_ACTIONS") != "true" or not os.environ.get("DISPLAY"):
    raise SystemExit("Run only in the isolated CI display")

x11 = c.CDLL("libX11.so.6")


def xcall(name, result, *args):
    function = getattr(x11, name)
    function.restype = result
    function.argtypes = args
    return function


display = xcall("XOpenDisplay", c.c_void_p, c.c_char_p)(None)
if not display:
    raise SystemExit("No Xvfb display")
window = c.c_ulong
atom = xcall("XInternAtom", window, c.c_void_p, c.c_char_p, c.c_int)(display, b"_NET_SYSTEM_TRAY_S0", 0)
owner = xcall("XGetSelectionOwner", window, c.c_void_p, window)
if owner(display, atom):
    raise SystemExit("Display already has a tray")
root = xcall("XDefaultRootWindow", window, c.c_void_p)(display)
create = xcall("XCreateSimpleWindow", window, c.c_void_p, window, c.c_int, c.c_int,
               c.c_uint, c.c_uint, c.c_uint, c.c_ulong, c.c_ulong)
tray = create(display, root, 0, 0, 1, 1, 0, 0, 0)
xcall("XSetSelectionOwner", c.c_int, c.c_void_p, window, window, c.c_ulong)(display, atom, tray, 0)
if owner(display, atom) != tray:
    raise SystemExit("Cannot claim the test tray")

# Keep the X connection alive, leaving the SYSTEM_TRAY_REQUEST_DOCK message unanswered.
app = Path(sys.argv[1])
probe = Path(__file__).parent.parent / "java/app/pixroost/desktop/shell/NoTrayProbe.java"
subprocess.run(["java", "--enable-native-access=ALL-UNNAMED", "-Dskiko.renderApi=SOFTWARE",
                f"-Dskiko.library.path={app}", f"-Dcompose.application.resources.dir={app}/resources",
                "-cp", str(app / "*"), str(probe), "rejecting"], timeout=55, check=True)
if not xcall("XPending", c.c_int, c.c_void_p)(display) or not Path("desktop-rejected-tray.png").is_file():
    raise SystemExit("Missing tray request or desktop screenshot")
