# Median 内置模块能力清单与受控契约

本文件描述 Median 2.9.5 夜间分支中的**编译期内置模块**。它们不是可安装扩展，也不是 Chrome 扩展运行时；注册表位于 `app/src/main/java/com/xinyv/median/BuiltInModuleRegistry.java`，每个模块的代码与静态资源随 APK 审核、编译和发布。

## 能力清单

| ID | 状态 | 默认 | 能力 | 来源与生命周期 |
|---|---|---:|---|---|
| `home.default` | 已实现 | 开 | `home.render` | 仅真实顶层 `https://median.invalid/`；按文档代次激活，导航时清理 |
| `home.local-html` | 已实现 | 关 | `home.render`、`home.configure` | 仅设置中启用、经过原生校验的主页；HTML 在受限 sandbox iframe 中运行，导航时清理 |
| 系统填充辅助（原生设置，不是网页模块） | 已实现 | 关 | 仅请求 Android Autofill | 只限当前普通窗口中已聚焦的 HTTPS 页；不注册 AutofillService |
| 任意网页原生对象、动态安装市场、第三方模块 | 不支持 | — | 无 | 不向网络网页暴露原生对象，不加载运行时模块代码 |

设置路径：**设置 → 内置模块**（也可在设置搜索输入“内置模块”“系统填充辅助”“custom home”“local HTML”或“system autofill”）。

- **主页网址**可编辑、启用、停用但保留配置，或确认清除。仅接受规范化 HTTP(S) 地址；无效的 `file:` / `content:` 等输入不能启用。
- **本地 HTML 主页**复用既有编辑器和校验，可保存、启用、停用、删除。主页网址启用时优先打开该网址；两项都关闭时，打开主页会显示 Median 默认页。
- **恢复上次标签**和“打开自定义网页”是互斥的启动选项。选择恢复时，启动会优先回到上次选中的标签；清除未启用的主页网址不影响这个选择。恢复的本地主页标签和新标签按当前 HTML 开关渲染，不会因为上次使用过 HTML 就重新启用它。
- 配置写入现有 `median_browser_v2` 偏好，不引入第二套存储。返回、冷启动、重建、新标签和停用路径沿用主页现有生命周期；自定义 HTML 不获得主页的 `median://` 命令权限。
- **隐私窗口**使用独立进程和独立的 WebView 数据目录。隐私主页始终使用 `https://median-private.invalid/` 下生成的默认布局，不加载普通窗口配置的主页网址、本地 HTML 或书签快捷方式。关闭隐私窗口不会重置普通窗口的主页配置。

## 简化 Manifest

注册表中的每一项等价于下面的版本化清单。`staticResource` 是 APK 内审核过的标识，不是 URL；`urlMatch` 只允许自有主页来源。

```json
{
  "id": "home.local-html",
  "name": "Local HTML home",
  "version": "1.0.0",
  "staticResource": "home/custom-frame-v1",
  "urlMatch": "https://median.invalid/",
  "capabilities": ["home.render", "home.configure"],
  "timing": "verified_subresource",
  "lifecycle": "per_document",
  "cleanup": "clear_on_navigation",
  "enabledByDefault": false
}
```

这段 JSON 仅用于说明，不是可导入的配置。注册表初始化时按 ID 独立核对授权：

- `home.default` 只允许 `home/default-v1`、`home.render`、`document_ready` 和默认开启；`home.local-html` 必须符合上例的资源、能力、时机和默认关闭要求。`home.configure` 仅指原生设置中的 HTML 编辑、启停和清除，不是网页写配置的权限。
- 缺少内置项、重复或未审核的 ID、字段缺失或未知、无效版本、空或重复能力、跨模块借用资源或能力、非自有 URL、错误生命周期或清理策略都会阻止注册。复制同 ID 的有效清单也无法激活，原生只接受注册表内的实例。
- 原生选择主页时按已校验的 HTML 开关选取模块；已有文档失去信任后，即使地址和渲染配置相同，也要重新生成。`verified_subresource` 表示在验证顶层文档后挂载沙箱，不是注入时机承诺。

审核新内置项时先确定最少能力、来源、时机、默认值与撤销方式，再分别修改原生授权规则和静态声明，接入调用点及清理逻辑。移除时同步删除调用点、声明和授权，不能只隐藏面板。运行 `./tools/static_checks.sh --only BuiltInModuleRegistrySelfTest` 和 `node tools/tests/home_history_behavior_test.js`，并在目标 WebView 验证启停、导航与返回。

## 桥接契约

当前版本**没有向网页提供原生 JavaScript bridge**，也不提供 `addJavascriptInterface` 对象。`__lightBrowser` 是保留的受控命名空间，不是网页可调用的 API。若未来确实需要自有主页的静态契约，必须同时满足：

1. 只由编译期注册表中的 ID、静态资源和能力生成；不接受页面自报的 ID、manifest 或权限。
2. 原生以真实顶层 URL、当前 WebView、当前导航代次和启用状态作最终判断；子 frame、旧回调、旧标签和隐私窗口不能激活。
3. 只能提供无敏感数据的只读消息或 UI 请求；不得传递密码、验证码、Cookie、令牌、剪贴板、短信、通知或文件内容。
4. 注入脚本必须是 APK 内静态、无特权、可撤销的内容；导航、停用、销毁时清理，重复回调幂等。
5. 不开启通用网络/文件访问，不加载任意第三方代码，不改变现有 HTTPS、混合内容、文件访问或主页信任策略。

共享的 WebView JavaScript 环境不提供隔离；IIFE 不是安全边界。`onPageFinished` 或提前 `evaluateJavascript` 也不能保证 Chrome 扩展意义上的 `document_start` 时机，因此本契约不承诺扩展兼容性。

## WebView 与页面限制

- 主页的内置文档使用 `https://median.invalid/` 作为受控来源；本地 HTML 只在 sandbox iframe 中运行且不允许 `allow-same-origin`，不扩大本地信任。
- 主页顶层用 `pushState` / `replaceState` 切到其他路径、查询或片段时，历史回调会撤销原生授权和旧代次。部分 WebView 的 `getUrl()` 仍返回原始主页地址，因此返回时还要核对历史回调、实际文档地址和原生探针，不能仅凭 `getUrl()` 恢复授权。撤销授权不会强制卸载同一文档中已有的沙箱；销毁 WebView 时清理该视图的授权、代次和渲染记录。
- 在设置中停用、替换或删除本地 HTML 后，前台主页按当前配置重新生成；过期的后台主页立即沿用标签冻结流程释放 WebView、撤销旧授权并销毁沙箱，不必等用户切回。标签与受大小、数量限制的历史记录按原有策略保留，切回时重新生成主页。普通网页不会因为该标签曾打开过主页而被冻结。若 WebView 在重绘主页时追加了历史项，Median 的后退和前进操作会将该标签最近一次连续重绘视作一页；历史位置只用于导航，不用于授信。
- 关闭最后一个标签或关闭全部标签时，销毁原 WebView，再按当前配置新建主页。即使主页响应较慢，已关闭的页面也不会进入新标签的后退历史；仍可从“重新打开最近关闭的标签”恢复普通网址。
- 清除浏览历史时会重置当前标签的连续重绘记录并刷新前进、后退按钮，不会删除 HTML 配置。WebView 保留当前项；若该项仍在 Activity 重建时恢复的旧主页范围内，下次返回会重新生成主页，而不是复用旧文档。
- 同一标签可能保留多版主页。返回时还会核对实际恢复文档的 HTML 开关和版本；不匹配时按当前配置重绘，不能仅凭这个标签最后一次渲染的状态复用旧页面。版本标记只能否决复用，不能授予权限。Activity 重建后，返回到恢复范围内的旧主页时，即便本标签已经显示过新版主页，也会按当前设置重新生成，历史位置不能代替文档验证。普通配置修复不主动清空更早的历史，但 WebView 加载新文档仍可能截断前进历史。
- 模块只能影响当前页面的 UI/主页渲染，不能后台常驻、拦截任意网络、读文件或改变系统设置。
- Android System WebView 的具体版本决定网页兼容性；低版本没有可靠能力时 Median 显示不可用或采用安全降级，而不是假装支持。

## 系统填充辅助边界

Median 不实现系统级 `AutofillService`，也不扫描页面寻找凭据。现有密码库的“手动填充当前页面”是用户主动的、一次性的 HTTPS 同源操作：用户打开菜单、通过设备验证、选择账号后，才把选择结果写入当前页面；页面变化、焦点/来源/导航代次不匹配时拒绝。验证码、一次性代码、新密码字段和普通订阅表单不参与识别。

**设置 → 内置模块 → 系统填充辅助**：打开开关不会发起请求。在普通 HTTPS 网页聚焦输入框后，从同一入口点“请求系统填充”。只有当前 WebView 仍持有活动文本输入连接、页面已加载、系统支持且服务启用时，才允许请求；切换标签、导航代次或地址变化会使旧操作失效。隐私窗口无此入口。返回取消、关闭辅助或条件不满足时不会请求。

辅助只调用 Android 的 `requestAutofill(WebView)`，不会读取、保存或回放表单值。系统和 WebView 决定是否显示建议，不能保证对网页虚拟字段生效。系统取消或没有响应时，Median 不重试、不切换到密码库，也不报告填充成功。关闭辅助只关闭这条主动请求路径，不改变 Android 的系统设置。
