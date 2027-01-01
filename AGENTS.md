# Median（本仓项目规则）

Java/Android 浏览器，零第三方 UI 依赖（纯程序化 View）。轮次计划/门禁/报告在 `.pi/plans/median-fe-r1/`（`.pi/` 不进 git，但它是唯一事实源）。

## 仓库结构（2026-12-14 起）

- `main` = 上游基线 + 已合入的功能分支 + fork 专属文档与发布记录。
- 文档层（`AGENTS.md`、`README.md` 的「本 fork 的改动」、`RELEASE_CHECKLIST.md` 的 fork 发布路径、`CHANGELOG.md` 顶部的 fork 签名说明、`.gitignore` 的 `.pi/`）**只属于本 fork，不进任何上游 PR**。
- 远端：`origin` = `bi-box/Median`（上游）；`fork` = `xuqianhui1001/Median`（发布）；`ustc` = 本 fork 的 USTC 镜像。

## 规则

1. **每次收尾必须推送并发布 fork 版本**（不等提醒）：`git push fork main` + tag `vX.Y.Z` + `gh release create`（附 APK/AAB/mapping/SHA256SUMS）。
   - 发版提交口径：`chore(release): X.Y.Z / versionCode N`（唯一真源 `app/build.gradle` 的 `medianVersionCode/medianVersionName`）+ `CHANGELOG.md` 新节 + `fastlane/metadata/android/{zh-CN,en-US}/changelogs/N.txt`。
   - [签名与验收](RELEASE_CHECKLIST.md#0-fork-发布路径本机)：`apksigner` 证书 SHA-256 `a40fefb9…cbcdee2`（`CN=Xu Qianhui`）+ `aapt2 dump badging` 版本号对 + `tools/check_apk_trailing.py` PASS + Release 下载回来 `sha256sum -c SHA256SUMS.txt` 全 OK。
   - 上游（`origin` = bi-box/Median）**只提 issue/PR，不直接发版**。
2. **给上游提改动一律走 topic 分支**：从 `upstream/main`（或 `main` 去掉文档层）切 `topic/<面>-<短名>`，一个 PR 一件事，**不带文档层提交**；发版/门禁/内部台账类提交不进 PR。拆分口径见 `.pi/plans/median-fe-r1/UPSTREAM-SYNC-r13.md`。
3. 发版/收尾流程细节与踩过的坑：`.pi/plans/median-fe-r1/RELEASE-2.8.2.md`（最新发版工作单）；历史：`RELEASE-2.5.1.md`、`REPORT-r7.md`、`BACKLOG-r7.md`。
4. 设备仅 P40 Pro；先读 `device-lease` skill，按次 `dev-lease run`，不可嵌套或换机。构建使用宿主 `build-slot`。

## 任务板（机械任务队列）

- Board：`median-eb5bc75e`（由 cwd `/home/xuqianhui/Median` 自动派生；CLI 用 `--cwd .` 即可）。
- 入口：工具 `taskboard`（create/claim/progress/done）或 CLI `taskboard` / `/board`；状态真源在宿主机 board.db。
- 分工：**同一工作不双写** —— 未入板的待办可留在既有文档/交接路径（如 `.pi/plans/median-fe-r1/NEXT-ROUND.md`），已入板的只走板（claim/progress/done），不再另开一份清单。
- 本项目**仅手工 claim**（未加入 pump `allow.json`，不自动派发）。
- 任务指针：本地 `taskboard-pointer.md`（`taskboard index --write --board median-eb5bc75e` 生成，不进 git）。
- 收尾/漂移门：`taskboard index --check --board median-eb5bc75e`（漂移或文件缺失 exit 1；已接入 `tools/verify.sh`）。
- 收尾验证：`tools/verify.sh`（≈ `tools/static_checks.sh` + gradle 构建/体积/残余门禁）或 `.pi/plans/median-fe-r1/gate-r12.sh` 对应档位。
