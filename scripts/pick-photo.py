#!/usr/bin/env python3
"""بيطلع إحداثيات أول صورة في منتقي الصور من dump الـ uiautomator.

المنتقي (com.google.android.providers.media.module) بيعرض كل صورة كـ FrameLayout
قابل للدوس وعليه وصف زي "Photo taken on Dec 30, 2026, 1:42:35 PM". أول حاجة بنحاول
نلاقي الوصف ده، ولو المنتقي مبيسيبش وصف بناخد أول مربع كبير في الشبكة.
"""
import re
import sys
import xml.etree.ElementTree as ET


def bounds(node):
    nums = [int(v) for v in re.findall(r"\d+", node.get("bounds") or "")]
    return nums if len(nums) == 4 else None


def center(b):
    return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2


root = ET.parse(sys.argv[1]).getroot()
nodes = list(root.iter("node"))

# ١) الصور اللي المنتقي وصفها
for node in nodes:
    desc = node.get("content-desc") or ""
    b = bounds(node)
    if b and desc.lower().startswith("photo") and (b[2] - b[0]) >= 100 and (b[3] - b[1]) >= 100:
        print(*center(b))
        sys.exit(0)

# ٢) أول مربع كبير قابل للدوس في الشبكة (من غير أزرار الشريط العلوي)
best = None
for node in nodes:
    if node.get("clickable") != "true":
        continue
    b = bounds(node)
    if not b:
        continue
    if (b[2] - b[0]) >= 200 and (b[3] - b[1]) >= 200 and b[1] > 500:
        if best is None or b[1] < best[1]:
            best = b
if best is None:
    sys.exit(1)
print(*center(best))
