#!/usr/bin/env python3
"""بيطلع إحداثيات أول صورة في شبكة منتقي الصور (Google Photos) من dump الـ uiautomator.

الشبكة في المنتقي بتبقى مربعات كبيرة في أعلى الشاشة، مش أزرار. بنختار أول مربع
كده من فوق لتحت، وبنطبع مركزه. لو مفيش مربع، بنخرج بكود 1 عشان السكربت يعرف
يستخدم مكان معروف.
"""
import re
import sys
import xml.etree.ElementTree as ET

path = sys.argv[1]
root = ET.parse(path).getroot()
best = None
for node in root.iter("node"):
    if node.get("clickable") != "true":
        continue
    nums = [int(v) for v in re.findall(r"\d+", node.get("bounds") or "")]
    if len(nums) != 4:
        continue
    x1, y1, x2, y2 = nums
    if (x2 - x1) >= 150 and (y2 - y1) >= 150 and 250 < y1 < 1200:
        if best is None or y1 < best[1]:
            best = (x1, y1, x2, y2)
if best is None:
    sys.exit(1)
print((best[0] + best[2]) // 2, (best[1] + best[3]) // 2)
