#!/usr/bin/env python3
"""Prints the x y centre of the Glass Todo widget preview in a uiautomator dump.

Used by scripts/record-demo.sh when it drags the widget onto the launcher.

Three tries, in order of confidence:
  1. a long-clickable node with a widget-sized box (the preview itself is long-clickable),
  2. the biggest node that sits below the "Glass Todo" row (the preview carries no label),
  3. nothing - exit 1 so the caller can say so and carry on.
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


def box(node):
    return tuple(map(int, re.findall(r"\d+", node.get("bounds") or "")))


nodes = list(root.iter("node"))

big_long = []
for n in nodes:
    if n.get("long-clickable") != "true" or not n.get("bounds"):
        continue
    x1, y1, x2, y2 = box(n)
    if (x2 - x1) > 300 and (y2 - y1) > 150:
        big_long.append(((x2 - x1) * (y2 - y1), (x1 + x2) // 2, (y1 + y2) // 2))
if big_long:
    big_long.sort(reverse=True)
    print(big_long[0][1], big_long[0][2])
    sys.exit(0)

row = None
for n in nodes:
    if "Glass Todo" in (n.get("text") or ""):
        row = n
if row is not None and row.get("bounds"):
    x1, y1, x2, y2 = box(row)
    below = [n for n in nodes if n.get("bounds") and box(n)[1] > y2 and (box(n)[2] - box(n)[0]) > 300]
    if below:
        below.sort(key=lambda n: (box(n)[2] - box(n)[0]) * (box(n)[3] - box(n)[1]), reverse=True)
        b = box(below[0])
        print((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
        sys.exit(0)
    print((x1 + x2) // 2, min(y2 + 260, 1900))
    sys.exit(0)

sys.exit(1)
