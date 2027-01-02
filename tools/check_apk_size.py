#!/usr/bin/env python3
"""按 ZIP 压缩大小检查 debug APK。资源只容许新增文案解释的增长，
DEX 和其他条目按基线容差比较。打包残余由 check_apk_trailing.py 检查。
"""
import argparse
import glob
import json
import os
import re
import struct
import sys

ARSC_BYTES_PER_CHAR = 3.5  # B / 新增文案字符（实测 3.286，取 3.5 留余量）


def section_sizes(apk):
    """按中央目录把 csize 分成 (arsc, dex_total, other)。"""
    data = open(apk, "rb").read()
    eocd = data.rfind(b"PK\x05\x06")
    if eocd < 0:
        raise ValueError("找不到 EOCD（不是 zip/apk？）")
    _, _, _, _, _, _, cd_offset, _ = struct.unpack("<IHHHHIIH", data[eocd:eocd + 22])
    arsc = dex = other = 0
    pos = cd_offset
    while pos + 46 <= len(data) and data[pos:pos + 4] == b"PK\x01\x02":
        name_len, extra_len, comment_len = struct.unpack("<HHH", data[pos + 28:pos + 34])
        csize, _usize = struct.unpack("<II", data[pos + 20:pos + 28])
        name = data[pos + 46:pos + 46 + name_len].decode("utf-8", "replace")
        if name == "resources.arsc":
            arsc += csize
        elif name.startswith("classes") and name.endswith(".dex"):
            dex += csize
        else:
            other += csize
        pos += 46 + name_len + extra_len + comment_len
    if pos == cd_offset:
        raise ValueError("中央目录解析不出任何条目")
    return {"resources.arsc": arsc, "dex_total": dex, "other": other}


BODY = re.compile(r"<string\b[^>]*>(.*?)</string>", re.S)


def chars_count(path):
    """values/ 与 values-en/ 下全部 <string> 文本体的字符总数。"""
    if not os.path.isdir(path):
        dirs = [path]
    else:
        dirs = [path, os.path.join(os.path.dirname(path.rstrip("/")), "values-en")]
    total = 0
    for d in dirs:
        if not os.path.isdir(d):
            continue
        for f in sorted(glob.glob(os.path.join(d, "*.xml"))):
            with open(f, encoding="utf-8") as fh:
                total += sum(len(m.group(1)) for m in BODY.finditer(fh.read()))
    return total


def main():
    ap = argparse.ArgumentParser(description="APK 分项体积判据")
    ap.add_argument("--baseline", required=True, help="apk_size_baseline.json")
    ap.add_argument("--apk", help="待检 APK（缺省用 baseline 里的 apk 字段）")
    args = ap.parse_args()
    try:
        with open(args.baseline, encoding="utf-8") as f:
            doc = json.load(f)
    except (OSError, ValueError) as e:
        print("error: 读 baseline 失败: %s" % e, file=sys.stderr)
        return 2
    apk = args.apk or doc.get("apk")
    if not apk:
        print("error: baseline 里没有 apk 字段，也没给 --apk", file=sys.stderr)
        return 2
    try:
        now = section_sizes(apk)
    except (OSError, ValueError) as e:
        print("error: %s: %s" % (apk, e), file=sys.stderr)
        return 2
    strings_dir = doc.get("strings_dir") or os.path.dirname(doc.get("strings_xml", "app/src/main/res/values/strings.xml"))
    now_chars = chars_count(strings_dir)
    base_chars = doc["baseline"]["resources.arsc"].get("chars", now_chars)

    bad = 0
    for item, spec in doc["baseline"].items():
        base, tol = spec["baseline"], spec["tol"]
        n = now.get(item, 0)
        if item == "resources.arsc":
            # 增长必须由新增文案字符解释；tol 只放大「已解释」部分，baseline 本身严格比对
            explained = int(max(0, now_chars - base_chars) * ARSC_BYTES_PER_CHAR)
            limit = base + int(explained * (1 + tol))
            note = "（文案 %d 字符，delta %+d，已解释增长 %d B）" % (
                now_chars, now_chars - base_chars, explained)
        else:
            limit = base * (1 + tol)
            note = ""
        if n > limit:
            print("FAIL %s: %d B > %d B（baseline %d × 判定式%s）" % (item, n, limit, base, note))
            bad = 1
        elif n < base:
            print("info %s: %d B < baseline %d B"
                  % (item, n, base))
        else:
            print("PASS %s: %d B ≤ %d B（余量 %d B）%s" % (item, n, limit, limit - n, note))
    if bad:
        print("请先核对超限分项的增长原因，参见 CONTRIBUTING.md「APK 体积与残余」。",
              file=sys.stderr)
    return bad


if __name__ == "__main__":
    sys.exit(main())
