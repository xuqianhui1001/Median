#!/usr/bin/env python3
"""Prepare fork release copy once, or print the current GitHub notes without writing."""
import argparse
import re
from datetime import date
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
FORK = 'https://github.com/xuqianhui1001/Median'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--prepare', nargs=2, metavar=('ZH', 'EN'),
                        help='create Fastlane files and prepend a new CHANGELOG section')
    args = parser.parse_args()
    gradle = (ROOT / 'app/build.gradle').read_text(encoding='utf-8')
    code = re.search(r'(?m)^final int medianVersionCode = (\d+)$', gradle)
    name = re.search(r"(?m)^final String medianVersionName = '([\w.-]+)'$", gradle)
    if not (code and name):
        parser.error('Cannot read release version from app/build.gradle')
    code, version = code[1], name[1]
    files = [ROOT / 'fastlane/metadata/android' / locale / 'changelogs' / f'{code}.txt'
             for locale in ('zh-CN', 'en-US')]

    if args.prepare:
        zh, en = map(str.strip, args.prepare)
        if not zh or not en:
            parser.error('Both translations must be non-empty')
        log = ROOT / 'CHANGELOG.md'
        history = log.read_text(encoding='utf-8')
        first = re.search(r'^## ', history, re.M)
        if not first:
            parser.error('No release heading in CHANGELOG.md')
        if any(p.exists() for p in files) or re.search(
                rf'^## (?:{re.escape(version)}(?=\s|$)|.*\bversionCode {code}\b)', history, re.M):
            parser.error('Release already exists; run without --prepare to print notes')
        for path in files:
            path.parent.mkdir(parents=True, exist_ok=True)
        for path, text in zip(files, (zh, en)):
            with path.open('x', encoding='utf-8') as out:
                out.write(text + '\n')
        section = f'## {version} · {date.today()} · versionCode {code}\n\n- {zh}\n\n'
        log.write_text(history[:first.start()] + section + history[first.start():], encoding='utf-8')

    apk = f'{FORK}/releases/download/v{version}/MedianBrowser-{version}.apk'
    try:
        zh, en = (path.read_text(encoding='utf-8').strip() for path in files)
    except FileNotFoundError as exc:
        parser.error(f'No notes at {exc.filename}; use --prepare first')
    if not zh or not en:
        parser.error('Empty release notes')
    print(f'**[下载 Median Browser {version} APK]({apk})**（versionCode {code}）。'
          '本 fork 同签名包可覆盖升级。与上游官方 2.4.0 签名不同，需先备份再卸载官方版，卸载会清除应用数据。')
    print(f'\n{zh}\n\n{en}\n\n[更新记录]({FORK}/blob/v{version}/CHANGELOG.md) · 校验见附件 `SHA256SUMS.txt`。')


if __name__ == '__main__':
    main()
