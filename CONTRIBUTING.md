# 参与开发

项目采用 [GPL v3](LICENSE)。提交时说明改动解决了什么问题、如何复现或验证。设备相关问题请注明 Android 和 WebView 版本。安全问题按[安全政策](SECURITY.md)私下报告。

## 构建与验证

使用 JDK 17 和 Android SDK，安装项见 [CI 配置](.github/workflows/verify.yml)。仓库的 Gradle 启动脚本会选择构建版本。

- 单项自测：`bash tools/static_checks.sh --list` 查看可用项，`bash tools/static_checks.sh --only HomeTrustPolicySelfTest` 运行一项。
- 完整验证：`bash tools/verify.sh` 运行静态检查、lint、单测、构建和 APK 检查。构建测试 APK 不等于运行真机测试。
- 界面文案使用[中文](app/src/main/res/values/strings.xml)和[英文](app/src/main/res/values-en/strings.xml)资源。可用[中文字面量检查](tools/check_cjk_literals.py)和[未使用资源检查](tools/check_dead_strings.py)排查遗漏。
- 新增 SDK、后台服务、权限、数据上传或脚本权限时，核对并更新[隐私政策](PRIVACY_POLICY.md)、[Data Safety](PLAY_DATA_SAFETY.md) 和[发布清单](RELEASE_CHECKLIST.md)。

## APK 体积与残余

[验证脚本](tools/verify.sh)会检查 debug APK 的打包残余，异常时清理中间产物并重建一次。[体积检查](tools/check_apk_size.py)按资源、DEX 和其他条目分别比较，自动计入新增文案的字符数。普通文案变更无需刷新基线。

若超限，先查增长原因。确定接受新基线后，从干净构建生成并评审差异：

```bash
bash gradlew --no-daemon clean assembleDebug
python3 tools/apk_size_baseline.py --write
```
