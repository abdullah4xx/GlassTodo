#!/usr/bin/env python3
"""Prints the x y centre of the Glass Todo widget preview in a uiautomator dump.

Used by scripts/record-demo.sh when it drags the widget onto the launcher. Exits 1 when
nothing in the dump looks like the preview, so the caller can say so and carry on.
"""
import os
import re
import sys
import xml.etree.ElementTree as ET

path = os.environ.get("UIX")
if not path:
    sys.exit(1)
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(1)

best = None
for node in root.iter("node"):
    label = (node.get("content-desc") or "") + " " + (node.get("text") or "")
    if "Glass" not in label or not node.get("bounds"):
        continue
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    if (x2 - x1) > 200 and (y2 - y1) > 100:
        best = ((x1 + x2) // 2, (y1 + y2) // 2)

if not best:
    sys.exit(1)
print(best[0], best[1])
