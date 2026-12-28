"""Small, path-free fixture report for CI."""
from pathlib import Path
import xml.etree.ElementTree as ET

for report in Path("apps/desktop/build/test-results/test").glob("TEST-app.pixroost.desktop.video.*xml"):
    root = ET.parse(report).getroot()
    print(report.name, root.get("tests"), "tests,", root.get("failures"), "failures")
    for failure in list(root.iter("failure"))[:3]:
        print(failure.get("type"))
        for line in (failure.text or "").splitlines():
            if line.strip().startswith(("at app.pixroost.desktop.video.mp4.", "at app.pixroost.desktop.video.")):
                print(line[:180])
                if "Test." in line or "Test$" in line:
                    break
    for line in root.findtext("system-out", "").splitlines():
        if line.startswith(("Opening ", "Pinned synthetic", "Waiting for ", "Video metrics ", "Sandbox denied ", "Worker diagnostic ", "Worker audit ")):
            print(line[:160])
