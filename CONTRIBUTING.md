# Contributing

本项目采用 [GPL v3](LICENSE)。安全问题请按[安全政策](SECURITY.md)私下报告。

提交时说明使用场景、与上游的行为差异和复现方式。涉及设备行为时注明 Android 和 WebView 版本。运行 [验证脚本](tools/verify.sh)。新增网络 SDK、后台服务、权限、数据上传或脚本权限时同步更新隐私政策、Data Safety 工作表和发布清单。

## 构建环境

- **JDK 17**（实测基线 `openjdk 17.0.2`）。`app/build.gradle` 按 Java 17 编译，换 JDK 大版本前先确认 AGP 的最低/最高支持。当前 AGP **9.5.3** + Gradle **9.9.4**（compileSdk 36 要求 AGP ≥ 8.9.1；AGP 9.5.3 最低 Gradle 9.6.0，见 `build.gradle` 注释）。
- **Android SDK 36**：`sdkmanager 'platforms;android-36' 'build-tools;36.0.0' 'platform-tools'`（与 `.github/workflows/*.yml` 里的安装片段一致；`app/build.gradle` **不再声明** `buildToolsVersion`，版本由 AGP 决定——AGP 9.5.3 的默认值就是 36.0.0，升 AGP 时要同步这些 workflow 的 `sdkmanager` 版本）。
- 仓库中的 `./gradlew` 可直接执行；文件系统未保留执行位时用 `bash ./gradlew`。

## 新增用户可见文案（E-19）

用户可见文案一律进 `app/src/main/res/values/strings.xml`：

1. **键名规范**：`<域>_<对象>_<用途>`，段间下划线、全小写下划线；域 ∈ {chrome, menu, settings, home, downloads, private, error, scanner, a11y}；禁止数字后缀（`_2`）——重复文案必须复用同一 key。
2. **Java 里不得新增裸中文字面量**：字符串字面量出现 CJK 即为违规（行注释、块注释、字符常量、`\uXXXX` 转义不算）。
3. **例外**必须登记进 `tools/cjk_allowlist.txt`（每行 `path:line` 或 `path:regex` + `# 理由`，无理由行视为非法）。
4. **提交前必跑**：`python3 tools/check_cjk_literals.py --check --allowlist tools/cjk_allowlist.txt --files <改动文件>`，exit 0 才能提交；判别力自证见 `bash tools/tests/cjk_literals_selftest.sh`。

## APK 体积与残余（G-19）

**症状**：debug APK 突然从 ~621 KB 变成 +0.5–1.6 MB，但构建全绿、`apksigner verify` 过、安装运行正常——内容没坏，只是多了一段旧字节。

**判据**（唯一口径，别用 `ls -l` 猜）：

```bash
python3 tools/check_apk_trailing.py app/build/outputs/apk/debug/app-debug.apk
```

它按 zip 结构精确算三处残余：`after_cd`（中央目录之后）、`before_cd`（最后条目与中央目录之间，已扣掉 4 KB v2 签名块）、`inner_gap`（**条目之间的空洞**，AGP 实测几乎都是这个形态）。任一 > 64 KB 即 FAIL；正常件三处都是 0，小对齐空洞（~32–52 KB）不算问题。

**第四个口径：条目未压缩（`uncompressed_entries`）**。AGP 偶发把大条目整段 STORED 写出（异常件 ~1.13 MB，三处残余全 0）——除 `resources.arsc` 外（AGP 自 API 30 起合法 STORED arsc），任何未压缩体 ≥ 4 KB 且 csize ≥ usize 的条目都判 FAIL。判别力自证：`bash tools/tests/apk_trailing_detect_test.sh`（6 形态：clean/gap/inner_gap 阈值边界/未压缩/4 KB 阈值边界）。

**分项体积判据（替代旧的 700 KB 绝对线）**：

```bash
python3 tools/check_apk_size.py --baseline tools/apk_size_baseline.json
```

把 APK 按中央目录 csize 分成 `resources.arsc` / `dex_total`（Σ classes*.dex）/ `other` 三项。判定式（r7 批 1 裁定）：

- `resources.arsc`：`now ≤ baseline + max(0, now_chars − chars) × 3.5 × 1.03`
  —— arsc 的增长必须由**新增文案字符数**解释（按字符不按条数：2026-12-10 实测 3.286 B/字符 ≈ UTF-16 + 字符串池对齐；
  按条数的 90 B/key 模型会把长文案判成未解释膨胀，是假红）。
  已知局限：`chars` 没有独立复算入口，**报小会放大额度**（报大反而收紧，不会掩盖膨胀）——
  防伪靠两条：`chars` 只能由 `python3 tools/apk_size_baseline.py --write`（干净重建后）生成，且基线改动必须进提交评审。
  （正常件 110,564 B / 737 key × 2 locale ≈ 75 B/key/locale，取 90 留余量）；
  未解释的 arsc 增长会红，不会被百分比 tol 吸收。`chars`（values + values-en 全部 `<string>` 文本体字符总数）与 `strings_count` 记在基线 JSON 里。
- `dex_total` / `other`：`now ≤ baseline × 1.03`。
- 体积变小不判红，只打印。

**strings.xml 增减后必须重算基线**，唯一合法入口：

```bash
bash ./gradlew --no-daemon clean assembleDebug
python3 tools/apk_size_baseline.py --write          # 重算三个分项 + strings_count + chars 并写回
```

收口 commit 惯例：`chore(gate): 重算 APK 体积分项基线`。基线来源与判定式全文见 `tools/apk_size_baseline.json` 的 `_comment`。

**成因**：AGP 增量打包（zipflinger 复用旧 APK 做 in-place 更新）在令 dex 重写/重排的序列下（中段注释增删、class 增删、asset 增删、强制 dex 重合并），把被替换的大 dex 旧字节留成 free zone 且未回收，于是文件里多出 ~544 KB 空洞。**粘性**：把源码还原再增量构建不会自愈。

**自愈配方**（清三处中间件后不 clean 重建一次）：

```bash
rm -rf app/build/outputs/apk/debug app/build/intermediates/dex \
       app/build/intermediates/packaged_manifests app/build/intermediates/merged_manifest
bash ./gradlew --no-daemon assembleDebug
python3 tools/check_apk_trailing.py app/build/outputs/apk/debug/app-debug.apk
```

**为什么不能靠 `clean` 了事**：残余只发生在增量打包路径，`clean` 每次要多花数分钟却只换来「这次没撞上」；命中率约 3/4，盲 clean 是拿构建时间赌概率。门禁的做法是「先检出、异常才清」，正常路径零额外开销。

**为什么与 AGP 版本无关**：8.10.1 与 8.13.1 的触发率统计上不可区分（18/24 vs 19/24），升级既不引入也不修复，别把 G-19 当升级回归处理。

**门禁在哪**：`tools/verify.sh`、`.github/workflows/android.yml` 与 gate 的 build 步都会跑检测（残余 + 分项体积）并自动自愈一次，复检仍 FAIL 才红；检测器自身的判别力见 `bash tools/tests/apk_trailing_detect_test.sh`。release 产物（`./build.sh --release`）与 AAB 不在该门禁口径内。
