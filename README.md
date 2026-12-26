# 日暮工具箱 · RimuToolbox

包名 `com.rimu.toolbox`，应用名「日暮工具箱」，**不上应用商店**，只通过 GitHub Actions 编译、GitHub Releases / Artifacts 分发。

界面底层用 **Miuix**（HyperOS 风格的 Compose 组件库），三个底部 Tab：首页 / 工具 / 更多。
本仓库是 v0.1：**界面与交互全部可跑通，依赖账号/风控的数据接口先占位**。

## 0.3 UID 双来源 / 米游社角色数据（versionCode 45）

- **两类 UID 不合并**：`data/UidSource.kt` 的 `UidEntry` 用 `s:<uid>`（展柜）与
  `p:<aid>:<uid>`（通行证）区分。同一个数字 UID 各占一行、各有昵称/区服/来源，
  「UID管理」里通行证条目副标题为 `昵称：xx｜米哈游通行证`。
  排序顺序存 `uid_order`，展柜 UID 顺序仍写 `uid/uids.json`；通行证 UID 列表存
  `userinfo/passport_uids`，`active_key` 存 `config/app_config.json`。
- **唯一合并的是角色数据**：两类来源共用 `外部files/characters/enka_<UID>.json`，
  按 `avatarId` 走 `EnkaApi.mergeAvatarList`（老角色保留、新角色追加）。
- **读取通行证 UID**：`MihoyoCharacterApi.syncPassportUids` 对每个账号调
  `getUserGameRolesByStoken`，进「UID管理」与本次 App 运行首次进评分页时各同步一次。
  「同步账号昵称」同时刷新展柜（Enka）与通行证（米游社绑定角色）昵称，互不写串。
- **米游社角色数据（对齐 gsuid_core / yunzai-bot 的 MysApi）**：
  1. `GET /game_record/app/genshin/api/index?role_id=&server=`（DS2 带 query），
     取 `data.avatars[].id` 与 `data.role`
  2. `POST /game_record/app/genshin/api/character/detail`，body 为
     `{"character_ids": [...], "role_id": "...", "server": "..."}`，DS 用
     `get_ds_token` 的 `_random_int_ds`（盐 `"25"`、`b=body`、`q=`）
  3. 把 `base / weapon / relics(main_property + sub_property_list) / skills /
     constellations / base_properties` 转成 Enka 风格 JSON，复用 `EnkaApi.parse`，
     于是米游社角色数据直接进角色评分、圣遗物评分、角色伤害、角色详情
- **按来源分发**：`net/CharacterData.kt` 中展柜 UID 只走 `EnkaApi`，通行证 UID
  只走 `MihoyoCharacterApi`，切换 UID 后（评分页「切换」或 UID 管理勾选）立即按
  新来源更新数据。套装全名经 `MiaoSetInfo.abbrByName` +
  `MiaoEquip.artifactIdFor` 反查 miao 简写，65/65 套装可识别。
- **首次加载**：本次 App 运行首次进评分板块先展示本地角色数据缓存，联网在后台，
  提示用 `PullRefreshColumn(indicator=...)` 的下拉加载动画，不再只显示「正在刷新」文字。
- **更名**：工具项「角色展柜」→「角色详情」。

> 如实说明：`character/detail` 不给世界等级 / 深渊层数（面板显示默认值）；
> `skillLevelMap` 按技能 id 升序映射 a/e/q，与展柜口径一致但不保证逐技能对应；
> 61/65 套装能反查到对应部位的 5 位圣遗物 id，其余 4 套回落同套装任一 id；
> 米游社战绩接口仍可能遇 1034 / 5003 风控，本 App 不自动过码。

## 0.3 签到功能接入（versionCode 45）

对齐 `gsuid_core` 的 `sign_request.py` / `sign.py`，首页「米游社签到」卡从占位改为真实接口。

- **数据层**：新增 `net/MihoyoSignApi.kt`，绑定角色复用 `MihoyoBbsApi.roles`
  （`getUserGameRolesByStoken`，stoken Cookie + DS）。三条签到接口走
  `api-takumi.mihoyo.com`：`/event/luna/hk4e/info`、`/event/luna/hk4e/home`、
  `/event/luna/hk4e/sign`，`act_id=e202311201442471`、`lang=zh-cn`。
- **头口径**：`info` / `home` 用上游 `_cn_sign_base_header` 同款精简头
  （Cookie、`x-rpc-signgame=hk4e`、`Origin/Referer=act.mihoyo.com`、
  `X-Requested-With=com.mihoyo.hyperion`、WebView UA，**不带 DS**）；
  `sign` 用完整 `_HEADER` + `get_web_ds_token(True)`（LK2 盐）+ 设备指纹头
  + `x-rpc-platform=2` + `client_type=5` + `x-rpc-signgame=hk4e`
  + `x-rpc-device_model/name`。
- **Cookie 构造**：按上游 `build_cn_account_cookie` 补齐 `account_id_v2` /
  `account_mid_v2` / `ltuid_v2` / `ltmid_v2` / `cookie_token` 等 v2 网页字段，
  否则签到 POST 会回 `10001` / `-100`（Cookie 已失效）。
- **业务流程（照 `sign_in()`）**：先查 `info` → 已签则跳过 → 未签才 POST
  `/sign` → 命中 `risk_code ∈ {375, 5001}` 判为需 Geetest 滑块 → 成功后重查
  `info` + `home`，用「旧累计天数 + 1 - 1」定位今日奖励。遍历该通行证下
  **所有**国服原神绑定角色，汇总签到结果。
- **状态展示**：当前账号、绑定角色数、每个角色的今日已签/待签、本月累计天数、
  漏签天数、待签时的今日奖励；右上角统一 `实时 / 缓存 / 离线` 来源标签。
  状态缓存 30 分钟，落 `外部cache/sign/sign_<aid>.json`，签到成功后立即作废。
- **风控如实处理**：`risk_code 375/5001` 或 `1034/5003` 不伪造成功，卡片出现
  「去米游社验证 ›」直达米游社 App。上游 `_pass` 是抽象方法由外部插件实现，
  **本 App 不提供自动打码 / 绕过**；`-5003` 归为「今日已签到」。
- **兼容层**：`Api.signInfo(ctx, account, force)` / `Api.doSign(ctx, account)`
  转发到 `MihoyoSignApi`；首页下拉刷新、进页面、按钮点击都会刷新签到状态，
  一键签到结果 toast + 卡片内展示，「签到中…」防重复点击。

### 签到 toast 与社区酒馆签到（0.3 后续补丁）

- **`MihoyoSignApi.signAll` 返回 `SignResult(text, toasts, needVerify)`**：`text` 仍是
  卡片里的完整汇总，`toasts` 逐条弹出；`Api.doSign` 与首页按钮调用同步改口径。
- **游戏签到 toast 固定格式**：成功 `UID:xxx 签到成功｜获得xxx`（xxx 为今日奖励，
  取 `home.awards[旧累计天数]` 的 `名称×数量`，查不到则「签到奖励」）；
  已签到 `UID:xxx 今日已签到`。失败 / 风控仍给一条简短错误 toast，不套用成功格式。
  多角色按绑定顺序逐条弹出。
- **接入米游社原神社区酒馆签到（米游币）**：对应 GsCore `api.py` 的
  `BBS_SIGN = https://bbs-api.miyoushe.com/apihub/app/api/signIn`，POST body 为
  `{"gids": "2"}`（原神社区）。**账号级只执行一次**，不与每个游戏 UID 的
  luna 签到重复。

  > **修复 `-10001 invalid request`**：社区签到有**专用盐**
  > `t0qEgfub6cvueAPgR5m9aQWWVciEer7v`（GsCore 盐表 `"22"` /
  > AutoMihoyoBBS `mihoyobbs_salt_x6`），DS 是带 body 的
  > `get_ds_token` / `_random_int_ds`：`salt=...&t=...&r=...&b=<body>&q=`，
  > r 为 100000~200000 随机整数。上一版误用 LK2 的 `get_web_ds_token(True)`
  > （不带 body），与上游 issue #47 里那个报错完全一致，故固定返回 `-10001`。
  > 现由 `MihoyoBbsApi.dsBbsSign(body)` 生成，`Http.postJsonRaw` 原样发送
  > `BBS_SIGN_BODY`，保证 DS 里的 `b` 与请求体字节严格一致。
  >
  > 头走 APP 口径：`x-rpc-client_type=2`、`Referer=https://app.mihoyo.com`、
  > `okhttp/4.9.3` UA、`x-rpc-verify_key=bll8iq97cem8`、`x-rpc-channel`、
  > 设备 id/fp；Cookie 里 APP 必需的 `stoken`/`mid` 已由 `signCookie` 保留。
  > 若仍返回 `-10001`，用同一 DS 换 web 口径头（`client_type=5`、
  > `webstatic.mihoyo.com` Referer/Origin、WebView UA）重试一次。
- 返回码：`retcode=0` 且 `data.success!=1` 为成功，奖励取 `data.points`
  （`米游币×N`，无该字段则「签到奖励」）；`-5003` 或提示含「已签到」归为已签到；
  `data.success=1` 判人机验证；`-100`/`10001`/`1034` 等如实透出，不伪造成功。
  社区结果同时进卡片汇总与一条 toast（前缀「米游社原神社区」代替 UID）。

> 如实说明：社区/酒馆签到对第三方客户端常见 `-100` / `1034` 风控，本 App 不自动过码，
> 失败时与游戏签到一样给「去米游社验证 ›」入口。

**本版未做**：Cookie 失效时用 stoken 自动换取新 Cookie（`_try_refresh_cookie_for_sign`）、
遍历所有通行证账号的定时自动签到（`daily_sign`）、Geetest 滑块过码、社区任务状态预查询
（`apihub/wapi/getUserMissionsState`，避免给状态卡增加易风控的常驻请求）。

## 0.3 开版：实时状态接入 / 通行证 ID 修正（versionCode 45）

第一块 0.3 功能落地：首页「实时状态」卡不再是 0.2 的「0.3 占位」，改为读官方实时便笺。

- **数据层**：新增 `net/MihoyoBbsApi.kt`。用本机保存的通行证 Cookie + DS 签名，
  先 GET `api-takumi.miyoushe.com/binding/api/getUserGameRolesByStoken` 拿国服原神角色
  （DS 用 HoYoGet-Next `net/Ds.kt` 的 sign(2)，盐 `b7c29e6ed1f40ee65b10f1285f081232`），
  再 GET `api-takumi-record.mihoyo.com/game_record/app/genshin/api/dailyNote?role_id=&server=`
  （DS2 盐 `xV8v4Qu54lUKrEYFZkJhB8cuOh9Asafs`、`x-rpc-app_version=2.109.0`、
  `client_type=5`、q 按字典序）。全程不经过第三方服务。
- **503 修复**：`game_record` 走独立域名 `api-takumi-record.mihoyo.com`，误用
  `api-takumi.mihoyo.com` 会被网关拒成 HTTP 503。两个 GET 各带备用域，遇 5xx
  换域重试一次；UA 版本号与 `x-rpc-app_version` 对齐为 `miHoYoBBS/2.109.0`；
  失败提示带 `[绑定角色]` / `[实时便笺]` 阶段标注，`Http.get` 对非 2xx 附响应体摘要。
  失败后 30 秒冷却，卡内「刷新」与首页下拉刷新可穿透。
- **探索派遣判定修正**：`expeditions[].finished` 一律以接口 `status`
  （`Ongoing` / `Finished`）为准，不再用 `remained_time <= 0` 反推完成。
  小组件便笺里进行中的派遣也可能给 0 或非秒格式，旧写法会把未完成误读成已完成；
  `parseRemainSeconds` 兼容纯秒数与 `HH:MM:SS` / `MM:SS`，解析失败只影响剩余时间显示，
  不再改变完成状态。同时移除首页「派遣 1~5」逐条详情，只保留汇总行。
- **对齐 GsCore 的 5003 处理**：新增 `get_widget_resin_data` 同款主路径
  `GET /game_record/genshin/aapi/widget/v2?game_id=2`（stoken Cookie +
  `get_web_ds_token(True)` LK2 盐 + `x-rpc-channel: miyousheluodi`，无 `/app/`、
  不要求设备指纹），`dailyNote` 降为回退；基础头对齐上游 `_HEADER`
  （`2.102.1` / `client_type 5` / `X-Requested-With` / WebView UA / Referer+Origin）。
  命中 `_DEAD_CODE`（5003/1034/10041/10035）补 `_CHALLENGE_META["gs"]` 三头、
  重算 DS 重试一次。撤销「命中 5003 重签指纹」——上游按账号持久化 fp。
  `x-rpc-challenge` 需人工过码，本 App 不提供。
- **5003 修复**：`retcode 5003` 不是 HTTP 错误，也不是签到的 `-5003`（今日已签到），
  而是 `game_record` 的**设备验证/风控码**。现补全 `dailyNote` 设备头
  （`x-rpc-device_name` / `device_model` / `sys_version` / `app_id` / `verify_key`），
  `PassportApi.deviceFp` 的 `ext_fields` 从 `"unknown"` 公共示例值改为真机档案
  （屏幕尺寸 / ROM 容量与剩余 / `availMem`）；命中 5003 会作废并重新签发指纹、
  带新 fp 重试一次。5003 / 1034 给明确文案与「去米游社验证 ›」入口
  （米游社 App → 战绩工具 → 实时便笺），风控冷却 5 分钟，手动刷新可穿透。
  **未实现**：Geetest 滑块验证（`createVerification` → `verifyVerification`）与
  账号/出口 IP 级风控绕过，需要官方 App 验证或换网络，客户端不承诺绕过。
- **首页卡片**：原粹树脂 `当前/上限`、恢复至满（x小时y分）、探索派遣 `当前/上限`、
  派遣详情「已完成 x · 进行中 y」（**不再逐条列派遣 1~5**）；右上角来源标签用统一的
  `实时 / 缓存 / 离线`。卡内「刷新」与首页下拉刷新都会重拉，底部显示游戏 UID、
  上次刷新时间与失败原因。
- **缓存与兜底**：60 秒 TTL，落 `外部cache/realtime/realtime_<aid>.json`
  （`AppStorage.realtimeDir` + `Cache` key 规则）；失败回落旧缓存标「缓存」，
  连旧缓存都没有则标「离线」并透出 retcode / message（1034 风控、10001 登录态失效等），
  不伪造数据。「清除网络缓存」会一并清掉。
- **通行证 ID 口径修正**：AID 改取 `getUserFullInfo` 的 `user_info.uid`（米游社 UID），
  不再把 passport 的 `mid` 当通行证 ID；mid 只留在 Cookie 里给 token 交换与绑定角色接口。
  `finishLogin` / `loginByCookies` / 扫码 `Credential` 统一口径，取不到 uid 才回落 mid；
  「通行证账号」页进入时自动校正 0.2.42 误存为 mid 的旧记录，登录成功按 ID / mid / Cookie 三路去重。
- **两个 UI 修复**：退出登录提示去掉「米哈游通行证账号昵称:」，改为
  「确认要删除米哈游通行证账号ID:<aid>吗」；`DragHandleIcon` 新增 `endOffset` 参数，
  `SortableAccountList`（BasicComponent 行）传 `0.dp`，修掉拖动图标整体偏右 8dp，
  `SortSheet`（CheckboxPreference 行）保持 8.dp。
- **兼容层文案**：`Api.signInfo` / `doSign` 不再写「树脂同步将在 0.3 接入」；
  现已转发到 `MihoyoSignApi`（见上一节）。

**0.3 后续可选方向**（本版未动，按需排期）：Cookie 失效自动刷新、
多账号定时自动签到、抽卡分析 / 祈愿概率 / 角色进池次数
（UIGF v4.2 导入导出 + authkey）、材料表。

### 界面与交互（对齐 HyperLyric / KernelSU 观感）

- **状态栏留白**：`MainActivity` 开 edge-to-edge，`Scaffold` + `TopAppBar` + `NavigationBar` 各自处理 `WindowInsets`（状态栏 / 挖孔 / 手势条），标题不再和状态栏重叠；`Theme.kt` 让状态栏图标深浅跟随 App 主题。
- **灵动感**：`TopAppBar` 大标题随首页滚动折叠；所有卡片用 `PressFeedbackType.Sink` 按下下沉 + `showIndication` 水波纹；卡片交错淡入上滑进场；统一 `MiuixTheme.textStyles` 字号层级、`SmallTitle` 分组标题、16dp 卡片内边距。
- **弹窗**：限高 620dp、内容区独立滚动、底部固定「关闭」，不再是撑满屏的大白块；「添加功能」按显示名去重，不再重复出现「空荧酒馆」。
- **悬浮窗收起后能再展开**：收起时只留一条深色贴边小把手 `‹ 展开地图`（可拖动避让），点一下即恢复原尺寸与位置，网页不重载、缓存保留；在工具页再点一次「空荧酒馆」也能展开。非收起态重复打开仍弹「已经有一个地图在运行啦」。

顺手补齐：`PROJECT_URL` 指向本仓库，影月月 B 站 mid 换成真实值 `431073645`。

### 第二轮交互修订

- **名台词卡片**：删掉「精选语句 · 点一下换一句」提示；点卡片展开全部 7 句（HyperLyric 式展开），点任意一句即设为当前并收起。
- **越界回弹触感**：所有滚动页加 Miuix `Modifier.scrollEndHaptic()`，Manifest 补 `VIBRATE` 权限（缺这个权限 `performHapticFeedback` 不会真的振）。
- **Tab 切换**：`AnimatedContent` + 按方向横向滑入/滑出 + 淡入淡出。
- **应用列表可见性**：补 `QUERY_ALL_PACKAGES` 与 `<queries>`（米游社 / 哔哩哔哩 / 浏览器）。这是安装时自动授予的普通权限，**不会弹运行时授权框**；真正解决的是 Android 11+ 不写 `<queries>` 会把已装 App 误判成未安装、全部走浏览器回退。
- **三个设置改独立页面**：「账户设置」「主题设置」「首页功能」不再用弹窗，走 `settings/*` 页面路由，标题与返回由 `SmallTopAppBar` 提供。
- **空荧酒馆全屏**：`fullmap` 隐藏顶栏与底部 Tab 栏，网页铺满内容区，只叠一个避开状态栏的返回按钮。
- **预测性返回**：Manifest 开 `android:enableOnBackInvokedCallback="true"`，`BackHandler` 按「页面 → 上一个 Tab → 退出」逐级返回；Tab 切换有历史栈，连按返回先回上一个 Tab 而不是直接进后台。

### 第三轮修订

- **全屏地图状态栏适配**：`fullmap` 时 Scaffold 的 `topBar`/`bottomBar` 都为空，contentPadding 自动含状态栏与手势条；内容区不再强制 `PaddingValues(0.dp)`，网页和返回按钮都落在安全区内。返回按钮换成 Miuix `IconButton` + `Back` 可变图标。
- **左右滑动切 Tab**：首页/工具/更多的内容区加 `detectHorizontalDragGestures`，水平滑过 110px 切换 Tab；只认水平方向，垂直滚动不受影响。配合 `AnimatedContent` 的方向性滑动过渡。
- **预测性返回改为系统级**：Compose `BackHandler` 在部分 HyperOS 上会被系统绕过（表现为手势返回直接退后台）。改成 `MainActivity` 注册 `OnBackPressedCallback`，`AppBack` 单例同步「能否返回 + 返回动作」，走系统 `OnBackPressedDispatcher`；栈见底时 `isEnabled=false`，交还系统退出并保留预测性返回动画。
- **确认框改 Miuix 底部弹窗**：`ConfirmDialog` 用 `WindowBottomSheet`，只保留「取消 / 确定」两个等宽 `TextButton`（确定用主色），没有多余的「关闭」；账号切换菜单用 `WindowDialog`。
- **设置页删掉「完成，返回」**：返回统一交给顶栏返回按钮和手势返回。
- **更新测试包不再提示签名不同**：见上一节，仓库内置 `ci-signing.jks` 固定签名。
- **二级页面观感**：所有二级页面统一用 `TopAppBar` 大标题（滚动时折叠位移）+ Miuix `IconButton` 返回；所有滚动页加 `Modifier.overScrollVertical()`（内容不足一屏也能回弹）并给 `verticalScroll(overscrollEffect = null)` 关掉主题级默认回弹，避免叠加两次；回弹 offset 经 `nestedScroll` 带动标题栏。

### 第四轮：导航重构（对齐 HyperLyric / InstallerX-Revived）

之前是「一个 Composable 里用字符串 `page` + `tabHistory` 做 if-else 切换」，四个问题都出在这：页面不独立、Tab 切换被塞进返回栈、松手才切 Tab、自写 `OnBackPressedCallback` 抢占了系统预测性返回。

现在换成 **Miuix 官方 `miuix-nav`**（HyperLyric 与 InstallerX-Revived 用的是同一套）：

- 新增 `ui/nav/Route.kt`：`sealed interface Route : NavKey`，每个页面一个 `data object` / `data class`。
- 新增 `ui/nav/Navigator.kt`：`navigate()` / `pop()`，`LocalNavigator` 全局提供；栈底固定 `Route.Main`，`pop()` 永不删栈底。
- `App.kt` 用 `NavDisplay(backStack, onBack = { navigator.pop() })` + `entry<Route.X> { }`。
  **每个 Route 是真正独立的 entry**：NavDisplay 给每个 entry 独立的 saveable state、lifecycle、ViewModelStore 与转场。
- **预测性返回**：`NavDisplay` 自带 `PredictiveBackHandlerWithSessions`，只在 `backStack.size > 1` 时注册返回回调，跟手动画与页面转场都是 Miuix 原生。
  `MainActivity` 里自写的 `OnBackPressedCallback` 已删除（就是它在抢系统返回事件），`AppBack.kt` 只剩空壳可随时删。
- **主界面返回行为**：`MainPage` 里 `BackHandler(enabled = pagerState.currentPage != 0)` —— 在「工具/更多」时返回回「首页」，在「首页」时**完全不拦截 → 系统直接退出 App**。
  不再有 `tabHistory`，也就不会记忆点过的 Tab 顺序倒着回退。
- **跟手滑动**：三 Tab 改成 `HorizontalPager(rememberPagerState(pageCount = { 3 }))`，手指拖到哪页面跟到哪，松手按速度吸附；点击底部 Tab 用 `animateScrollToPage`。
  `AnimatedContent` + `detectHorizontalDragGestures` 那套已移除。
- **独立页面壳**：`SubPage(title)` 给每个二级 Route 独立的 `Scaffold + TopAppBar + MiuixScrollBehavior`，滚动折叠互不串；全屏地图不套 Scaffold，自己吃 `statusBarsPadding()` / `navigationBarsPadding()`。
- 依赖：`miuix-nav-android`（与 HyperLyric 同坐标）+ `androidx.compose.foundation:foundation`（HorizontalPager）。
  `miuix-nav` 不依赖 `miuix-ui`，与现有的根模块坐标不会重复类。
- **不用 `@Serializable` / kotlinx-serialization 插件**：用 `navBackStackOf` 建内存页面栈（Miuix 文档明确允许），代价是进程被杀后不恢复页面栈，自用工具箱完全够。

---

> 0.2.31 编译修复：`PageScroll.kt` 的 `LocalPageScrollBehavior` 写成 `staticCompositionLocalOf<ScrollBehavior?>(null)` 会报 `NULL_FOR_NONNULL_TYPE` —— 该函数参数是 `defaultFactory: () -> T` 非空函数类型，默认空值必须写成 `{ null }` 这个 lambda。版本号不变。

### 通行证账号重构 / 官方登录接口（0.2.42 后续补丁，版本号不变）

**删除**：现有通行证账号登录的所有方式 —— App 内 WebView 登录页 `LoginScreen`、国内/国际服渠道下拉栏 `LoginChannelSheet`、`Route.Login` 全部移除；两个旧文件改成空占位，避免旧包解压后残留导致编译失败。使用说明里的「登录渠道」文案同步换成「登录方式」。

**登录接口设计**（参考 HoYoGet-Next 的 `net/PassportApi.kt` / `DsV2.kt` / `DeviceFp.kt`，**不依据其前台 UI**）：
- 新增 `net/PassportApi.kt`：官方 passport 公共请求头（`x-rpc-app_id=bll8iq97cem8`、client_type 2、`x-rpc-device_fp`、`x-rpc-lifecycle_id` 等）、DS2 签名 `md5("salt=&t=&r=&b=&q=")`、RSA/None/PKCS1Padding + Base64.NO_WRAP、设备指纹注册（`public-data-api.mihoyo.com/device-fp/api/getFp`）
- 接口：`createQRLogin` / `queryQRLoginStatus`、`loginByPassword`、`createLoginCaptcha` / `loginByMobileCaptcha`、`ma-cn-session/app/exchange`（stoken→ltoken / cookie_token）、`getUserFullInfo`（社区昵称）、`loginByCookies`（纯本地解析）
- `net/Http.kt` 补 `postJson` / `postJsonWithHeaders` / `getJson`；设备 id / fp 缓存在 `config/` 的配置存储里
- AID = passport 的 `mid`，**不是**邮箱 / 手机号 / 游戏 UID；昵称取自社区资料。`SignAccount` 改为 `(aid, nickname, cookie)`，`Prefs` 兼容旧 `{name, cookie}` 结构

**「通行证账号」页完全重构**：
- `ui/PassportAccountList.kt` 的 `SortableAccountList` 复用「UID管理」同一套 HyperLyric 拖拽引擎（`rememberReorderableLazyListState` + `ReorderableItem` + `longPressDraggableHandle` + `DragHandleIcon`）与 Miuix `BasicComponent` 行形态；主文本 = 通行证账号昵称，次要文本 = AID，移除左侧选择组件，拖动图标左侧新增「退出登录」按钮（`MiuixIcons.Symbol.Import`）；顺序即时写回 `Prefs.accounts`
- 「退出登录」二次确认照搬删除 UID 的 `HyperConfirmDialog`（InstallerX 卸载确认同款 error 配色）：「UID」→「米哈游通行证账号ID」、「游戏昵称」→「米哈游通行证账号昵称」、按钮「删除UID」→「退出登录」、开关「同时删除角色数据」→「删除本地中该账号的全部信息」（勾选时连 `userinfo/` 的玩家昵称、深渊信息与 UID 昵称映射一起清掉）
- 排序组件下方「登录米哈游通行证账号」按钮与「展柜UID → 添加UID」同款：`TextButton` + `ButtonDefaults.textButtonColorsPrimary()`

**登录下拉栏**（`ui/LoginDropdown.kt`，形态对齐 InstallerX Revived 安装下拉栏 `MiuixInstallerPage`）：
- 全程只有**一张** `WindowBottomSheet`；选登录方式后不弹新下拉栏，改用 `AnimatedContent` 在同栏内平滑切换内容：`fadeIn(tween 150) togetherWith fadeOut(tween 150)`，与上游 `MiuixSheetContentAnimation` 同规格；`title` 动态取「登录方式 / 账号密码登录 / 验证码登录 / 二维码登录 / 导入Cookies」
- 标题栏 `startAction`：「登录方式」页左侧是关闭按钮，图标逐字移植 InstallerX `AppMiuixIcons.Close`（`ui/icons/AppMiuixIcons.kt` 的 `Close.Regular`：1035f viewport X 形 path + 0.85 缩放 group）；四种登录方式页左侧是返回按钮（`MiuixIcons.Symbol.Back`），点击回到登录方式选择
- `allowDismiss = true` + `onDismissRequest` 交给 Miuix 官方：下拉拖动顶部手柄、下拉内容、预测性返回手势（含动画预览）、设备返回键、点击空白处均可关闭；不再注册自定义 `BackHandler` 或自绘拖拽手势（它们会抢掉官方手势通道）
- 登录成功照上游 `pendingDismissAction` 加 `pendingSuccess`：先播关闭动画，`onDismissFinished` 再回调外层落账号
- 「登录方式」页：4 个选项用「启动原神」选择弹窗同款选项行（14dp 圆角 + primary 7% 底色 + ›，左右内边距 16dp、上下 14dp），末尾「取消登录」按钮；下拉栏内容左右留白 4dp
- 「账号密码登录」：手机号/邮箱 + 密码 + 登录；「验证码登录」：手机号 + 验证码（`trailingIcon` 内嵌「获取验证码」）+ 登录；「二维码登录」：ZXing 本地把官方 url 编码成二维码 + 描述「请使用米游社/原神/云原神/其他米哈游游戏产品扫码登录」+ 刷新二维码（2s 轮询）；「导入Cookies」：Cookies 输入框 + 保存
- 5 个确认类按钮统一用同「添加UID」的按钮组件；四种方式登录成功后自动取昵称与 AID，toast「登录成功」

**人机验证「滑块验证」下拉栏**（验证码 / 密码登录命中 `-3101` 时）：
- **保留原登录下拉栏不关闭**，再叠一张独立的 `WindowBottomSheet`，标题「滑块验证」，
  标题栏左侧关闭按钮与「登录方式」页同款 `InstallerCloseIcon`；`allowDismiss = true`，
  下拉手柄 / 预测性返回 / 设备返回键均可关闭，关闭即取消本次挂起的登录请求
- 数据层：`PassportApi.AigisChallenge` + `parseAigis(headers)` 解析响应头
  `X-Rpc-Aigis` 的 `session_id` / `data.gt` / `data.risk_type`（要求 `success=1`、`use_v4=true`）；
  `loginByPassword` / `sendSmsCaptcha` / `loginBySms` 新增可选 `aigis` 参数，
  `-3101` 且未带 aigis 时返回 `LoginResult.NeedCaptcha(challenge)`
- 界面：照 HoYoGet-Next `ui/screens/GeetestDialog.kt` 与 `assets/gt4`，
  `AndroidView(WebView)` 加载本地 `file:///android_asset/gt4/index.html`，
  `onPageFinished` 注入 `startGt4Verify(gt, riskType, sessionId)`；
  `JavascriptInterface` 取 `getValidate()` 的 JSON 回传
- 重放：`aigisHeader(sessionId, json)` = `session_id + ";" + Base64(NO_WRAP, validateJson)`
  写进 `x-rpc-aigis`，按挂起类型重放原请求（密码登录 / 获取验证码 / 验证码登录）；
  再次 `-3101` 会重新挂起并显示新挑战。资源 `gt4.js` / `index.html` / `verify.js`
  来自 HoYoGet-Next，极验脚本仍从官方 `gcaptcha4.geetest.com` 加载，不经第三方代理

> 说明：登录方式之间的切换仍是一张下拉栏内 `AnimatedContent` 平滑变换，
> 只有**人机验证**才另起第二张下拉栏，二者不冲突。

新增依赖 `com.google.zxing:core:3.5.3`（二维码本地编码，不经第三方二维码服务）。

### 展柜 UID 页微调（0.2.42 后续补丁，版本号不变）

- **两个新增对话框**（删除 UID / 更新全部 UID）字号调大：`HyperConfirmDialog` 不再用
  `WindowDialog` 内置的 `title4` 标题，改在 content 里自绘居中 Medium 标题 **22sp**，
  提示文本 **17sp**；按钮排布与 HyperLyric `SimpleDialog` 一致。
- **刷新 toast 改为变更统计**：`EnkaApi.RefreshStats` + `diffStats` 对比新旧
  `avatarInfoList`（`jsonValueEqual` 递归判同；Android 自带 org.json 没有 `similar()`，
  JSONObject 逐 key / JSONArray 逐下标、数字统一 `toDouble()` 比较），得出新增 / 更新 / 无变化项数。
  单个刷新提示「昵称 UID 的信息更新成功，新增x项，更新x项，无变化x项」；
  顶栏「更新全部」汇总为「全部N个UID的信息更新成功，…」。括号只是占位标记，不输出。
  刷新前 `clearRefreshStats` 清旧值，请求失败时不会误报上一次的统计。
- **列表字号**：UID 18sp、昵称 14sp（原 body1 / footnote1）。
- **添加 UID 区**：移除输入框上方说明与下方 `SettingAction`；输入框 label 改为
  「请输入添加的UID」，下方按钮「添加UID」用与「更新全部 UID」确认对话框的确认按钮
  同款组件 —— Miuix `TextButton` + `ButtonDefaults.textButtonColorsPrimary()`。
- **列表上方说明**：用「角色评分」页「miao-plugin … 评级取 5 件平均分」同一个
  `InfoCard` 组件（已从 private 改为同包公开复用），文案
  「角色数据来源于UID用户游戏内的角色展柜，请确保角色展柜中存在角色，并且已开启角色详情展示」。

## 账号管理 / 展柜 UID（0.2.42 后续补丁，版本号不变）

- 「账户管理」板块更名为**账号管理**；「通行证账号」下方新增**展柜UID**入口，
  描述「通过游戏内角色展柜获取角色数据」。新增 `Route.ShowcaseUid` 与 `ShowcaseUidScreen`。
- **UID管理**只保留排序与选中当前 UID：移除「保存排序与当前 UID」按钮，
  `SortableList` 新增 `onChanged` 回调，勾选 / 拖动即时写回 `Prefs.uids` 与 `activeUid`；
  「添加 UID」「删除当前 UID」已拆分到展柜 UID 页。「同步账号昵称」保留。
- **展柜UID** 列表只列手动添加的 UID（`Prefs.uids`；通行证账号是独立的
  `SignAccount(name, cookie)` 列表、不含 uid 字段，不会混入），顺序遵循 UID 管理的排布，
  不支持排序与选中。行左侧主文本 UID、次要文本昵称；右侧从左到右
  「刷新」「删除」两个 Miuix `IconButton`（`MiuixIcons.Symbol.Refresh` / `Delete`）。
  刷新 = `EnkaApi.load(uid, true)`，同步昵称与角色数据并缓存到本地。
- **删除**有二次确认：提示与按钮之间是「同时删除角色数据」开关，按钮「取消」「删除UID」，
  提示「确认要删除UID:&lt;uid&gt;(昵称:&lt;name&gt;)吗」。勾选时清
  `Cache` 的 `enka_&lt;uid&gt;` 角色数据文件与 `uid_names` 昵称映射。
- **顶栏右上角** Refresh 按钮（`MiuixIcons.Symbol.Refresh`），二次确认
  「确认更新全部UID的角色数据吗」、选项「取消」「更新」，确认后逐 UID 强制刷新。
- **对话框组件**：新增 `HyperConfirmDialog`，复刻 HyperLyric「确认重启系统界面」的
  `SimpleDialog`（`WindowDialog` 标题 + 提示、两个等宽 `TextButton`、中间 20dp Spacer、
  确认 `textButtonColorsPrimary()`）；提示文本由 content 绘制以兼容 rc04。
  「删除UID」配色用 InstallerX Revived `MiuixUninstallConfirmationDialog` 同款
  `ButtonDefaults.textButtonColors(color = errorContainer, textColor = error)`。
- **角色数据合并**：`EnkaApi.mergeAvatarList` 按 `avatarId` 合并新旧 `avatarInfoList` ——
  新响应同 id 覆盖老数据、新角色追加、老数据独有角色继续保留；`playerInfo` / `ttl`
  仍取最新响应，解析与写盘都用合并后的 JSON，避免展柜换人后旧角色信息被抹掉。

## UID 切换弹窗与排序底板调整（0.2.42 后续补丁，版本号不变）

- **UID 切换弹窗重写**：新增 `UidSwitchDialog` / `UidChoiceRow`，选择组件照 HyperIsland「重启作用域」弹窗
  （`compose/component/RestartScopeDialog.kt` 的 `RestartScopeRow`）：`LazyColumn` 限高 300dp、
  4dp 行间距；行是 12dp 圆角 clip + `clickable(role = Role.Checkbox)` + 12/12 内边距，
  左侧 `Text(weight(1f), onSurface, headline1)`、右侧 Miuix `Checkbox(ToggleableState(checked))`。
  上游是多选重启作用域，这里为单选：点选即切换 `Prefs.activeUid` 并关闭弹窗。
  `SimpleMenuDialog` 保留给「切换签到账号」与历史页使用。
- **显示文本**：固定三段「昵称 UID 天空岛/世界树」，昵称取 `Prefs.uidName()`（未获取显示「未获取」），
  服务器按 UID 首位推断：5 开头为世界树（B 服），其余为天空岛（官服）。这是按 UID 规则推断，不是接口查询所得。
- **两个排序组件的背景**：「板块排序」「UID管理」的 `SortableList` 套回 `Card` 背景，
  写法与主题设置选项**完全一致** —— `Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 12.dp)`、
  不传 `insideMargin`、不加任何描边/边框参数；Miuix `Card` 本身就是 `squircleSurface` 纯色（`surfaceContainer`），
  没有 border 参数，所以是「有背景、无外加边框」。空 UID 列表的提示文字也放在同一张 Card 内。

## 评分板块交互调整（0.2.42 后续补丁，版本号不变）

- **主题设置页**：撤销上一版「选项布局对齐主界面工具页」的改动 —— `SettingsPage` 去掉 `mainLayout` 参数，回到外层 14/10 与末尾 24dp；选项卡片回到无 `insideMargin` 的写法，并把左右留白从 12dp 收到 **4dp** 让选项更宽。板块名称（`SmallTitle` 的 `horizontal = 14.dp, vertical = 10.dp`）按用户要求**不撤销**。其它设置页布局不受影响。
- **移除「公开角色展柜」卡片**：评分板块四个功能（角色评分 / 圣遗物评分 / 角色伤害 / 角色展柜）不再显示那张带 UID 输入框、查询、强制刷新、切换 UID 的卡片。
- **顶栏「切换」按钮**：`SubPage` 新增可选 `actions` 参数，在 `Route.EnkaPanel` 分支放一个 Miuix `IconButton` + `MiuixIcons.Symbol.Replace`（`top.yukonga.miuix.kmp.icon.symbol.Replace`）。点击弹出原「切换 UID」菜单；菜单状态 `showUidMenu` 提升到路由层，由 `EnkaPanelScreen` 的两个参数接收，选中 UID 仍走 `EnkaApi.load(v, false)`。
- **下拉刷新**：新增 `ui/PullRefresh.kt` 的 `PullRefreshColumn`，与首页下拉刷新**同规格** —— `PointerEventPass.Initial` 旁听手势、90dp 阈值 / 150dp 最大下拉 / 0.45 阻尼 / 0.32 跟手系数、36dp 专属指示器空间 + `MiuixLoadingRing(progress = 1f)`、spring 跟手 / tween(260) 恢复、最短展示 500ms → 淡出收缩 → 240ms 后上移，并带 `pageOverscrollOffset` 回弹抵消。松手过阈值执行 `query(true)`，即原「强制刷新」动作；下拉途中只显示圈不发请求。首页内联实现保持不动（含其专属 `outerPadding` 与位移逻辑），两者规格与动画组件一致。
- `EnkaPanelScreen` 的 `query` 改成 suspend 函数，让刷新容器能在同一协程里等待请求完成再走收尾时序。

## 存储路径规范化（0.2.42 后续补丁，版本号不变）

新增 `data/AppStorage.kt` 统一管路径，`data/Prefs.kt` 与 `data/Cache.kt`
从 SharedPreferences 改成按内容分目录的 JSON 文件存储；对外 API 与全局
Compose 状态完全不变，旧版 `shared_prefs/rimu_prefs.xml` 首次启动自动迁移。

外部存储根 = `/storage/emulated/0/Android/data/com.rimu.toolbox/`，
内部存储根 = `/data/user/<Android 用户标识符>/com.rimu.toolbox/files/`（即 `Context.filesDir`）。

| 内容 | 路径 | 文件 |
|---|---|---|
| 圣遗物图标缓存 | `cache/icon/artifact/`（外部） | `<url 的 MD5>.img` |
| 角色图标缓存 | `cache/icon/characters/`（外部） | `<url 的 MD5>.img` |
| 资讯图片与内容 | `cache/information/`（外部） | `<url 的 MD5>.img`、`news_v2.json` |
| 日志 | `cache/logs/`（外部） | `last_crash.txt` |
| GitHub releases 与更新日志缓存 | `cache/update/`（外部） | `gh_latest_v1.json`、`gh_releases_v1.json` |
| 角色数据（展柜数值） | `files/characters/`（外部） | `enka_<UID>.json` |
| 用户信息（昵称 / 深渊等） | `files/userinfo/`（内部） | `userinfo.json`（`uid_names`、`playerinfo`） |
| 用户 UID（仅数字） | `files/uid/`（内部） | `uids.json` |
| Cookies | `files/cookies/`（内部） | `accounts.json` |
| App 配置（主题 / 常用功能 / 首页内容等） | `files/config/`（内部） | `app_config.json` |

实现要点：
- `BitmapLoader.load(url, disk)` 先查内存 LruCache，再查磁盘，最后联网；下载成功写盘，与 `RemoteImage` / `AvatarIcon` / `ArtifactIcon` / 首页预取共用同一套 key
- 打开「圣遗物评分」页时 `LaunchedEffect` 预取全部单件图标并落入 `icon/artifact/`，展开任意角色直接命中
- 外部存储不可用时全部回落到内部 `cache/external_cache/...` 与 `files/...`，功能不崩但路径与表中不同
- 「清除网络缓存」清 `news_v2.json`、`enka_*.json`、`gh_*.json` 与兜底 sp，不动图标与日志

### 未提及、路径保持不变的文件 / 目录

| 路径 | 内容 |
|---|---|
| `shared_prefs/rimu_prefs.xml`（内部） | 旧版配置备份，迁移后保留不再读写 |
| `shared_prefs/rimu_net_cache.xml`（内部） | 未知缓存 key 的兜底，已列出的 key 都不再写入 |
| `cache/`、`app_webview/`、`databases/`（内部） | 系统 WebView 自身缓存 / 数据（空荧酒馆、登录页 Cookie） |
| `/storage/emulated/0/Download/` | DownloadManager 下载原神 APK（`Environment.DIRECTORY_DOWNLOADS`） |
| APK 内 `assets/avatar/*.webp` | 打包资源，不落盘 |

## 0.2.42：圣遗物评分界面重做 / 套装卡片 / HyperIsland 折叠

**折叠照 HyperIsland「岛」板块**：源码里
`compose/page/apps/channel/ChannelSettingsFormPage.kt` 的写法是
`SectionTitle("岛")` + `AppCard`，其中「启用超级岛」开关始终可见，
其余内容整块包在 `AnimatedVisibility(visible = islandVisible) { Column { ... } }`；
动画规格由 `compose/component/FixedIslandWidthPreference.kt` 的
`IslandSettingsVisibility` 给出（enter 420ms / exit 380ms，
`FastOutSlowInEasing`，顶部展开收起 + 1/4 位移 + 半程淡入淡出）。

本项目据此把角色头行当作「开启岛」，圣遗物卡片与套装卡片整块跟随出现/消失，
`AnimatedVisibility` 放在顶层函数里调用，避开 0.2.28 踩过的
`ColumnScope.AnimatedVisibility` / `DSL_SCOPE_VIOLATION` 坑。

**本轮 7 条**

| # | 落地 |
|---|---|
| 1 | 圣遗物卡片「评分等级 / 评分分数」、套装卡片「套装等级 / 套装评分」全部取 `MiuixTheme.colorScheme.primary` |
| 2 | 套装卡片最多 3 行「x件套:名称」，无对应件套的行不渲染，空位留给描述 |
| 3 | 描述格式 `①名称:\n内容`、`②…`、`③…`，冒号与换行保留；内容取 miao `meta-gs/artifact/data.json` 的官方 2/4 件套文本 |
| 4 | 无套装效果时显示「该角色圣遗物不存在套装效果」，去掉 tips，字号同套装名称 |
| 5 | 展开用 `MiuixIcons.Symbol.ExpandList`、折叠用 `Next` |
| 6 | 展开/收起按钮照工具入口同款 Card（`Sink` + `showIndication` + 12dp 内边距） |
| 7 | 默认全折叠，展开后才渲染 2 列网格（5 件圣遗物 + 套装卡片） |

**卡片顺序固定为 3 行 2 列**，不再按展柜 `equipList` 的原始顺序排：

```
生之花   死之羽
时之沙   空之杯
理之冠   套装效果
```

按 `ArtifactInfo.slot` 的部位名定位（`GenshinMeta.slotName` 给出的正是这五个中文名），
缺某件圣遗物时该格留白、其余卡片位置不串；第六格恒为套装卡片。

**卡片标题是套装全名**：`ArtifactInfo` 新增 `setName`，由
`eq.itemId → MiaoEquip.setAbbr → MiaoSetInfo.name` 得到（如「千岩牢固」），
顶部小字仍是部位类别名（`生之花` 等），底部保留品质与等级。

**同行等高**：前两行仍是 `Row(Modifier.height(IntrinsicSize.Min))` + 子项
`fillMaxHeight()`，取该行两张卡片中较高的固有高度作为行高，较矮的撑满。

**第三行以「理之冠」为准**：`ArtifactCard` 可带 `onHeight` 回调，
由 `onSizeChanged` 把「理之冠」卡片的自然高度回传，套装格子固定成该高度；
`SetCard` 内部包一层 `verticalScroll`，内容超出时卡片内嵌滚动条，
不再把整行撑高、底边也不再错开。

**圣遗物图标**：`ArtifactInfo.iconName` 取 Enka `flat.icon`
（`UI_RelicIcon_xxx`），`ArtifactIcon` 走 `enka.network/ui` →
`gi.yatta.moe/assets/UI` 两链路，与角色头像共用 `BitmapLoader` 缓存；
失败时退化成套装名首字色块。不打包 300+ 张图片。

**等级口径**：Enka `reliquary.level` 是 1~21，对应游戏内 +0~+20，
解析层改为 `level - 1` 并 `coerceIn(0, 20)`，修掉满级显示成 +21。

**套装识别以 miao 官方口径为准**（修「四件判成两件套 / 常见套装提示未收录」）

关键依据在 `miao_src/models/serv/api/EnkaData.js` 的 `getArtifact()` 与
`meta-gs/artifact/index.js`：

```
let arti = Artifact.get(ds.itemId)                       // 5 位圣遗物图标 id
setIds[artiSet.name] = as.id.toString().slice(0, 2)      // 前两位 = 套装身份
ArtifactSet.get(name) → name.toString().slice(0, 2)
```

也就是说**套装身份就是 5 位 id 的前两位**，65 个前缀互不冲突、覆盖
`data.json` 全部 65 套（含深廊终曲、角斗士的终幕礼、穹境示现之夜等新套）。

| 环节 | 做法 |
|---|---|
| `relicKey()` 主路径 | `equipList.itemId` → `MiaoEquip.setAbbrFor(id)`（完整 id → `ARTI_SET` → 前两位 `PREFIX_ABBR` → miao 简写），与 `EnkaData.getArtifact()` 完全一致 |
| 候选路径 | 主路径未命中时，再从 `flat.icon` / `flat.iconName` 的 `UI_RelicIcon_<id>` 反解一次 |
| 兜底 | 两条都不命中才用 `flat.setNameTextMapHash` 的 `h<hash>`；再无则 `p<前缀>` |

⚠️ 曾误判「`equipList.itemId` 是另一套编号」而把 `flat.icon` 反解改成唯一主路径，
结果 `flat.icon` 格式不符时 id 恒为 0、全部回落 `h<hash>`，界面清一色
「未收录套装」。现在**两条路径都试、以能命中表的为准**，不再赌某一种响应格式。
全量验证：309 个 5 位 id 仅靠 `itemId` 即 309/309 命中。

因为返回的始终是 `MiaoSetInfo` / `MiaoEquip.eval` / `MiaoRules` 认识的简写，
同套装 5 件必然同 key：4 件套正确判成 4件套，评分规则与套装 buff 也继续生效；
`MiaoSetInfo.name()` 对 `pNN` 还会解析成真实套装名，不再出现「未收录套装」。

**第三行高度微调**：`onSizeChanged` 必须在 `.padding()` **之前**，
测到的才是含 4dp 上下 padding 的格子总高度；放在 padding 之后会让
`height(rowH)` 的套装卡片比理之冠卡片少 8dp（即「小一点点」）。

**新增 `net/MiaoSetInfo.kt`**：65 个套装的简写→名称、官方 2/4 件套描述，
取自 `meta-gs/artifact/data.json` + `alias.js` 的 `setAbbr`，简写与
`EnkaCharacter.sets` 的 key 逐一对齐（65/65 命中）。

套装评分口径（本版自定义、可在对话里调整）：2 件套 20 分、4 件套 40 分，
上限 100；套装等级复用 `MiaoScore.markClass` 的 miao 评级阈值，
折算到单件 66 尺度后取 D~MAX。不编造新阈值。

版本 `0.2.42`（versionCode 44），签名不变可覆盖安装。

---

## 0.2.41：伤害规则补齐 / 治疗加成 / 装备 buff 核对

**1. 芙宁娜等「没有伤害计算规则」的根因**：`DamageBlock` 把
`MiaoBasicSkill`（basic/heal 形态）的整块渲染放在
`if (defs == null || defs.skills.isEmpty()) ... else { ... }` 的 **else 分支**里。
芙宁娜、沃雅妮莎、哥伦比娅这些角色的 calc.js 全是 `basic()` 形态、
没有 `dmg(talent.a['X'], 'a2')` 形态倍率，于是 `MiaoTalent.of()` 为空 →
整块跳过，页面只显示「暂无可用规则」。现在公共面板变量、两类技能渲染、
buff 说明卡都提到顶层**无条件执行**，有任一形态即出结果。

**2. 旅行者别名**：miao 的 `character/` 目录只有「旅行者」一个文件夹，
Enka 展柜给的却是「空」（10000005）/「荧」（10000007）。
新增 `net/MiaoNames.kt` 的 `ruleName()`，`MiaoTalent` / `MiaoBasicSkill` /
`MiaoBuff` / `MiaoRules.weights` / `MiaoScore.getCfg` 统一走映射，
旅行者现有的 8 条倍率规则与角色 buff 现在能命中。

**3. 治疗加成**：基础数值新增「治疗加成 %」「受治疗加成 %」，
初值取 `fightPropMap` 的 26 / 27（新增 `EnkaCharacter.healBonus` /
`healedBonus`）。`BuffBonus` 增加 `heal` / `healInc` / `healNum`，
合并角色 buff 与装备 buff 的同名键。heal 条目按上游 `dmgFn.heal`
`num * (1 + calc(attr.heal)/100 + attr.heal.inc/100)` 结算，
卡片展示基础值、两项加成与固定治疗量。`fykx` / `fyReduce` 剧变减抗并入抗性区。

**4. 装备 buff 核对结论（伤害 / 评分）**

| 侧 | 结论 |
|---|---|
| 伤害 | **已计入**。`MiaoBuff.bonus` 合并 `MiaoEquip.eval(...)`，伤害页 `BCtx` 传武器名/精炼/套装件数/元素/角色名；套装 `qDmg` / `eDmg` 等键经 `catSum("Dmg")` 命中对应技能分类，`healInc`（如少女 4）也进治疗公式 |
| 评分 | 装备字段已全部传入 `MiaoCtx`（`weaponName` / `weaponBonusKey` / `setAbbrs` / `mainKeys`），artis.js 里 **20 条**依赖武器名、副词条 key、`artis.is('绝缘4')`、主词条位置的权重规则现在生效 |

数值复现：芙宁娜 + 腐殖之剑精1 + 剧团 2/4 → 装备 buff
`eDmg = 16+20+50 = 86`、`eCpct = 6`；同一 basic 技能期望伤害
**3576 → 5911**，确认不是只显示文字而是真的进了乘区。

口径说明：套装 buff **不直接加到圣遗物分数上**，上游 `ArtisMark` 本来就
按有效词条权重算分；装备字段影响的是**评分权重表**（artis.js 规则），
这与 miao 一致。

基础数值板块现明示「当前已计入装备 buff：武器精N、套装2/4」，
由 `MiaoEquip.activeTitles` 只列真正有 buff 定义的条目；
两处与实际不符的旧文案（「未启用」「未计治疗加成」）已删除。

版本 `0.2.41`（versionCode 43），签名不变可覆盖安装。

---

## 0.2.40：新角色本地头像 / 编译修复

**编译错误根因**：0.2.39 的 `MiaoEquip.kt` 文档注释里写了
`weapon/*/data.json`、`weapon/*/calc.js` 这种通配路径。Kotlin 的块注释
**可以嵌套**，这里的 `/*` 又开了一层新注释，头部的 `/**` 因此一直没闭合，
整个文件被吞进注释 → `1199:1 Unclosed comment`；`MiaoEquip` 没编译出来，
连锁导致 `EnkaApi`（3 处）与 `MiaoBuff`（1 处）全部
`Unresolved reference 'MiaoEquip'` 及随之而来的类型推断失败。
修法：注释里改成 `weapon/<类型>/data.json`。

防复发：新增 `tools/check_kotlin.py`，用**栈式扫描**检查 Kotlin 嵌套注释
（此前只比较 `/*` 与 `*/` 数量，恰好数量相等但顺序错误，掩盖了问题），
同时覆盖引号/括号配对、重复 import、双逗号、Double 位置的裸整数字面量。
本地跑 `python3 tools/check_kotlin.py` 即可，不需要 Android SDK。

**新角色本地头像**：6.0~7.2 的新角色在 Enka 官方 `store/characters.json`
里还没有 `SideIconName`，0.2.39 只能显示文字占位。现从 miao-plugin
`character/<角色>/imgs/face.webp` 提取 **25 个 256×256 正脸头像**
（共 798KB），按**角色 ID** 命名打包到
`app/src/main/assets/avatar/<id>.webp`（避免中文与 `·` 文件名在 aapt 打包时的风险）。

`AvatarIcon` 增加可选参数 `avatarId: Int = 0` 与
`BitmapLoader.loadAsset(ctx, path)`（与远程图共用 LruCache）；
当 `iconName` 为空时**优先读本地头像**，失败再依次回退
enka.network → ambr.top → yatta.moe，最后才是文字占位。
三处调用（角色展柜 / 角色评分 / 伤害页选人）均已传入 `avatarId`。

版本 `0.2.40`（versionCode 42），签名不变可覆盖安装。

---

## 0.2.39：basic 技能补齐 / 新角色 ID / 武器套装 buff

**1. 补齐缺失的角色伤害（芙宁娜等）**：`calc.js` 的 details 有两种形态。
0.2.37 只处理了 `dmg(talent.a['X'], 'a2')`；另一类是
`basic(attr.hp * talent.e['海薇玛夫人伤害'] / 100 * 1.4, 'e')`
（上游 `DmgCalc.getDmgFn` 的 `dmgFn.basic`，`calcRet` 里 `mode='basic'`）
与 `heal(...)`。新增 `net/MiaoBasicSkill.kt`：**48 个角色 / 142 条技能**，
芙宁娜 11 条全部收录。表达式编译成 `BTerm`（可选面板属性因子 + 可选
15 级天赋倍率表（已 /100）+ 系数），`basicNum(levels, attrs)` 求值后作为
`MiaoDmg.SkillInput.basicNum`，走与常规技能相同的增伤/暴击/防御/抗性乘区；
heal 条目按 `dmgFn.heal` 口径单列治疗量（未计治疗加成，App 无对应输入）。

**2. 补齐 6.0~7.2 角色 ID**：`GenshinMeta.raw` 新增
`10000117~10000150` 共 19 个，数据取自 miao-plugin
`character/<角色>/data.json` 的 `id`/`name`/`elem`（`pyro→Fire` 等映射）。
Enka 官方 `store/characters.json` 目前只到 10000122，新角色没有
`SideIconName`，`iconName` 留空由 `AvatarIcon` 显示文字占位。
头部过时的「不再新增 7.0 及之后角色」注释一并更新。

**3. 武器 / 圣遗物套装 buff**：新增 `net/MiaoEquip.kt`，数据来源
`resources/meta-gs` 的 `weapon/*/data.json`、`weapon/*/calc.js`、
`artifact/data.json`、`artifact/calc.js`、`artifact/alias.js`：

| 数据 | 量 |
|---|---|
| 武器 id→名称 | 262 |
| 武器副词条 key | 250 |
| 圣遗物 id→套装简写 | 309 |
| 套装非静态 buff | 53 套 / 59 条 |
| 武器非静态 buff | 130 件（148 精炼档 + 42 data 表达式） |

精炼数值按上游 `weapon/index.js` 的 `step(start, start/4)` 展开成
`BExpr.Refine`（`BCtx.refine` 取档）；`step(40)[refine]` 这类表达式同样
编译成 Refine；`check` 里的 `element` / `characterName` 条件编译成
`ECheck.Elem` / `ECheck.CharName`。只收**非 isStatic** 的结算 buff——
静态面板加成已体现在 `fightPropMap`，不重复计入。

`EnkaApi` 在解析 `equipList` 前做一次**预扫描**，把武器名、精炼、
套装件数、各部位主词条 key 收齐（避免算单件评分时套装信息只累计到当前件），
再传给 `ScoreEngine.artifact` → `MiaoScore.artifactScore` 的预留参数，
启用 `MiaoRules` 里依赖 `weapon.name` / `weapon.bonusKey` /
`artis.is('绝缘4')` / 主词条位置的规则；同时存入 `EnkaCharacter` 供伤害页使用。
`MiaoBuff.bonus` 合并 `MiaoEquip.eval(...)` 的结果，角色卡显示武器精炼与套装件数。

**口径边界（如实说明）**：calc.js 里 28 条含 `Math.*` / 多行块 / 复杂
params 的 basic 表达式未收录；自定义 params 开关与无 UI 对应的武器 check
保守不生效；新角色头像为文字占位。

版本 `0.2.39`（versionCode 41），签名不变可覆盖安装。

---

## 0.2.38：角色专属 buff / 元素反应 / 编译修复

**编译错误修复**：0.2.37 的 `MiaoTalent.kt` 生成脚本把 `1.0`/`0.0` 这类
Double 字面量输出成裸整数 `1`/`0`，而 `t(... vararg v: Double)` 与
`SkillDef(..., base: Double)` 不接受 Int → 数百条 `ARGUMENT_TYPE_MISMATCH`。
现 `f()` 强制保留小数点，并新增「裸整数字面量」静态扫描（本次 0 命中）。

**三条缺倍率修复**：九条裟罗「E后Q首段伤害」「E后Q每段」、达达利亚
「断流·斩 伤害」。根因是倍率表达式解析器 `pct.replace(' ','')` 把键名里的
空格也删了，而 calc.js / talentData 的键是「天狗咒雷·金刚坏 伤害」
「断流·斩 伤害」这类带空格写法。改为 `strip()` 并容忍项间空白后，
**99 个角色 / 313 条技能，缺倍率 0**。

**`net/MiaoBuff.kt`（角色专属 buff）**：把 117 个角色 calc.js 的
**444 条 buffs** 数据化。上游形态是
`{ cons, check, sort, data: { dmg: 20, qCpct: ({params}) => ... } }`，
其中 data 值 568 个表达式里 565 个可编译。用递归下降把 JS 算术编译成
`BExpr` AST：`Const / Attr / Cat / ConsAtLeast / Cond / Add / Sub / Mul /
Div / Min / Max`。`calc(attr.mastery)` → `Attr("mastery")`，
`params.q ? 15 : 0` → `Cond(Cat("q"), Const(15), Const(0))`，
`cons: 6` / `check: params.cons_6 === true` → 命座门槛。
运行时按「用户可改面板 + 技能分类 + 命座」求值，`bonus()` 按键名前缀
（`qDmg`/`a2Cpct`/`ePlus` 等）汇总成 `BuffBonus`。

**`net/MiaoReaction.kt`（元素反应）**：移植 `DmgMastery.getMultiple`
五类精通系数（`pct` 25/9、`fusion` 16、`bonus` 5、`lunar`/`stellar` 6、
`shield` 40/9）、`erType.num` 增幅反应基数（蒸发/融化按元素 1.5 或 2、
超激化 4.6、蔓激化 5.0 等），以及 `eleBaseDmg` 60~90 级**逐项真实值**
（90 级 = 361.713，未做插值）。

**`MiaoDmg.calcSkill`** 按上游 `DmgCalc.calcRet` 分五支：
增幅（乘 `eleBase * eleNum`）、激化（倍率区加 `eleBaseDmg * eleBase * eleNum`）、
剧变（不吃攻击/防御/双爆）、月星（吃擢升与双爆）、常规。
伤害页逐技能显示已计入的 buff、反应类型与三值结果。

**口径边界（如实说明）**：未启用武器 / 圣遗物套装 buff
（`DmgBuffs.getWeaponBuffs` / `getArtisBuffs`，需武器名与套装名，
解析层仍未扩）、自定义 `params` 开关、20 个 `talent.X[...]` 表达式
（依赖完整 talentData 表）、3 条 `Math.floor` / 多行 return 复杂表达式；
这些保守计为 0，不会给出虚高数值。

版本 `0.2.38`（versionCode 40），签名不变可覆盖安装。

---

## 0.2.37：天赋等级伤害 / 24 小时缓存 / 精简配队功能

**角色伤害（核心改动）**：新增 `net/MiaoTalent.kt`，静态数据来自
`resources/meta-gs/character/<角色>/calc.js` 的 `details` 与 `data.json` 的
`talentData`（15 级天赋倍率表），共 **100 个角色 / 317 条技能定义**。
把 `dmg(talent.a['X'] + talent.q['Y'] / 8, 'a2', 'melt')` 这类倍率表达式
编译成 `Term(tab, coef, values[15])`，`values` 已 /100 与 `MiaoDmg.calc` 的
skillMvp 同单位；运行时 `SkillDef.mvp(levels)` 按天赋等级取下标求和，
不需要内嵌 JS 引擎，也不需要把整套 talentData 搬进 APK。

天赋等级取自展柜 `skillLevelMap`，照 miao `EnkaData.getTalent` 的口径把
技能 id 升序映射到 `a/e/q`；`EnkaCharacter` 新增 `talents: Map<String, Int>`。

**交互**：移除原「手填攻击力/倍率/暴击/增伤」计算器，改为先选展柜角色，
再修改生命值 / 攻击力 / 防御力 / 元素精通 / 元素充能效率 / 元素伤害加成 /
暴击率 / 暴击伤害，初始值来自 `fightPropMap`，切换角色按 `avatarId` 重置。
每条技能展示分类、倍率、反应标记与期望 / 暴击 / 非暴击三值。

**口径边界（如实说明）**：当前仅攻击力、暴击率、暴击伤害、元素伤害加成
参与结算；生命 / 防御 / 精通 / 充能要靠角色专属 `buffs`（JS 函数）与
`DmgMastery` 反应表才生效，本版未启用，页面已明确标注。角色专属 buff、
`DmgBuffs`、`eleBaseDmg` 反应表、星铁分支同样未移植；calc.js 里写成多行块
或多次 `dmg()` 组合的复杂条目（及 3 条缺倍率表的条目）未收录，页面给提示。

**缓存**：`EnkaApi.MIN_TTL` 从 5 分钟改为 **24 小时**，取
`max(24h, 服务端 ttl)`；同 UID 获取成功后 24 小时内不再自动重复拉取，
「强制刷新」手动入口保留。请求与缓存读写逻辑本身未改。

**功能精简**：移除「配队评分」「共鸣覆盖率」两个工具项，连带删掉
`TeamBlock` / `ResonanceBlock` / `CharacterPicker` / `CharacterGridItem`、
`ENKA_MODES` 与 `enkaTitle` 映射、`GenshinMeta.resonanceOf`。
理由：手机端实现完整队伍强度评估成本过高，上一轮调研见 0.2.36 对话结论。

数值验证：甘雨 10/10/10 天赋下「霜华绽发伤害」倍率 3.917、
期望 9454（2200 攻 / 60/120 双爆 / 46.6 增伤）；317 条技能在 1/8/10/13/15
级下倍率全为正且有限。

版本 `0.2.37`（versionCode 39），签名不变可覆盖安装。

---

## 0.2.36：miao 伤害公式 / 角色评分位置 / 圣遗物折叠

**角色评分**：右侧把评级与总分位置互换，`markClass` 用大号主色（`title2`）显示，
`${totalScore} 分` 改成 11sp 灰字放在下面。

**角色伤害（miao 算法替换）**：查 miao-plugin 源码确认存在完整算法
`models/dmg/DmgCalc.js::calcRet`（配套 `DmgAttr` / `DmgBuffs` / `ProfileDmg`）。
本版新增 `net/MiaoDmg.kt`，移植 gs 常规分支的核心结算：

```
dmgBase = atk * pctNum * (1 + multiNum) + plusNum
avg = dmgBase * dmgNum * (1 + cpctNum * cdmgNum) * defNum * kNum
dmg = dmgBase * dmgNum * (1 + cdmgNum)          * defNum * kNum
```

其中 `defNum = (level+100)/((level+100)+(enemyLv+100)*(1-enemyDef)*(1-enemyIgnore))`，
`kNum` 走上游 `kx = 10 - 减抗` 的分段（默认 0.9），`cpctNum` clamp 0~1 且为 0 时
`cdmgNum = 0`。默认敌人等级 103 来自 `ProfileDmg.calcData({ enemyLv = 103 })`。
`ScoreEngine.damageExpect` 改为返回 `MiaoDmg.Result(avg / crit / nonCrit)`，
伤害页一行同时给出暴击与非暴击。

未移植：角色专属 `character/<角色>/calc.js` 天赋倍率与 buff、`DmgBuffs`、`DmgMastery`
与 `eleBaseDmg` 反应表、星铁分支。App 伤害页是「手动填面板 → 单次期望」，
没有上游 profile 的完整 buff / 天赋数据，输入形态与展柜解析层都没动。

**圣遗物评分折叠**：`ArtifactBlock` 用 `remember { mutableStateOf(emptySet<Int>()) }`
记录展开的角色，默认全折叠；头部 `InfoCard` 内一行可点，显示角色名 / 评级 /
合计分 / 件数 / ▸▾，展开后才渲染 `ArtifactCard`，避免角色多时列表过长。
用普通 `if (open)` 条件渲染，不引 `AnimatedVisibility`，避开 ColumnScope 的 DSL 限制。

**配队评分**：miao 里没有「配队评分」算法，只有 `calc_auto.js`「组队加成伤害」
（`cfg_system.js` 的 `teamCalc`，自述测试阶段、固定 buff 非真实面板），且需角色专属
`calc_auto.js` + 完整 profile，与 App 的元素构成 / 共鸣 / 平均分不是一回事。
按用户口径本版**不修改** `TeamBlock`，调研结果在对话中给出。

版本 `0.2.36`（versionCode 38），签名不变可覆盖安装。

---

## 0.2.35：补齐 miao 评分标准（角色自定义规则 + 基础属性）

用户把 `resources/meta-gs/character` 拆成两个 zip 上传，本版把 0.2.34 留的两块补齐。

**`net/MiaoRules.kt`**：77 个 `character/<角色>/artis.js` 自定义评分规则。
JS 原形态统一为「以 `usefulAttr[角色]` 为基 → 若干 if 顺序叠加 `particularAttr` 覆盖 →
title 非空则 `def(particularAttr, title)`，否则 `def(usefulAttr[角色])`」。
用脚本把 42 种条件编译成 `MiaoCond` AST（`Cmp` / `Weapon` / `WeaponBonus` / `SetAbbr` /
`MainAttr` / `Not` / `And` / `Or`），覆盖项编译成 `Branch`，运行时逐条等价求值。
66 个标准规则自动生成；11 个特殊写法（`switch` / `rule(title, weights)` / 局部变量累加 /
`title = []` 重置 / `rule()` 自定义标题）在 `special()` 里逐行手写还原。

**`net/MiaoBaseAttr.kt`**：129 个 `data.json` 的 `baseAttr`（90 级满突破 hp/atk/def），
替换 `ArtisMarkCfg.getCfg` 里写死的默认值 `{ hp:14000, atk:230, def:700 }`。
plus 类小词条的 `mark` / `fixWeight` 折算公式里 `baseAttr[k] + 520` 现在逐角色精确。
同时带入 129 个 `abbr`，供 `classTitle` 显示。

**上下文**：`MiaoScore.artifactScore` 新增 `critScore / mastery / recharge / hp / cons`
参数，`EnkaApi` 从已解析的 `fightPropMap` 与 `talentIdList` 直接传入，请求与缓存逻辑未动。
`elem` 从工程中文元素名映射成 miao 的 `anemo`/`pyro` 形态，供旅行者 `switch(elem)` 用。

**未启用的部分（如实说明）**：`ArtisMarkCfg` 自带的武器 / 绝缘4 / 西风动态调权，
以及 artis.js 里依赖 `weapon.name` / `weapon.bonusKey` / `artis.is(套装)` / 主词条位置的
条件，需要武器名与套装名。`MiaoCtx` 已预留 `weaponName` / `weaponBonusKey` /
`setAbbrs` / `mainKeys` 四个字段，缺数据时相关条件返回 false（回落通用权重，不会给错分）；
按「角色展柜获取不做改动」的要求，解析层本版没有扩，补存后自动生效。

**数值验证**：甘雨同一套圣遗物，通用权重 5 件 `56.9/36.7/42.6/45.3/51.1`、
总分 232.6、平均 46.5；命中「永冻」自定义规则（mastery→0、recharge→55）后
`47.0/35.7/43.6/42.9/42.8`、总分 212.0、平均 42.4。125 个角色配置 `posMaxMark` 全为正。

版本 `0.2.35`（versionCode 37），签名不变可覆盖安装。

---

## 0.2.34：miao-plugin 圣遗物评分 / 加载圈不再漂移

**评分改为 miao-plugin 算法（方案 A）**：新增 `net/MiaoScore.kt`，逐行移植
`models/artis/ArtisMarkCfg.js` 的 `getCfg`、`models/artis/ArtisMark.js` 的
`getMaxMark` / `getMaxAttr` / `getMainMaxMark` / `getPosMaxMark` / `getMainKey` /
`getMark` / `getMarkClass` / `getMarkDetail`。数据来自
`resources/meta-gs/artifact/artis-mark.js`（`usefulAttr`，125 个角色 × 10 词条权重）与
`artifact/extra.js`（`attrMap` / `attrPct` / `mainAttr` / `subAttr` / `basicNum`）。

口径：单件 0~66 分（上限 70）、5 件总分 0~330、评级按总分 / 5 取
`D/C/B/A/S/SS/SSS/ACE/MAX`（阈值 7/14/21/28/35/42/49/56/70）。原
「副词条折 roll → 0~100 综合分 → S+/S/A/B/C」已移除；`ScoreEngine` 只剩薄封装与伤害期望。

**展柜获取不改**：仍 `https://enka.network/api/uid/{uid}` + ttl 缓存；`EnkaApi.parse` 的
请求、缓存、字段解析全未动，只在已有的 `equipType` / `mainPropId` / `statValue` / `element`
上补传角色名、部位 idx、主词条、元素给评分器。工程 `GenshinMeta.propId()` 把
`FIGHT_PROP_*` 折成数字 id，再映射到 miao 词条 key，数值单位天然一致（百分数已是 3.9 这类）。

**未启用、按需可补**：`character/<角色>/artis.js` 自定义规则（character 目录未上传），
以及 `ArtisMarkCfg` 的武器 / 绝缘4 / 西风动态调权（需武器名与套装名，解析层没动）。
`baseAttr` 因此用 miao 源码默认 `{ hp:14000, atk:230, def:700 }`。

**数值验证**：用 enka.py 文档里甘雨的一套真实圣遗物跑等价实现，5 件得
56.9 / 36.7 / 42.8 / 45.3 / 50.8，总分 232.4、平均 46.5 → `SSS`，与星天水镜示例量级一致。

**加载圈漂移修复**：Miuix `overScrollVertical` 的阻尼位移与松手 spring 回弹会叠加到
滚动 Column 的 placement，刷新期间把圈一起带走。现在读出已写入
`TopAppBarState.overscrollOffset` 的同一位移，在放置前减掉，圈稳定常显；只读不写，
0.2.31 的「最上端下拉标题栏」联动不受影响。

版本 `0.2.34`（versionCode 36），签名不变可覆盖安装。

---

## 0.2.33：排序组件完全照搬 HyperLyric / 加载圈最短展示 0.5s

**排序组件**：用户提供的 [limczhh/HyperLyric](https://github.com/limczhh/HyperLyric) 仓库最新提交（`8b7791b`，Dec 3, 2026）是 `build: 升级 miuix 至 v0.9.5-rc04 并升级 kotlin 至 2.5.0`，与本工程依赖版本完全一致 —— 0.2.32 里「rc06 参数在 rc04 未验证」的顾虑不成立。因此撤掉自绘行布局，`SortableList` 完全照搬上游 `ui/component/ReorderableCheckboxList.kt`：Miuix 官方 `CheckboxPreference`（`checkboxLocation = CheckboxLocation.Start`、`endActions = { DragHandleIcon() }`、`holdDownState = isDragging`）、`rememberReorderableLazyListState`、`ReorderableItem`、`longPressDraggableHandle`、`DragHandleIcon` 的 Canvas 三条圆头横线与 8.dp offset 全部逐行对齐。保留项属于「文案和内容」：SortItem 文本、条目数据、`singleSelect` / `maxChecked` 约束、✕ 标题 ✓ 顶栏。

**加载动画时序**：记录圈开始展示的时间点，刷新在 0.5s 内完成时补足剩余时长让圈转满 0.5s 再收起；超过 0.5s 的慢刷新完成即收起，不再额外硬等半秒。收尾仍是 `refreshing = false` 淡出并收缩专属空间 → 240ms 后 `holdOffset = 0f` 上移界面。

**下载管理器标题**：「原神·天空岛服(官方服)」。

第 4 项（原神角色评分 / 展柜 API 与开源项目）为对话内调研，**不写进 App**。

版本 `0.2.33`（versionCode 35），签名不变可覆盖安装。

---

## 0.2.32：动态官服下载 / HyperLyric 排序组件 / 文案精简

**下拉动画**：静止态隐藏（启动 App 不露转圈），下拉开始显示并全程常显，松手且过阈值才发请求；加载成功后停 0.5s → 隐藏圈并收缩专属空间 → 240ms 后上移界面。

**悬浮窗 toast**：删掉「调整大小」进出提示与「已记住悬浮窗大小」，尺寸仍记忆；「恢复默认大小」「重载」的 toast 保留。

**原神下载（方案 A）**：`Intents.GAME_APK_PORTER` = `https://ys-api.mihoyo.com/event/download_porter/link/ys_cn/official/android_default`，即官服官网「游戏下载」按钮的官方跳转接口，返回 302 到当前版本 APK 直链（`autopatchcn.yuanshen.com/.../*.apk`）。点击时后台线程读 `Location` 解析直链，交给系统 `DownloadManager`；解析失败则把入口本身交给 DownloadManager 自己跟随重定向，文件名从直链末段取。版本更新无需发版。

> 沙盒出口 IP 被米哈游网关 `policy_default_denied` 拒绝，无法实测 302，接口路径与行为依据公开资料交叉确认；真机首次点击若失败会提示改用「原神官网」入口。

**排序组件重构**：按用户提供的 HyperLyric 源码，对应「内容布局 → 双行歌词 → 下一句歌词」编辑面板的 `ui/component/ReorderableCheckboxList.kt`（`ContentLayoutSections.kt` 里 `LyricSecondaryContent.NEXT_LINE` 列表）。新增 `sh.calvin.reorderable:reorderable:3.1.0`（上游同版本），`SortableList` 改为 `rememberReorderableLazyListState` + `ReorderableItem` + `longPressDraggableHandle`；行形态照 `CheckboxPreference(checkboxLocation = Start, endActions = 三横线手柄, holdDownState = isDragging)`，整行可点切换、长按拖拽、跨行 `TextHandleMove` 触感。首页常用功能排序 / 板块排序 / UID 排序共用。

> 一处差异：上游锁 `miuix 0.9.5-rc06`，本工程锁 `rc04`。`CheckboxPreference` 的 `endActions` / `checkboxLocation` / `holdDownState` 在 rc04 未验证存在，故用本工程已验证的 Miuix 官方 `Checkbox` + 自绘行布局还原同款形态，拖拽引擎与交互一致。要 100% 用上游组件类型，需升级 miuix（会牵动主题层与 blur），按你的习惯先没自行决定。

### 第 4 项：UIGF 可行性分析（本版不替换）

**查到的**：[uigf.org](https://uigf.org/zh/) 是「统一可交换抽卡记录标准 / 成就标准」组织。`/zh/api` 列出的公开 API 只有三类：`https://api.uigf.org/identify/{game}/{text}`（单个文本→`item_id` + `lang`）、字典下载 `GET /dict/{game}/{lang}`、Json 语言包 MD5 校验；此外站点还有「米哈游 API 合集」文档页（如 `sdk-static.mihoyo.com/hk4e_cn/mdk/launcher/api/content` 启动器推荐内容）。UIGF 标准正文是 v4.2 的 JSON Schema（uid / timezone / lang / list[gacha_id,gacha_type,item_id,count,time,name,item_type]）。

**当前工程的数据来源**：角色展柜与 6 个评分页走 `enka.network/api/uid/{uid}`；资讯走米游社 `getNewsList` + 远程 JSON 快照；更新日志走 GitHub Releases；本地还有 `chars.json` / 内置角色表做名称与 ID 映射。

**结论**：UIGF **不是** Enka / 米游社 / GitHub 的替代数据源，它不返回角色面板、树脂、资讯或版本信息，直接「把数据功能 API 换成 uigf.org」会让评分与展柜全部失效。可落地的结合点有三条：① 用 `dict` / `identify` 替换本地 `chars.json` 做物品名 ↔ item_id 映射（收益最明确，但会引入公益服务的可用性依赖）；② 若后续做抽卡记录导入/导出，采用 UIGF v4.2 格式（目前工程没有该功能）；③ 按 UIGF 收录的米哈游 API 合集文档校正启动器/下载接口（与本工程数据页无关）。

**想请你确认**：你说的「数据功能的 api」具体指哪一块 —— 评分/展柜的 Enka、资讯、数据源设置，还是想新增抽卡记录相关功能？以及是否接受依赖 `api.uigf.org` 这类公益服务（限流、网络可达性、字典体积都要考虑）。确认后我再替换，本版一律没动。

**文案精简**：删掉首页资讯卡「点条目跳米游社 App，没装则走浏览器」、常用功能「最多 8 个 · 点「更多」排序与增删」、板块排序说明与副标题、UID 列表标题括号说明、默认启动原神页整段说明。资讯说明行任何情况固定「米游社官方资讯」；NewsApi 缓存 TTL 30 分钟 → 1 小时，1 小时内仍标「实时」，超时/失败回退才变「缓存」，所有分支 message 统一为「米游社官方资讯」，不再出现「30 分钟内的缓存，点「刷新」可强制重拉」与「· 8 条」。

版本 `0.2.32`（versionCode 34），签名不变可覆盖安装。

---

## 0.2.31：二级页模糊与顶栏下拉联动 / 加载圈常驻

**二级页顶栏模糊**：0.2.30 给 `SubPage` 加了 `rememberBlurBackdrop`、全屏捕获层和 `barBlurEffect`，但 content 仍吃 Scaffold 的 `padding` —— 捕获层顶部只有 `rememberLayerBackdrop` 铺的纯 surface，顶栏 `textureBlur` 采到纯色，看起来依旧没有模糊。本版照 InstallerX 二级页（`MiuixPreferredPage` + `InstallerMiuixBackdropSurface`）与首页 0.2.29 的结构：内容 Box 不再吃 padding，`padding` 通过 `LocalPageInsets` 下发给二级页滚动列的首尾 spacer（`PageScrollColumn` / `PageColumn` / `LaunchAppScreen`），初始避开顶栏、滚动时卡片进入顶栏背后被采样。

> `MaterialHistoryScreen` 的内层滚动列带 `weight(1f)` 且外层已有 padding，结构特殊，本版只统一接了滚动行为、没塞 spacer，避免破坏布局；它的顶栏玻璃态可能仍偏弱。

**下拉标题栏联动**：按用户提供的 Miuix 源码 `example/shared/utils/PageUtils.kt`，官方 `pageScrollModifiers` 是把 `nestedScroll(behavior.nestedScrollConnection)` 挂在**滚动列本身**，并把 `overScrollVertical(onOffsetChanged = ...)` 的阻尼位移写进 `TopAppBarState.overscrollOffset`。此前 connection 挂在 Scaffold、滚动列只写不带回调的 `overScrollVertical()`，越界位移只用于列表自身回弹，标题栏不跟随。新增 `ui/PageScroll.kt`（`LocalPageScrollBehavior` / `LocalPageInsets` / `Modifier.pageScrollModifiers()`），8 处滚动列统一接线；Scaffold 上移除重复 connection，避免父子两处各消费一次导致折叠双倍。

> 风险如实说明：`overscrollOffset` 是按你发的 miuix 仓库 master 源码写的，本地没有 `0.9.5-rc04` 制品可核验。若 CI 报 `Unresolved reference: overscrollOffset`，把 `e:` 行贴我，我换成 rc04 可用的等价写法。

**加载圈常驻**：`indicatorVisible` 恒 true、专属空间恒 36dp、`progress` 固定 `1f`，`InfiniteProgressIndicator` 自带无限旋转 —— 加载完成后圈仍显示并转，不再隐藏。收尾保留停 0.5s 再 `holdOffset=0f` 上移界面；`refreshing` 只作内部状态复位供手势判断，不再触发淡出与空间收缩。

**原神下载**：本版**未改动**。现有实现仍是 `Intents.GAME_APK_URL` 占位链接 + 系统 `DownloadManager`；按你的要求，官方直链口径与交互形态先确认再改，不自行判断。

版本 `0.2.31`（versionCode 33），签名不变可覆盖安装。

---

## 0.2.30：下拉转圈常显 / 二级顶栏模糊 / 启动按钮上移

**下拉刷新时序**：`indicatorVisible` 由 `refreshing` 改回 `pullPx > 0f || refreshing`，`MiuixLoadingRing` 的 `progress` 固定传 `1f` —— 下拉一开始就完整转圈并一直显示到加载结束，不再按跟手进度渐显、也不再「松手才出现」。但「发请求」仍只在 pointer up 且超过阈值时 `refreshAll`：下拉途中只显示圈、不请求；未过阈值松手则圈淡出、专属空间收缩。加载成功后保持 0.2.28 的两步：停 0.5s → `refreshing=false` 隐藏圈并收缩空间 → 240ms 后 `holdOffset=0f` 上移界面。

**二级页面顶栏**：照 InstallerX 二级页（`MiuixPreferredPage`）的做法，`SubPage` 自己 `rememberBlurBackdrop(RimuTheme.useBlur)`，`TopAppBar` 用 `Modifier.barBlurEffect(backdrop)` + `backdrop.appBarColor()`，与首页 `topBarContent` 完全同款两行；content 根改成全屏 Box 挂 `contentBackdrop`（等价上游 `InstallerMiuixBackdropSurface`），Scaffold 的 padding 放进捕获层内部的内层 Box。TopAppBar 在 `topBar` 槽、位于捕获层外，不触发官方 `shouldSkipSampling` 自采样保护。

> 如实说明：二级页各 Screen 仍用 `Modifier.padding(...)` 而非 `contentPadding` 避让顶栏，初始态顶栏采到的是捕获层的 surface 底色（标准玻璃态）；要做到首页那种「滚动时卡片透出」，需把各页面滚动列统一改成 `contentPadding`，改动面较大，按你的习惯先没自行扩展。

**启动原神按钮**：`bottom` 22dp → 96dp，通栏 / 悬浮两种模式统一位置。通栏底栏约 60~70dp，悬浮胶囊 52dp + 12dp 底距 + 手势条约 24dp ≈ 88dp，取 96dp 留余量；后续 tab 增多胶囊只变宽不变高，也不会再遮挡。

版本 `0.2.30`（versionCode 32），签名不变可覆盖安装。

---

## 0.2.29：顶栏与胶囊模糊归位 / 松手后再刷新

**顶栏模糊消失**：对着 InstallerX `SettingsPagerContent` 与官方 `NavigationBar.kt` 定位到，上游是 `Scaffold(contentWindowInsets=...)` 只把 padding 作为 `outerPadding` 下发给各页面，`HorizontalPager` 自身**不带 padding**、铺满整屏，backdrop 挂在它外层的全屏捕获 Box 上；页面再把 outerPadding 变成滚动列首尾的 spacer。这样初始内容避开顶栏，向下滚时卡片会滚进顶栏背后被采样到 —— 顶栏才有真毛玻璃。

0.2.28 的 Pager 带 `.padding(padding)`，捕获层顶部只有 `rememberLayerBackdrop { drawRect(surfaceColor); drawContent() }` 铺的那层纯 surface，顶栏消费者采到纯色，模糊后仍是纯色，所以「模糊消失」/白块。这版把 Pager padding 去掉，`outerPadding` 传给 HomeScreen / ToolsScreen / MoreScreen，三页滚动列首尾各补一个 spacer 等价旧避让。所有消费者仍在捕获层外，不触发官方 `shouldSkipSampling`。

**底栏模糊尺寸**：官方 `FloatingNavigationBar` 的根是 `Column(Modifier.fillMaxWidth())`，胶囊只是内部 `.align(CenterHorizontally)` 的 Row。0.2.28 把 `barBlurEffect` 挂在外层 Box，尺寸被 `fillMaxWidth` 撑成整行 → `textureBlur` 画出截图里那条比胶囊宽一大圈的灰白带。官方实现中传给组件的 `modifier` 接在 `.squircleBackground(color).then(modifier).padding(horizontal)` 之后，**正好作用于胶囊本体 Row**，所以把模糊传进这个参数、`shape` 用官方同款 `50.dp` 圆角，模糊就只覆盖胶囊；外层 padding 只负责定位，官方自带 `dropShadow` 保留。

**下拉刷新**：手势在 pointer up 且超过阈值时才触发 `refreshAll`，下拉途中只跟手下移、不显示圈也不请求；专属空间只在 `refreshing` 时展开。加载动画上移 6dp、空间 28→36dp、`MiuixLoadingRing` 缩放 0.72→0.92（约 18.4dp）。0.2.28 的「停 0.5s → 先隐藏圈 → 240ms 后再上移」与默认灰色保留。

版本 `0.2.29`（versionCode 31），签名不变可覆盖安装。

---

## 0.2.28：模糊采样范围与尺寸修正 / 刷新圈先隐藏再上移

**顶栏白色块**：对着 Miuix 官方 `LayerBackdrop.drawBackdrop` 源码定位到 —— 采样是 `translate(-offset)` 后 `drawLayer(graphicsLayer)`，**录制图层的尺寸就是捕获层节点的尺寸**。0.2.26 为修采样偏移把 `contentBackdrop` 挂到带 `.padding(padding)` 的 `HorizontalPager` 上，捕获层因此只从顶栏下方开始；顶栏消费者向上采样时超出录制图层，只剩 `BlurColors` 的 80% surface 混合色，即截图中那块「上方三分之二白色、无模糊」。

现在捕获层改回**全屏 Box**（从状态栏下铺到屏幕底），Pager 的 padding 留在捕获层内部；消费者仍全部在捕获层外（顶栏 / 通栏底栏在 Scaffold 槽，悬浮底栏是捕获层的兄弟节点），不触发官方 `shouldSkipSampling` 的自采样保护。对齐 InstallerX `InstallerMiuixBackdropSurface` 的「固定采样视口」思路。

> 如实说明：这样修好后顶栏整块采样范围一致、不再有割裂白块；但因为 Pager 内容仍被 padding 限制在顶栏下方，顶栏采样到的是 surface 底色而非滚动内容，属于 Miuix 标准玻璃态。若要「内容滚动时透过顶栏看到毛玻璃」，需把三个页面的滚动列改成 `contentPadding` 让内容滚进顶栏背后 —— 改动面较大，按你的习惯先不自行扩展，需要的话告诉我。

**底栏模糊尺寸**：`barBlurEffect` 此前挂在带 `navigationBarsPadding` + 左右 16dp / 底部 12dp padding 的同一个 Box 上，`textureBlur` 的 shape 覆盖「胶囊 + 四周留白」整块，视觉上就是比胶囊大一圈的灰白圆角块。现在 padding 只做定位，模糊挂到仅包住 `FloatingNavigationBar` 本体的内层 Box。

**刷新收尾顺序**：此前 `refreshing` 与 `holdOffset` 同时归零，圈被页面上移一起带走、飘出屏幕才看不见。现在拆成两步 —— 停 0.5s 后先 `refreshing=false` 让圈淡出并收缩专属空间，再等 240ms 才 `holdOffset=0f` 上移；位移改为只由 holdOffset 驱动，与 refreshing 解耦。指示器预留空间加 `clipToBounds()` + `AnimatedVisibility` 淡入淡出，空间收缩到 0 时内容不会溢出到卡片上。

版本 `0.2.28`（versionCode 30），签名不变可覆盖安装。

---

## 0.2.27：主题层与骨架重构 / 模糊记忆 / 指示器预留位置

按用户确认的范围「**主题层 + 主界面骨架**」重构，不动导航栈与其它业务页。

**1. 模糊重启自动关闭**：撤销 0.2.25 的会话态安全网，`Prefs.init` 启动直接读 `sp.getBoolean("blur_effect", false)`。层级（0.2.25）与位置（0.2.26）已修好且不再闪退，无需再以「每次启动默认关」兜底。

**2. 主题层重构**（对照 Miuix 官方 `ThemeController` 与 InstallerX `InstallerTheme` / `InstallerMiuixTheme`）：

- 新增 `ui/ThemeState.kt`：不可变 `ThemeState` 快照 + `LocalThemeState`，并提供 `object RimuTheme` 只读访问器（与 `@Composable fun RimuTheme` 同名共存，官方 MiuixTheme 即如此）
- `RimuTheme` 改为无参，**自己订阅** `Prefs` 的全部全局 Compose 状态，算好快照后用 `CompositionLocalProvider` 下发；`RimuApp` 不再逐项传 8 个参数，骨架层也不再散落读 `Prefs.xxxState`
- 同上游引入 `movableContentOf`：主题切换时把内容整体搬家、不重建 composition，减少「换个主题色页面状态被重置」这类反复出现的问题
- controller 仍是官方 `ThemeController`，Monet 路径显式读 `system_accent1_500`；纯黑只覆盖 surface。上游 `InstallerTheme` 同时支持 material3 引擎与 MIUIX UI 版本，本工程按之前约定排除「UI 引擎 / MIUIX UI 版本」，只保留 Miuix 分支，**不引入 material3 依赖**

**主界面骨架**：`App.kt` 的 Scaffold / TopAppBar / NavigationBar / HorizontalPager 与 backdrop 层级保持 0.2.26 已对齐 `SettingsCompactLayout` 的结果，状态读取统一走 `RimuTheme.state`。悬浮模式仍**不传 `bottomBar`**（0.2.9 验证过的去背景修复），没有照搬上游把浮动栏放进 bottomBar 槽的写法；导航栈与其它业务页未动。

**3. 主题设置**：「Miuix」分组的设置项全部合并进「主题风格」分组的同一张 Card，顺序为启用悬浮底栏 / 主题模式 / AMOLED 纯黑背景 / 启用模糊 / 自定义颜色 / 动态颜色 / 调色板样式 / 颜色规格；移除底部「启用模糊需 Android 13 及以上…纯黑背景优先于动态颜色生成的背景色」两行说明，色板下的说明保留。

**4. 首页刷新图标**：`InfiniteProgressIndicator` 不再传 `color`，恢复官方默认 `Color.Gray`（此前取主题主色会随莫奈/预设色变化）。删掉叠在内容上方的 `align(TopCenter)` 浮层，改为滚动列顶部一段 `animateDpAsState(0→28dp)` 的专属空间，指示器画在其中，内容自然下移/上移，不再覆盖任何卡片或文字；0.2.26 的「停 0.5s 再上移界面」与跟手 spring / tween 保留。

版本 `0.2.27`（versionCode 29），签名不变可覆盖安装。

---

## 0.2.26：顶栏底栏按 InstallerX 重构 / 下拉指示器嵌入界面

**模糊位置修正 + 顶栏底栏重构**（用户确认模糊不再闪退后提出）

对照 InstallerX-Revived 源码的三处结构：

| 上游位置 | 做法 |
|---|---|
| `SettingsPagerContent` | `layerBackdrop` 直接挂在 `HorizontalPager` 的 modifier 上 |
| `SettingsCompactLayout` 非悬浮分支 | `Box( Modifier.textureBlur(...).background(barColor) ) { NavigationBar(color = barColor) }` |
| `InstallerMiuixTopAppBar` 非 useOs4 分支 | `TopAppBar( modifier.installerMiuixBlurEffect(backdrop), color = backdrop.getMiuixAppBarColor() )` |

此前捕获层是外层 `fillMaxSize` Box，而 Pager 又带 `.padding(padding)`，两者坐标系不一致 → 顶栏/底栏采样到的内容整体偏移，即「模糊效果位置不太正常」。现在把 `contentBackdrop` 挂到 Pager 自身，与上游完全同构；顶栏去掉 `fillMaxWidth()`；通栏底栏改为上游的「容器 Box 承载模糊 + 内层 NavigationBar」结构，新增 `Backdrop.kt::barSurfaceBlur()`，混合色取 surface 的 80%（不能取透明的 barColor）。悬浮底栏仍用官方 `FloatingNavigationBar` 叠加在 content、位于捕获层外，**没有**引入上游 `FloatingBottomBar` 的 liquid glass / `tabsBackdrop` 组合采样，因为本项目用的不是那个自绘组件。

**下拉刷新三项调整**

- 转圈调小：官方 `InfiniteProgressIndicator` 内部是 `Spacer(modifier.size(size))`，会覆盖外部 `Modifier.size`，所以 0.2.24 传的 `28.dp` 实际没生效（一直是默认 20dp）。改用 `graphicsLayer` 缩放视觉到约 14.4dp，不依赖 rc04 是否暴露 `size` 参数
- 指示器直接嵌入界面：删掉 `shadow + clip(CircleShape) + background(surface) + padding(10.dp)` 圆形悬浮胶囊，只留跟手位移
- 加载成功后停 0.5s 再上移：刷新期间用 `holdOffset` 保持下拉位移、指示器继续转，`finally` 里 `delay(500)` 后归零；跟手阶段高刚度 spring，恢复阶段 `tween(260)` 平滑上移，不再「指示器一消失界面瞬间弹回」

版本 `0.2.26`（versionCode 28），签名不变可覆盖安装。

---

## 0.2.25：按 Miuix 官方源码受控恢复模糊（方案 3）

用户提供了 Miuix GitHub 源码（`miuix-blur` 模块），配合已有的 InstallerX-Revived 源码，把闪退真因定在**捕获层与消费者的层级关系**上，而不是 backdrop 的 onDraw。

| 依据 | 结论 |
|---|---|
| `LayerBackdrop.kt` → `shouldSkipSampling()` | `"Miuix: Skipping backdrop self-sampling. Place consumers outside the layerBackdrop capture."` |
| 官方中文 `docs/zh_CN/guide/blur.md` | 「如果采样源由祖先捕获或正在录制，Miuix 会跳过该次采样」 |
| InstallerX `InstallerMiuixBackdropSurface` | `layerBackdrop` 挂在 Scaffold content 的**内层 Box**，顶栏/底栏都在它外面 |

此前本工程把 `layerBackdrop` 挂在 body 的**外层 Box**，悬浮底栏的 `textureBlur` 因此落在捕获层内部 —— 自采样、录制中的 graphicsLayer 被再次绘制，RenderEffect 链路上抛异常，与「停用模糊后就不崩」的现象吻合。

**修复**：`App.kt` 的 body 拆成两层 Box，捕获层只包 `HorizontalPager` 内容；`TopAppBar`、`NavigationBar`、`FloatingNavigationBar` 三个 `textureBlur` 消费者全部移到捕获层之外。其余照旧：`rememberLayerBackdrop { drawRect(surfaceColor); drawContent() }`（InstallerX 同款）、80% surface 混合、SDK_INT >= 33 门控（等价官方 `isRuntimeShaderSupported`）。

**受控安全网**：模糊开关改为「会话态」—— `Prefs.init` 启动一律不读持久化的 `true`（sp 仍由 `blurEffect` 写入）。这样即使个别机型仍抛异常，**重启必定能进 App**（默认不透明栏），不会再现 0.2.21 那种「开了模糊再也进不去」。需要每次启动自动恢复上次开关，把该行改回 `sp.getBoolean("blur_effect", false)` 即可。0.2.22 的崩溃自愈按要求保持撤销，没有加回。

依赖、设置面板「启用模糊」开关项、`ui/Backdrop.kt`、0.2.24 的官方加载动画全部保留。

### 0.2.25 编译修补（插件解析）

推 0.2.24 时 Actions 报 `Plugin [id: 'org.jetbrains.kotlin.plugin.compose', version: '2.5.0'] was not found`，四处仓库（Google / dl.google / MavenRepo / Gradle Central Plugin Repository）都找不到 `org.jetbrains.kotlin.plugin.compose.gradle.plugin:2.5.0` 这个 **marker**。

已核实 `repo1.maven.org` 上 marker、实现 artifact `org.jetbrains.kotlin:compose-compiler-gradle-plugin:2.5.0`、以及传递依赖 `org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0` 三者都真实存在（均 2026-12-02 发布），属 CDN 节点同步滞后。修补只动 `settings.gradle.kts`：

- `resolutionStrategy.eachPlugin` 给 `org.jetbrains.kotlin.plugin.compose` 也加 `useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:$ver")`，和 AGP 一样跳过 marker 这一跳
- `pluginManagement.repositories` 把 `https://repo1.maven.org/maven2` 直连提到第一位，`mavenCentral()` 紧随其后，Google / dl.google / Plugin Portal 依次兜底
- 版本 catalog、`build.gradle.kts`、workflow 及其已有的一次 `--refresh-dependencies` 重试都没动

### 0.2.25 第二次编译修补（撤销 compose 映射 + 多轮重试）

上一小节给 `org.jetbrains.kotlin.plugin.compose` 加了 `useModule` 后，编译报错变成：

```
could not resolve plugin artifact 'org.jetbrains.kotlin:compose-compiler-gradle-plugin:2.5.0'
```

带 `artifact:` 字段说明映射确实生效了，只是换了一种失败形态。核实结论：

- `repo1.maven.org` 与 `repo.maven.apache.org` 上 `compose-compiler-gradle-plugin-2.5.0` 的 `.jar` / `.module` / `.pom` **全部齐全**，坐标没错
- 0.2.24 的 `settings.gradle.kts` 与 0.2.16~0.2.23 **完全相同**，而那些轮次都编译成功

所以是 CI 侧仓库/CDN 的临时同步或 negative cache，不是配置错误。改法：

- **撤销** compose 的 `useModule` 映射，回到长期验证过的标准 marker 解析；AGP 的映射保留
- `pluginManagement.repositories` 保留 `repo1.maven.org` 直连 + 新增 `repo.maven.apache.org` 官方备用节点，再依次 `mavenCentral()` / `google()` / `dl.google` / Plugin Portal
- workflow 的解析失败重试从「1 次」改成 **最多 4 次尝试**，每轮间隔 30s 且都跑 `--refresh-dependencies` 清 negative cache；真编译错误立即失败不重试

版本仍 `0.2.25`（versionCode 27），签名不变可覆盖安装。

---

## 0.2.24：下拉刷新加载动画换成 InstallerX 同款

停用模糊后 App 不再崩溃，据此确认闪退来自模糊生效链路；本版维持停用状态，不自行恢复或删除相关依赖/面板。

从用户提供的 `InstallerX-Revived-main` 源码里定位到**解析软件包**阶段的加载动画：

| 位置 | 内容 |
|---|---|
| `MiuixInstallerPage.kt` | `InstallerStage.Resolving` / `Analysing` → `LoadingContent(statusText = ...)` |
| `sheetcontent/LoadingContent.kt` | `InfiniteProgressIndicator()` + 状态文字 |
| `sheetcontent/InstallPreparingContent.kt` | `InfiniteProgressIndicator()` |
| `widgets/MiuixBlockingLoadingDialog.kt` | `InfiniteProgressIndicator()` |

即 Miuix 官方 `top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator`——**圆环 + 一个绕圈小点（orbiting dot）+ 无限旋转**。这正是之前 HyperCeiler「作用域」截图想要的澎湃 OS 形态，前几版用 Canvas 自绘细环 / 圆心点 / 渐变亮弧近似都不对。

`MiuixLoadingRing.kt` 改为对该官方组件的薄封装，函数名与签名不变，首页下拉刷新调用点不用动：

- `progress` 用 `graphicsLayer` 控制透明度 + 轻微缩放做跟手显现，不再自绘弧长
- `refreshing` 时全显并持续旋转
- 颜色取 `MiuixTheme.colorScheme.primary`，跟随主题 / 莫奈 / 预设色
- 与上游一致只传 `color`，不引用较新版本才有的 `size` / `strokeWidth` / `orbitingDotSize`，避免 `0.9.5-rc04` 上出现 `Unresolved reference`

版本 `0.2.24`（versionCode 26），签名不变可覆盖安装。

---

## 0.2.23 诊断版：撤销自愈 + 停用模糊生效

用户确认此前贴出的 `ViewTreeLifecycleOwner not found` 崩溃栈是**旧日志**，本次崩溃未正确产生日志，因此基于该日志加的东西先撤销：

- 撤销 `MainActivity` 里 0.2.22 加的「崩溃自愈」（异常时自动把 `blur_effect` 置 false）；0.2.13 的崩溃日志落盘功能保留
- 临时停用模糊生效链路：`App.kt` 的 `rememberBlurBackdrop(false)` 恒返回 `null`，运行时完全不接触任何 blur API，顶栏/底栏自动回到不透明 surface

**刻意保留、用于隔离变量**：`miuix-blur-android` 依赖、主题设置面板及「启用模糊」开关项、`ui/Backdrop.kt` 工具文件。恢复只需把 `false` 改回 `Prefs.blurEffectState.value` 一行。

版本 `0.2.23`（versionCode 25），签名不变可覆盖安装。

---

## 0.2.22 修订：照搬 InstallerX 主题面板 + 三个实测问题

用户提供 `InstallerX-Revived-main` 源码包后，逐字逐组件对齐了其
`ui/page/miuix/settings/preferred/theme/MiuixThemeSettingsPage.kt`。

### 主题设置面板

名称与描述取自 `values-zh-rCN/strings.xml`，组件类型与上游一致：

| 分组 | 设置项 | 组件 |
|---|---|---|
| 主题风格 | 启用悬浮底栏 | `BasicComponent` + `Switch` |
| Miuix | 主题模式 | `WindowSpinnerPreference` |
| Miuix | AMOLED 纯黑背景 / 启用模糊 / 自定义颜色 | `BasicComponent` + `Switch` |
| Miuix | 动态颜色 / 调色板样式 / 颜色规格 | 同上（条件展开） |
| 主题颜色 | 8 色色板网格 | `Card` + `BoxWithConstraints` |

按既有约定排除：UI 引擎、Miuix UI 版本、多彩对话框、预测性返回动画、为安装应用获取系统图标、多彩实时活动进度。

### 三个实测问题

**① 打开模糊闪退且无法再次启动**
根因：0.2.21 直接 `rememberLayerBackdrop()` 不带 `onDraw`。Miuix 官方 blur 文档写明 `layerBackdrop` 只捕获自身绘制内容、不含父级背景，内容存在透明区域时模糊颜色会扩散到透明像素。照搬 `InstallerX-Revived` 的 `ui/theme/Backdrop.kt`：

```kotlin
rememberLayerBackdrop {
    drawRect(surfaceColor)   // 先铺不透明底色
    drawContent()
}
```

`textureBlur` 同时带 `BlurColors(blendColors = [surface.copy(alpha = 0.8f)])`。`backdrop` 为 null 时整条链路完全不接触 blur API。

另加崩溃自愈：`MainActivity` 的未捕获异常处理器在写崩溃日志的同时把 `blur_effect` 置 false，保证个别机型万一再崩，下次仍能启动并查看「更多 → 使用说明 → 最近一次崩溃日志」。

**② 背景仍未莫奈取色**
0.2.21 把 `keyColor = null` 交给库自己读壁纸，rc04 这条路径没有生成整套 Monet 配色。照搬 `InstallerMiuixTheme`：

```kotlin
val keyColor = if (dynamicColor && SDK >= S)
    colorResource(android.R.color.system_accent1_500) else seed
ThemeController(colorSchemeMode = Monet*, keyColor = keyColor,
                paletteStyle = ..., colorSpec = ..., isDark = isDark)
```

显式种子 + `isDark` 一起传，官方 `currentColors()` 生成整套配色，`background` / `surface` 跟着变。

**③ 调整预设颜色没有反应**
0.2.21 在动态取色开启时直接禁用主题色行且 seed 为 null。照搬上游两级模型：「自定义颜色」为总开关，「动态颜色」（壁纸）为其下开关。动态颜色关掉时 `keyColor = 预设种子色`，点色板立即重建 controller；动态颜色开启时色板按上游条件 `(!useDynamicColor || SDK < S)` 隐藏。

顺带把纯黑背景改成 `colors.copy(surface = Color.Black)`，只覆盖 surface、不再整块绕过 controller，动态色其余角色保留。

版本 `0.2.22`（versionCode 24）。0.2.19 的 48dp 收起按钮 / 重载菜单 / 三个 Tab 图标、0.2.14 的 root owner 注入与崩溃日志全部保留；按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.21 修订：官方 ThemeController / 顶栏底栏模糊 / 四项补齐

### 先说清楚本版没做什么

- **「完全照搬 InstallerX 主题设置面板」暂缓**：GitHub API / raw / jsdelivr 源码在当前环境都被挡，逐项中文名称与描述原文拿不到；按确认的口径，本版只做**简易可用**的设置面板，下次再逐字逐组件对齐
- **「MIUIX UI版本」不实现**（按「实现困难可先不考虑」）
- **隐藏桌面图标整体移除**：`AppIcon.kt`、`SecretCodeReceiver.kt`、`.Launcher` activity-alias、拨号代码接收器全删，LAUNCHER 还原回 `MainActivity`

### 主题内核切到官方 ThemeController

```kotlin
val controller = remember(schemeMode, seed, palette, spec) {
    ThemeController(
        colorSchemeMode = schemeMode,   // System / Light / Dark / Monet*
        keyColor = seed,                // null = 系统壁纸色
        paletteStyle = ThemeSpec.paletteOf(palette),
        colorSpec = ThemeSpec.specOf(spec),
    )
}
MiuixTheme(controller = controller) { ... }
```

Monet 模式下官方 `currentColors()` 生成整套配色，**background / surface 一起变** —— 这就是「莫奈取色缺少主界面背景颜色改变」的正解，之前手工 `lightColorScheme(primary=...)` 只能换主色。

`ThemeController` 属性是 `val`，所以状态变化用 `remember(key...)` 重建控制器。

### 新增三项

| 设置项 | 实现 |
|---|---|
| 纯黑背景 | 深色态走 `MiuixTheme(colors = darkColorScheme(surface/background = Black))` 绕过 controller；**优先于**莫奈背景色，设置页描述里写明 |
| 调色板样式 | 10 个 `ThemePaletteStyle` 枚举（TonalSpot / Neutral / Vibrant / Expressive / Rainbow / FruitSalad / Monochrome / Fidelity / Content / Cmf） |
| 颜色规格 | `ThemeColorSpec.Spec2021` / `Spec2025`（2025 仅部分调色板支持，官方自动降级） |

### 模糊效果改成顶栏 / 底栏模糊

接入官方 `miuix-blur`：

```kotlin
val backdrop = rememberLayerBackdrop()
Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) { /* 内容 = 采样源 */ }
TopAppBar(modifier = Modifier.then(barBlur), color = Color.Transparent, ...)
NavigationBar(modifier = Modifier.then(barBlur), color = Color.Transparent, ...)
FloatingNavigationBar(color = Color.Transparent, ...)
```

其中 `barBlur = Modifier.textureBlur(backdrop, RectangleShape, blurRadius = 20f)`，悬浮底栏用 `RoundedCornerShape(28.dp)` 只模糊圆角栏体。**主界面背景不再加任何模糊层**。

Android 端 `miuix-blur` 硬下限 API 33（依赖 RuntimeShader），用 `Build.VERSION.SDK_INT >= 33` 门控（与官方 `isRuntimeShaderSupported()` 在 Android 上的判定一致），低版本自动回退成不透明栏配色、开关仍可点但不闪退。

### 编译修复（首轮 CI 失败）

| 报错 | 修法 |
|---|---|
| `Unresolved reference 'RectangleShape'` | import 从 `androidx.compose.foundation.shape` 改到正确包 `androidx.compose.ui.graphics` |
| `Dialogs.kt` 673~675 语法错 | 说明文字里的真实换行改成 `\n` 转义，避免 Kotlin 字符串跨行 |
| Manifest merger：blur 要求 minSdk 33 | 按 AGP 日志的 suggestion 加 `<uses-sdk tools:overrideLibrary="top.yukonga.miuix.kmp.blur" />` 与 `xmlns:tools`，**minSdk 仍为 26**；运行时由 `SDK_INT >= 33` 门控，低版本完全不接触 blur API |

版本仍 `0.2.21`（versionCode 23），签名不变。

### 依赖变化

新增两个官方模块，版本沿用 `0.9.5-rc04`，与现有 miuix 模块一致：

```
top.yukonga.miuix.kmp:miuix-preference-android:0.9.5-rc04
top.yukonga.miuix.kmp:miuix-blur-android:0.9.5-rc04
```

`miuix-preference` 本版先预置（供下次照搬设置面板用），面板仍用现有 Card + SwitchRow + WindowListPopup 组合；AGP / Kotlin / Compose BOM 都没动。

版本 `0.2.21`（versionCode 23）。0.2.19 的 48dp 收起按钮 / 重载菜单 / 三个 Tab 图标、0.2.14 的 root owner 注入与崩溃日志全部保留；按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.20 修订：按 InstallerX-Revived 重构整个主题设置

参考 [InstallerX-Revived 应用设置文档](https://wxxsfxyzm.github.io/InstallerX-Revived-Website/zh/guide/app-settings.html) 的「主题」章节，把原来只有「主题模式 + 悬浮 Tab 栏」两行的页面重构成完整分组设置页。

### 页面结构

| 分组 | 设置项 |
|---|---|
| 外观模式 | 主题模式（跟随系统 / 浅色 / 深色，锚定下拉）、动态取色 |
| 主题颜色 | 主题色（8 色预设色板，当前色圆点 + ✓） |
| 界面效果 | 模糊效果、悬浮底栏 |
| 桌面图标 | 隐藏桌面图标（二次确认 + 拨号代码恢复） |

### 明确排除的四项

页面上**完全不出现**：`UI 引擎`、`多彩对话框`、`预测性返回动画`、`为安装应用获取系统图标`。

预测性返回功能**仍存在且保持开启**：`AndroidManifest.xml` 的 `android:enableOnBackInvokedCallback="true"` 与 Miuix `NavDisplay` 自带的返回回调都没动，只是不提供关闭 / 切换开关。

另外 InstallerX 的「多彩实时活动进度」绑定安装进度通知，本 App 没有安装流程，同样不搬。

### 实现要点

**主色真实生效**：不用 `ThemeController` / `ColorSchemeMode`（项目锁在 miuix 0.9.5-rc04，避免新 API 解析风险），而是用官方 `lightColorScheme(primary = ...)` / `darkColorScheme(primary = ...)` 命名参数注入 accent：

```kotlin
val accent = if (dynamicColor) ThemeSpec.systemAccent(ctx) else ThemeSpec.colorOf(themeColor)
val colors = if (dark) darkColorScheme(primary = accent, ...) else lightColorScheme(primary = accent, ...)
MiuixTheme(colors = colors) { ... }
```

动态取色在 Android 12+ 读 `android.R.color.system_accent1_500`（与 Material You 同源），低版本回退默认蓝；手动主题色 8 个预设写在 `ui/ThemeSpec.kt`。Miuix 的 Switch、Checkbox、按钮、选中态全部跟着换色。

**模糊效果**：主色径向渐变经 `Modifier.blur(32.dp)` 铺在 `HorizontalPager` 底层，卡片 / 顶栏 / 底栏仍是官方组件。

**隐藏桌面图标**：Manifest 里 LAUNCHER intent-filter 从 `MainActivity` 移到 `.Launcher` activity-alias，隐藏时只 `setComponentEnabledSetting` 禁用别名；`SecretCodeReceiver` 监听 `android_secret_code://46789`，拨号盘输入 `*#*#46789#*#*` 即恢复图标并拉起主界面（与 InstallerX 同款）。开启前有 Miuix 居中二次确认。

**状态同步**：`Prefs` 新增 `themeModeState` / `dynamicColorState` / `themeColorState` / `blurEffectState` 四个全局 Compose 状态，setter 双写，`RimuApp` 直接订阅——设置页一改 `RimuTheme` 立即重组，不再走 `onThemeChange` 中转。

版本 `0.2.20`（versionCode 22）。0.2.19 的 48dp 收起按钮 / 重载菜单 / 三个 Tab 图标，以及 0.2.14 的 root owner 注入与崩溃日志全部保留；按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.19 修订：收起按钮缩小 / 重载菜单 / Tab 图标

### 1 收起按钮 56 → 48×48dp

`CollapsedMapFab` 的 `minWidth / minHeight` 56 → **48dp**，`RoundedCornerShape(28.dp)` → `24.dp`（仍是正圆），MapAlbum 图标 26 → 22dp。`FloatingMap` 的收起态窗口与容器 LayoutParams 同步 48×48dp，纯 View 降级圆角 28 → 24dp。

### 2 菜单新增「重载」

`MapWebView.reload(container, url)`：**销毁旧 WebView 实例 → 重新 `get()` 创建 → `loadUrl(URL)` → 挂回同一个 host**。刻意不用 `WebView.reload()`，那只是刷新当前页，JS 状态与地图标记不会重置。窗口尺寸、位置、缓存数据目录都不变，相当于重新打开一次空荧酒馆。

### 3 菜单排序

固定为：

```
收起 → 全屏 → 重载 → 关闭 → 调整大小 → 恢复默认大小 → 浏览器打开
```

`listOf<Pair<String, () -> Unit>>` 的声明顺序即渲染顺序，直接调整即可，其余组件不动。

### 4 底部 Tab 栏组件复核结论

**已是 Miuix 官方组件，无需修改**：

| 模式 | 组件 |
|---|---|
| 通栏 | `top.yukonga.miuix.kmp.basic.NavigationBar` + `NavigationBarItem` |
| 悬浮 | `top.yukonga.miuix.kmp.basic.FloatingNavigationBar` + `FloatingNavigationBarItem` |

全库无 `androidx.compose.material3.*` 导航栏 import；悬浮模式刻意不传 `Scaffold.bottomBar`（0.2.9 起），官方悬浮栏叠加在 content 上，避免槽位绘制的背景条。

### 5~7 三个 Tab 图标

```kotlin
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Item
import top.yukonga.miuix.kmp.icon.symbol.AppSettings

"首页" to MiuixIcons.Symbol.HomeScreen.toImageVector(),
"工具" to MiuixIcons.Symbol.Item.toImageVector(),
"更多" to MiuixIcons.Symbol.AppSettings.toImageVector(),
```

原来的 `VerticalSplit` / `Contacts` import 已删；`Settings` import 保留，用于首页顶栏的「板块排序」按钮（不是 Tab 图标）。

版本 `0.2.19`（versionCode 21）。0.2.18 的 ZoomOut / MapAlbum、0.2.17 的 30dp 顶栏与 Capsulyric 式避让、0.2.14 的 root owner 注入与崩溃日志全部保留；按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.18 修订：ZoomOut 收起 / MapAlbum 圆形展开按钮

### 1 收起按钮换 ZoomOut

`MapComposeBar.kt` 里把顶栏左侧 `SmallWindowFold` 换成 Miuix 图标库 **`ZoomOut`**：

```kotlin
import top.yukonga.miuix.kmp.icon.symbol.ZoomOut
...
imageVector = MiuixIcons.Symbol.ZoomOut.toImageVector()
```

`IconButton` 容器 28dp / 图标 18dp 都不变，两端放行区仍是 34dp。纯 View 降级路径用 `⊖`（圆圈减号）近似，正常路径一定是官方图标。

### 2 展开地图按钮换成圆形 Miuix FAB

收起态原来的 `‹ 展开地图` 文字胶囊（108×40dp）改成 **Miuix 官方 `FloatingActionButton`** 圆形悬浮按钮（56×56dp、`RoundedCornerShape(28.dp)`），图标用 **`MapAlbum`**：

```kotlin
import top.yukonga.miuix.kmp.icon.symbol.MapAlbum
...
FloatingActionButton(onClick = { }, ...) {
    Icon(imageVector = MiuixIcons.Symbol.MapAlbum.toImageVector(), ...)
}
```

实现要点：

- 和顶栏一样用 `ComposeView(activity)` + 三个 owner setter + `DisposeOnDetachedFromWindow`，窗口 root 的 owner 注入（0.2.14）继续复用
- 外层 `FrameLayout` 容器 `onInterceptTouchEvent = true` 拦截全部触摸，交给原有 `OnTouchListener` 统一区分「拖动移窗 / 轻点展开」——否则 FAB 自身的 clickable 会吃掉事件，拖不动也展不开
- 拿不到 Activity 或 Compose 构造失败 → 降级成圆形主色底 + `◎` 的纯 View 按钮，绝不闪退
- 收起时窗口改成 **56×56dp**、根背景设透明、阴影归零；展开时恢复白底与 4dp 阴影。否则 0.2.16 取消圆角后的方角白底会从圆形按钮后面露出来
- `close()` 里同步 `disposeComposition()` 释放收起按钮的组合

版本 `0.2.18`（versionCode 20）。0.2.17 的 30dp 顶栏 / 两端放行 / 去蓝底 / Capsulyric 式避让，以及 0.2.14 的 root owner 注入与崩溃日志全部保留；按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.17 修订：顶栏加高 / 关闭按钮 / 桌面歌词式避让

### 1 拖动条增加 10dp

`barH` 由 20dp 回到 **30dp**，收起按钮恢复 28dp 容器 / 18dp 图标，两端放行区回到 34dp。中间 40×4dp 圆角横条不变，在 30dp 栏里居中。

### 2 右上角关闭按钮

与左侧「收起」**完全同款** `IconButton`（28dp 容器 / 18dp 图标），点击等价于菜单里的「关闭」：`close(keepWeb = false)`，销毁 WebView 实例但保留应用数据缓存。

图标用 `androidx.compose.ui.graphics.vector.ImageVector.Builder` 画一个极简「✕」（圆头描边 2dp），而不是去猜 `miuix-icons-symbol` 里未逐一验证过的关闭图标常量名——这样不会再出现 `Unresolved reference` 类型的来回编译失败，视觉上仍是 Miuix 单色描边风格。

配套改了手势分发：`BarRoot.onInterceptTouchEvent` 从「左侧 34dp 放行」改成 **两端各 34dp 放行、只有中间拦截**，否则右上角按钮的点击会被父 View 的拖动手势吃掉。Compose 与纯 View 降级两条路径同步。

### 3 全屏按钮去蓝底

`miuixChip(label, primary = label == "全屏")` 改为 `miuixChip(label)`，所有菜单项统一为半透明蓝字 chip，不再有单独的蓝色实心项。

### 4 移除兼容模式，改参考 Capsulyric 桌面歌词

0.2.15 的 `TYPE_APPLICATION_PANEL` 兼容模式（开关「不遮挡通知 / 系统小窗」）**整段删除**：`Prefs.mapAvoidOverlay`、双层级参数、panel 失败回退、菜单切换项全部移除，恢复单一 `TYPE_APPLICATION_OVERLAY`。它要求 App 保持前台、退后台窗口就消失，体验太差。

替代做法参考 [Capsulyric](https://github.com/FrancoGiudans/Capsulyric) 的**桌面歌词悬浮窗**——那是一个透明小窗，支持自定义尺寸、色彩、透明度与位置，靠「不抢焦点 + 不吞触摸 + 避开系统栏」做到不遮挡关键操作：

| 手段 | 本版 |
|---|---|
| 窗口类型 | `TYPE_APPLICATION_OVERLAY`（桌面可见） |
| 不抢焦点 / 触摸透传 | `FLAG_NOT_FOCUSABLE \| FLAG_NOT_TOUCH_MODAL` |
| 避开刘海 | `LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER` |
| 系统栏 / 挖孔 insets | API 30 公开 `setFitInsetsTypes(systemBars \| displayCutout)` + `setFitInsetsSides(四边)` |
| 减少视觉遮挡 | 阴影 12dp → 4dp、`dimAmount = 0`、顶栏半透明深色带 |
| 拖动自由度 | 不恢复 `clampPos`，自由拖动保留 |

insets 用的是**系统窗口策略**，不是 App 里手写的坐标 clamp，所以与 0.2.15 定下的「拖动位置不设限」不冲突；用的是公开 setter 而非可能带 `@hide` 的字段。

> **如实说明层级限制**：Capsulyric 的 Live Update / 小米超级岛是**把内容交给系统 UI 渲染**，需要 Android 16+ 或 HyperOS 3.0+、以及 Root / Shizuku 环境，没办法承载一个网页。而 `TYPE_APPLICATION_OVERLAY` 是 2038 层，永远高于 `TYPE_TOAST`(2005)——Android 没有「低于 toast、又能脱离 Activity 在桌面显示」的公开窗口类型。所以本版是把**遮挡感与交互拦截降到最低**（透明装饰、小阴影、避开系统栏、触摸透传），不可能让网页浮窗真的排到系统 toast 下面。

版本 `0.2.17`（versionCode 19）。0.2.16 的方角、0.2.14 的 root owner 注入与崩溃日志、全屏/小窗 WebView 复用全部保留；按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.16 编译修复：AGP plugin marker 解析不到

### 现象

```
Plugin [id: 'com.android.application', version: '9.2.1', apply: false]
was not found in any of the following sources:
  could not resolve plugin artifact
  'com.android.application:com.android.application.gradle.plugin:9.2.1'
  Searched in: MavenRepo / Google / Gradle Central Plugin Repository
```

与之前 `org.jetbrains.kotlin.plugin.compose:2.5.0` 那次是同一类问题：**`*.gradle.plugin` marker 在 CI 仓库同步滞后**。AGP 9.2.1 本身没变，0.2.13~0.2.16 多轮编译都成功过，说明实现 artifact 一直可拉。

### 修法

`settings.gradle.kts` 的 `pluginManagement` 里加 `resolutionStrategy.eachPlugin`，把 `com.android.application` **直接映射到实现 artifact**：

```kotlin
resolutionStrategy {
    eachPlugin {
        if (requested.id.id == "com.android.application") {
            val ver = requested.version ?: "9.2.1"
            useModule("com.android.tools.build:gradle:$ver")
        }
    }
}
repositories {
    google()                                                  // 提前到第一位
    maven { url = uri("https://dl.google.com/dl/android/maven2") }  // 直连兜底
    mavenCentral()
    gradlePluginPortal()
}
```

- 只映射 AGP 一个：**`kotlin.compose` 维持标准解析**（0.2.10 回归的标准配置已稳定；之前试过把它映射到 `compose-compiler-gradle-plugin` 反而找不到）
- `google()` 提到第一位，`dl.google.com/dl/android/maven2` 直连兜底，实现 artifact 就在这
- workflow 里已有的 `--refresh-dependencies` 条件重试继续保留作第二层保险
- 不动版本号、不动 catalog、不动 `build.gradle.kts` 的 plugins 块

> 日志末尾 `Get more help at https://help.gradle.org` 指向的是 Gradle 官网**通用帮助首页**：Build Scan、`--stacktrace`、`--info`、升级 Gradle 9.9.3、兼容性矩阵、Develocity 产品页,都是通用排错入口，**不是针对本次错误的诊断**。不用升级 Gradle、不用 `--scan`、不用改 AGP / Kotlin 版本。真正的信息在 `What went wrong` 那几行。

版本保持 `0.2.16`（versionCode 18），签名不变，可直接覆盖安装。

---

## 0.2.16 修订：顶栏减高 / 取消窗口圆角

### 1 拖动栏减小 10dp

`barH` 由 `30 * density` 改为 `20 * density`。顶栏内组件同步缩小，避免溢出裁切：

| 项 | 原 | 现 |
|---|---|---|
| 收起 IconButton 容器 | 28dp | 18dp |
| 收起图标 | 18dp | 13dp |
| 右侧等宽占位 | 28dp | 18dp |
| 左侧触摸放行区 | 34dp | 22dp |
| 居中拖动横条 | 40×4dp | 不变 |

`webHost` 与弹出菜单的 `topMargin = barH` 自动跟随，无需单独改。Compose 顶栏与纯 View 降级顶栏两条路径都改了。

### 2 圆角处的黑色半透明直角

根因不是顶栏自己有圆角，而是**两层形状不一致**：

- 窗口 `root` 背景是 `#F2FFFFFF` + `cornerRadius = 18dp`（圆角）
- 顶栏深色带 `BarRoot` 是 `#991C1F26` 的**方形**，`MATCH_PARENT` 宽铺在顶部

于是深色带的两个方角凸出在 root 圆角轮廓之外，看起来就是顶部两角那块黑色半透明直角。

按用户给的「取消圆角设计」选项，把窗口 root 的 `cornerRadius` 设为 `0f`，两层统一方角完全贴合，直角凸出消失。菜单、贴边把手、尺寸把手是独立的圆角浮层，保持原样不受影响。

> 另一种做法是给深色带也做顶部圆角，但顶栏只有 20dp 高、圆角半径 18dp，会变成胶囊状，观感更差，所以选了取消圆角。

版本 `0.2.16`（versionCode 18）。0.2.15 的自由拖动 / 双层级避让 / 小米小窗横条，以及 0.2.14 的 root owner 注入与崩溃日志全部保留；按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.15 修订：悬浮窗拖动 / 层级 / 小窗拖动柄

用户真机截图反馈三点，逐条处理如下。

### 1 去除拖动位置限制

0.2.11 起 `moveBy` / 收起 / 展开 / 贴边把手 / 尺寸把手 / 恢复默认大小共 6 处都调了 `clampPos(p)`，把窗口夹在「状态栏以下、导航栏以上、屏幕以内」。本版**整段删除 `clampPos`**，拖动位置完全不设限；尺寸调整仍保留自己的 min/max，避免把窗口缩得不可用。

### 2 遮挡系统小窗 / toast —— 层级真相与兼容模式

这不是 flag 能解决的：`TYPE_APPLICATION_OVERLAY` 是 **2038 层**，高于 `TYPE_TOAST`(2005) 和系统自由小窗，所以应用级跨应用浮层**必然**盖住它们。Android 没有「低于 toast、又能在桌面脱离 Activity 显示」的公开窗口类型。

本版给出可选解法：菜单新增 **「不遮挡通知 / 系统小窗」**，切换后窗口改用 `TYPE_APPLICATION_PANEL`（1000 系列，应用窗口层）+ `activity.window.decorView.windowToken`：

- 层级低于 toast 与系统小窗装饰，不再压住它们
- `FLAG_NOT_FOCUSABLE + FLAG_NOT_TOUCH_MODAL` 保留，窗口外触摸透传，视觉即便重叠也不抢交互
- 切换走 `close(keepWeb = true) → show(ctx, url)`，`MapWebView` 单例复用，**网页不重载**
- 系统若拒绝 panel（token 失效 / 厂商限制），`addView` 抛异常时自动清掉 `token`、改回 overlay 重试，**绝不闪退**

> **代价**：应用窗口层依附 Activity，App 完全退到后台（桌面且无小窗）时窗口随 Activity 隐藏。所以**默认仍是 overlay**（保证桌面悬浮可用），需要避让时手动切一次。两者不可兼得，这是窗口层级的硬约束，不是本 App 的实现缺陷。

### 3 拖动柄改成小米自由小窗样式

0.2.12 做的是「左侧收起图标 + 铺满中间的三线列表手柄图标」，和 HyperOS 自由小窗完全不同。本版改成：

- 顶栏整体 **半透明深色带**（`#991C1F26`），不再露出 root 的白底
- 中间 **40×4dp 圆角短横条**（白色 55% 透明度）—— 小米小窗那条 grabber
- 轻点横条弹菜单、拖动横条移动窗口（沿用已有 BarRoot 手势）
- 左侧 `SmallWindowFold` 收起图标改白色，右侧等宽占位保持居中
- **Compose 顶栏与纯 View 降级顶栏两条路径同步**，不会再出现两种长相

版本 `0.2.15`（versionCode 17）。0.2.14 的窗口 root owner 注入、崩溃日志落盘、全屏/小窗 WebView 复用全部保留；按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.14 修订：彻底修复「打开空荧酒馆直接闪退」

### 真因（由崩溃日志截图确认）

用户从「更多 → 使用说明 → 最近一次崩溃日志」拿到的栈：

```
java.lang.IllegalStateException: ViewTreeLifecycleOwner not found
from android.widget.FrameLayout{c823650 VE.......... 0,0-0,0}
  at WindowRecomposer_androidKt.createLifecycleAwareWindowRecomposer
  at AbstractComposeView.resolveParentCompositionContext
  at AbstractComposeView.onAttachedToWindow
  at ViewRootImpl.performTraversals
```

0.2.13 只给 **`ComposeView` 自己** 注入了 Activity 的三个 owner。但 Compose 的设计是：**一个窗口共享一个 `WindowRecomposer`，绑在窗口最顶层 root View 上**。`onAttachedToWindow` 时它从 `findRootView()`（即 `WindowManager.addView` 的那个 FrameLayout，`0,0-0,0` 表示尚未测量）向上找 `ViewTreeLifecycleOwner` —— 那个 root 上没设，于是抛异常。

且异常发生在 `ViewRootImpl.performTraversals` 的 attach 遍历里，属于主线程异步阶段，`show()` 的 `try/catch` 与 `runCatching` **都兜不住**，所以必然闪退。

### 修法

1. `FloatingMapBar.injectWindowOwners(ctx, windowRoot)`：在 `manager.addView(root, lp)` **之前**把 Activity 级 `LifecycleOwner / ViewModelStoreOwner / SavedStateRegistryOwner` 注入到窗口根 FrameLayout。
2. `FloatingMapBar` init 里再给 `BarRoot`、原有给 `ComposeView` 各注入一份 —— **三层双保险**。
3. 三个 setter 全部落在 `runCatching` 内，任一抛异常即返回 false；结果直接作为 `ownersReady` 传给 `FloatingMapBar.create(...)`。
4. `ownersReady=false` → **强制走纯 View 顶栏，根本不创建 ComposeView**，杜绝 attach 期闪退。

### 编译修复：`findViewTreeLifecycleOwner` 不可解析

首版曾写：

```kotlin
val ownersReady = injectWindowOwners(ctx, root!!) &&
        androidx.lifecycle.findViewTreeLifecycleOwner(root!!) != null
```

报 `Unresolved reference 'findViewTreeLifecycleOwner'`。当前 lifecycle 版本里 `setViewTreeLifecycleOwner` 等 **setter 扩展**可解析（0.2.13 已编译验证），但对应的 `findViewTreeLifecycleOwner` getter 不是同一暴露路径上的顶层符号，全限定也找不到。

由于 setter 与 getter 操作的是**同一个 ViewTree tag**（`setTag(R.id.view_tree_lifecycle_owner, owner)`），三个 setter 在 `runCatching` 内全部成功就等价于注入完成，回读本就是多余的第三层确认。现直接：

```kotlin
val ownersReady = FloatingMapBar.injectWindowOwners(ctx, root!!)
```

不引入任何新符号、新依赖。
5. 0.2.13 的「解包 ComponentActivity / DisposeOnDetachedFromWindow / 纯 View 降级 / 崩溃栈落盘」全部保留。

> 日志末尾 `Get more help at https://help.gradle.org` 是 Gradle 官网通用帮助首页，与错误无关；本次也没有新增任何依赖或 import，不会引入新的解析问题。

版本 `0.2.14`（versionCode 16）。0.2.12 三项功能、0.2.13 诊断能力全部保留；按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.13 修订：修复「打开空荧酒馆直接闪退」

### 根因

0.2.12 给悬浮窗顶栏引入 `ComposeView` 时，把 `FloatingMap.show(ctx)` 里的 ctx（**本来就是 MainActivity**）强行降级成了 `ctx.applicationContext`，还自建了 `LifecycleRegistry` + `SavedStateRegistryController` + `ViewModelStore` 来给它注入 owner。

`ComposeView` 的官方要求很明确：宿主视图树必须传播 **Activity 级**的 `LifecycleOwner / ViewModelStoreOwner / SavedStateRegistryOwner`，且官方文档明确警告不要用 applicationContext 创建 `ComposeView`。在 `TYPE_APPLICATION_OVERLAY` 这种独立窗口里自造的那套 owner 会踩时序/状态检查，composition 一创建就抛异常 → 进程直接闪退。

### 修法

1. `Context.findActivity()` 从 ContextWrapper 链解包出 **`ComponentActivity`**（不是裸 `Activity`）——它同时实现三个 owner 接口。
2. `FloatingMapBar` 改为 `ComposeView(activity)`，直接注入 Activity 自身：
   ```kotlin
   setViewTreeLifecycleOwner(activity)
   setViewTreeViewModelStoreOwner(activity)
   setViewTreeSavedStateRegistryOwner(activity)
   setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
   ```
   删掉整个自建 `MapBarLifecycleOwner`（LifecycleRegistry / SavedStateRegistryController / ViewModelStore）。组合策略跟 View 走而非跟 Activity 走。
3. `FloatingMapBar.create()` 用 `runCatching` 包构造：**拿不到 Activity 或 Compose 顶栏构造失败 → 自动降级纯 View 顶栏**（`⌄` 收起 + `═` 拖动手柄，形态一致），保证永不闪退。
4. `FloatingMap.show()` 整体包 `try/catch`，任何异常只 toast + 清理，不让进程崩。
5. 顶栏之外的普通 View（root / webHost / menu / handle / resize / WebView）仍用 applicationContext，与 0.2.11 已验证可跑的路径一致。

### 残留诊断

`MainActivity` 安装全局 `UncaughtExceptionHandler`，崩溃时把栈写到 `filesDir/last_crash.txt`（chain 回原 handler，不影响系统崩溃行为）。**「更多 → 使用说明 → 最近一次崩溃日志」**可直接查看、截图反馈，并支持一键清空。

### 编译修复：裸 `MATCH_PARENT`

`fallback()` 里返回 `object : FrameLayout(ctx)`，init 中写了 `LayoutParams(MATCH_PARENT, MATCH_PARENT)`。`MATCH_PARENT` 是 **`ViewGroup.LayoutParams` 的 Java 静态常量**，Kotlin 不允许通过 `FrameLayout.LayoutParams` 子类简写访问，必须全限定：

```kotlin
FrameLayout.LayoutParams(
    FrameLayout.LayoutParams.MATCH_PARENT,
    FrameLayout.LayoutParams.MATCH_PARENT,
)
```

全局校验脚本已新增「剥注释后扫描裸 `MATCH_PARENT` / `WRAP_CONTENT`」一条，全库为 0。

> 日志末尾 `Get more help at https://help.gradle.org` 指向的是 Gradle 官网**通用帮助首页**（列着 Build Scan、升级 Gradle 9 之类），与本次错误无关，不需要升级 Gradle、也不需要加 `--scan`。

版本 `0.2.13`（versionCode 15）。0.2.12 的三项功能（全屏小窗复用 WebView 不重载 / Miuix 顶栏 30dp 无文案 / SmallWindow 图标）全部保留；按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.12 修订

### 1. 全屏 ↔ 小窗不重载页面

之前悬浮窗「全屏」是 `MapBridge.request(url)` → `close()` 销毁 WebView → `FullMapScreen` 重新 `new WebView().loadUrl(url)`；「回小窗」反过来又新建一次。两次都重载。

本版新增 `util/MapWebView.kt` 单例，持有**唯一 WebView**：

- `get(app, startUrl)`：仅实例为空时创建并 loadUrl
- `attach(container, startUrl)`：从旧 parent 摘下、挂到新 parent；已是同一 parent 时不动
- `detach()`：只摘下，不销毁
- `destroy()`：仅菜单「关闭」调用，缓存 / domStorage 仍在应用数据目录

悬浮窗网页区改成 `webHost: FrameLayout` + `MapWebView.attach()`；`FullMapScreen` 的 `AndroidView` factory/update 也走 `attach()`。两边切换只换 parent，**不重新 loadUrl**，地图标记、滚动位置、登录态全保留。全屏左上「返回」只 detach + pop，WebView 留在 holder，下次点工具图标 `toggle()` 会复用它原样恢复。

### 2. 悬浮窗顶栏改成 Miuix 组件

新增 `util/MapComposeBar.kt`：系统 overlay 只能承载 View，所以顶栏用一个 `ComposeView` 嵌真正的 Miuix 组件（自建 `LifecycleOwner / ViewModelStoreOwner / SavedStateRegistryOwner`）。

- 高度 44dp → **30dp**，删除全部文案
- 左侧 Miuix `IconButton` + `SmallWindowFold` 图标 = 收起（无文字）
- 中间 Miuix `Icon` + `DrawerListHandle` 图标 = 拖动手柄
- 手柄**轻点弹菜单、拖动移动窗口**：View 层 `onInterceptTouchEvent` 只放行左侧 34dp 给收起按钮，其余用 `rawX/rawY` 增量回调 `moveBy()`，避免窗口移动导致 Compose 局部坐标跳变

菜单仍是 0.2.11 的 FrameLayout 叠加浮层，不压缩网页。

### 3. 回小窗图标换成 Miuix SmallWindow

`FullMapScreen` 右上按钮从 `VerticalSplit` 改为 Miuix 图标库 **`SmallWindow`**（`top.yukonga.miuix.kmp.icon.symbol.SmallWindow`，已确认存在于 0.9.5-rc04），即小米「大矩形套小矩形」的小窗符号；组件仍是和左上返回完全相同的 `IconButton`。

### 编译修复：ViewTree*Owner 静态类已被 androidx 移除

独立系统窗口里跑 `ComposeView` 需要手动注入 Lifecycle / ViewModelStore / SavedState 三个 owner。旧写法 `ViewTreeLifecycleOwner.set(view, owner)` 用到的三个静态类在新版 androidx（lifecycle 2.9+ / savedstate 1.3+）中已删除，只剩 Kotlin 扩展函数，报 `Unresolved reference: ViewTreeLifecycleOwner` 等 6 行。

现改为官方推荐写法（`ComposeView` API 文档亦如此要求）：

```kotlin
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

composeView.setViewTreeLifecycleOwner(owner)
composeView.setViewTreeViewModelStoreOwner(owner)
composeView.setViewTreeSavedStateRegistryOwner(owner)
```

> 若某台环境报 `Unresolved reference: setViewTreeViewModelStoreOwner`，把该 import 换成 `androidx.lifecycle.viewmodel.setViewTreeViewModelStoreOwner` 即可（少数 lifecycle 版本把扩展挪到了子包），其余两行不动。

版本 `0.2.12`（versionCode 14）。按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.11 修订

1. **资讯文本对齐**：0.2.10 让缩略图宽度随原图比例变化，标题跟着前后错 1~2 个字。本版缩略图改为**固定 96×56dp 框**，图片用 `ContentScale.Fit` 按各自原图真实比例完整显示（不拉伸、不裁剪，留白由浅色底补），右侧文字永远从同一个 x 开始。封面仍按原图比例呈现，只是不再影响排版。
2. **全屏页右上角「回小窗」**：`FullMapScreen` 用与左上返回完全相同的 Miuix `IconButton`（同 `backgroundColor`），仅 `Icon` 无文本，图标 `VerticalSplit`。记住 WebView 实例，点击时把**当前网页**而非初始 URL 交给 `FloatingMap.show(ctx, url)` 重新拉起小窗，然后 `pop()` 回主界面。
3. **悬浮窗不再遮挡状态栏 / 系统提示 / 歌词**：根因是 `FLAG_LAYOUT_NO_LIMITS` 让窗口越到状态栏与挖孔区。本版去掉该 flag，改用 `FLAG_NOT_FOCUSABLE or FLAG_NOT_TOUCH_MODAL`（窗口外触摸透传下层），手动把 `y` clamp 到 `statusBarPx ~ screenH - height - navBarPx`，并设 `LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER`。初始位置也改到状态栏下方 16dp。
4. **弹出式菜单**：`root` 由 `LinearLayout` 改 `FrameLayout`。菜单变成 `Gravity.TOP|END` 的叠加浮层（深色半透明圆角 + elevation），网页用 `MATCH_PARENT + topMargin=44dp` 占满剩余空间——菜单显示与否都不再压缩网页面积。
5. **调整大小 + 记忆**：菜单新增「调整大小」（唤出右下角 `⌟` 把手，拖动改宽高，松手保存）与「恢复默认大小」。尺寸存 `Prefs.mapWidthDp / mapHeightDp`，`show()` 时只恢复尺寸；**位置每次都从默认点开始，不持久化**。

> 说明：系统级 `TYPE_APPLICATION_OVERLAY` 与音乐歌词窗口属于同一层级，无法保证两者永不相交；但已不再越界到状态栏、也不抢焦点与窗口外触摸。

版本 `0.2.11`（versionCode 13）。按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.10 修订

### 悬浮底栏「仍有背景」的真正根因

前两版都在改 `Scaffold` 的 `bottomBar` 槽，方向错了。真实原因有两个：

1. **`Prefs.floatingTab` 不是 Compose 状态**。它只是个普通 `SharedPreferences` getter/setter，主题设置页的 `Switch` 写入后，主界面不会自动重组 —— 也就是说开了开关，主界面**其实还在显示通栏 `NavigationBar`**，用户看到的「底栏背景」就是这条通栏栏本身。本版把它改成全局 `mutableStateOf` + sp 双写（`Prefs.floatingTabState`），`App.kt` / `ThemeScreen` / 三个主页面统一订阅，切换即时生效。
2. **内容区底部 78dp 整块纯色留白**。悬浮栏不占布局高度，之前给 `HorizontalPager` 加了 `padding(bottom = 78.dp)`，那一整条 `surface` 色块看起来也像底栏。本版去掉，改为只在悬浮模式给三个页面的滚动内容末尾补 88dp spacer —— 内容一直铺到底，胶囊浮在内容之上。

保留 0.2.9 的「悬浮模式完全不传 `bottomBar`」结构作为双保险。

### 资讯缩略图按原图比例

米游社资讯封面**并没有统一比例**：帖子封面常见 `1080×608`（≈1.78:1，接近 16:9），官方公告 / 活动 banner 还有 `2:1`、`1920×1080`、`1:1`，米游社 App 首页三图还会裁成 1:1。所以不写死 16:9。

- `NewsRow` 恢复「左侧缩略图 + 右侧标题 / 日期」列表样式
- `BitmapLoader` 解码时把 `bmp.width / bmp.height` 一并缓存，新增 `peekRatio()` 与 `rememberImageAspectRatio()`
- 缩略图固定 56dp 高、宽度由该图真实比例算出，`ContentScale.Crop` 不留白；极端比例收敛到 `0.8 ~ 2.4` 以免挤掉文字
- 前 8 张封面仍在进首页时一并预取，展开直接命中

版本 `0.2.10`（versionCode 12）。按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.9 修订

1. **悬浮底栏背景（二次修复）**：0.2.8 把 `FloatingNavigationBar` 从 `bottomBar` 槽移到 content 叠加，但 Miuix `Scaffold` **只要声明了 `bottomBar` 槽**，哪怕 lambda 里什么都不画，仍会为该槽绘制一条 surface 背景并占高度。本版把主界面拆成两个 `Scaffold` 调用：`Prefs.floatingTab == true` 时**完全不传 `bottomBar`**，通栏模式才传。二级页面 `SubPage` 本来就不传该参数，已验证可编译。
2. **资讯封面 16:9 + 预取**：`NewsRow` 由「72×56 左缩略图 + 右文字」改为 `fillMaxWidth().aspectRatio(16f/9f)` 横幅，标题与日期移到图下。`BitmapLoader` 新增 `peek()` / `prefetch()` 并改为 `internal`；`HomeScreen` 在 `LaunchedEffect(news)` 里于 IO 线程把前 8 条封面一次性写进同一个 `LruCache`，`RemoteImage` 初始状态直接 `peek` 命中，展开剩下 6 条时不再「先空白再出图」。
3. **加载圈改澎湃 OS 样式**：按用户提供的 HyperCeiler「作用域」页截图，重做成**完整闭合细圆环 + 圆心实心小点 + 环上一段同色高亮短弧匀速旋转**；去掉 0.2.7 的 `sweepGradient` 渐变弧与粗轨道，颜色统一取 `MiuixTheme.colorScheme.onSurface`，深浅色都跟主题。`progress` 仍控制下拉时亮弧长度，`refreshing` 时全速旋转 + 轻微呼吸。

版本 `0.2.9`（versionCode 11）。按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.8 修订 · Miuix 官方组件全量体检

### 体检结论

| 层 | 结论 |
|---|---|
| 主界面 Compose 树 | **0 个** `androidx.compose.material3.*` / `androidx.compose.material.*` import；`Text` / `Card` / `TextButton` / `IconButton` / `Switch` / `Checkbox` / `TextField` / `Scaffold` / `TopAppBar` / `NavigationBar` / `FloatingNavigationBar` / `SmallTitle` / `WindowBottomSheet` / `WindowDialog` / `WindowListPopup` / `ListPopupColumn` 全部来自 `top.yukonga.miuix.kmp` |
| 系统 / 基础层（保留） | `Toast`、`WebView`、`WindowManager`、`Canvas`、`AndroidView`、`HorizontalPager`、`AnimatedVisibility`、`Row/Column/Box/Spacer` —— Miuix 没有对应组件，属系统 API 或 Compose 基础布局/动画 |
| 悬浮窗 | `WindowManager.addView` 只接受 `View`，Miuix 是 Compose KMP 库、无 View 版控件 |

### 本轮修改

1. **启动原神按钮** → Miuix 官方 `FloatingActionButton`（`shape` / `minWidth` / `minHeight` 配成圆角胶囊），替换掉 `Box + shadow + clip + background + clickable` 的自绘胶囊。官方组件自带按下反馈、阴影与 `MiuixTheme.colorScheme.primary` 容器色。
2. **悬浮底栏仍有背景（修复）**：根因是 Miuix `Scaffold` 会为 `bottomBar` 槽绘制一整条 surface 底栏背景；`FloatingNavigationBar` 放在槽里，胶囊背后仍露着那条背景。现在悬浮模式下 `bottomBar` 留空，悬浮栏改为叠加在 `content` 的 `Box` 里（`navigationBarsPadding` + 左右 16dp + 底部 12dp），内容区额外让出 78dp 底部空间。标准通栏模式仍走 `bottomBar` 槽。
3. **排序弹窗 ✕ / ✓ 去掉按钮背景**：由 `TextButton`（带背景与 `ButtonDefaults` 主色）改为 Miuix `Text` + `clickable(indication = null)`，纯文字、无水波纹，与 HyperLyric「双行歌词」图 2 的顶栏一致。
4. **空荧酒馆悬浮窗**：去掉 `android.widget.Button` 系统方块按钮，新增 `miuixChip()` 按 Miuix 主色 / 圆角 / 半透明底 / 按压缩放绘制；`收起` 与四项菜单统一风格，`全屏` 用主色实心。这是唯一保留原生 View 的地方，原因是系统级悬浮窗限制。

版本 `0.2.8`（versionCode 10）。按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.7 修订

1. **养成计算器不再自动选安柏**：`CALCULATOR_WEB` 里的 `aid=10000021` 恰好是安柏的 avatarId，官方计算器把它当预选角色。移除该参数，保留 `bbs_auth_required` / `bbs_presentation_style` 登录态参数。
2. **资讯「更多」不再套娃**：旧版 `mihoyobbs://webview?link=米游社主站` 等于在米游社内置浏览器里再开一个米游社网页。改用原生 `mihoyobbs://home?game_id=2` 直接进原神游戏专栏（含官方资讯区），scheme 失效才回退系统浏览器。
3. **二级页面导航栏沉浸**：根因是 `colors.xml` 把 `windowBackground` 写死成浅色 `#FFF7F8FA`，内容不足一屏时浅色底露在透明手势栏后面。`RimuTheme` 现在在运行时用 `MiuixTheme.colorScheme.surface` 设置 `window.setBackgroundDrawable`，深浅色都跟主题走。
4. **加载圈**：新增 `ui/MiuixLoadingRing.kt`——淡轨道 + `sweepGradient` 渐变弧（圆头笔帽）+ 无限旋转 + 呼吸缩放，下拉时弧长随 progress 增长。参考 HyperCeiler 作用域页面那种 MIUI 加载环，替换掉上一版单色圆弧。
5. **主题设置组件归位**：换成 Miuix 官方 `WindowListPopup` + `ListPopupColumn` 的锚定下拉（InstallerX 图 1 那种「点行 → 从行下方弹出小菜单 + ✓」），不再用居中 `WindowDialog` 列表。
6. **悬浮 Tab 栏**：改用官方 `FloatingNavigationBar` + `FloatingNavigationBarItem`（自带圆角、阴影、窗口 inset），替换上一版「给通栏 NavigationBar 套 Box 圆角」的假悬浮。
7. **排序手感**：`SortSheet.kt` 重写——勾选换 Miuix `Checkbox`（对勾路径动画 + 弹簧 + 自带触感）；**整行可点**切换，不再只能点左侧圆点；拖拽改 `detectDragGesturesAfterLongPress` 长按触发，拖动项 `graphicsLayer` 跟手位移 + 放大 + 阴影，列表实时让位，跨行 `TextHandleMove` 触感；每行用 `key(item.id)` 固定身份，重排不打断手势。

版本 `0.2.7`（versionCode 9）。按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.6 修订

1. **资讯「更多」收进展开菜单**：`更多 ›` 从展开栏外面移到 `AnimatedVisibility` 展开内容的最下端，只有展开后才出现；没有更多资讯时仍保留一个底部小字入口。
2. **提瓦特大地图 / 养成计算器**：米游社正式版与内测版都已下线 `mihoyobbs://map` / `mihoyobbs://calculator`，点击会提示「当前版本不支持该功能」。改为打开官方网页版（互动地图 `webstatic.mihoyo.com/ys/app/interactive-map/`、养成计算器 `act.mihoyo.com/ys/event/calculator/`）：装了米游社优先用它的 webview 容器，否则系统浏览器。
3. **全面屏导航栏沉浸**：按小米澎湃 OS《全面屏手势提示线适配说明》与 Android edge-to-edge 规范，`MainActivity` 关闭 `isNavigationBarContrastEnforced`、导航栏分隔线透明、刘海 `shortEdges`；`styles.xml` 补主题层属性；`Theme.kt` 跟随深浅色控制手势条图标。
4. **首页刷新指示器**：改成 Miuix 主题色的圆形悬浮卡片 + 无限旋转圆弧（转圈动画），下拉跟手位移与阈值触发保留。没有引入 `PullToRefresh` 是因为 `0.9.5-rc04` 是否含该组件无法在本地确认，避免再出 `Unresolved reference`；如确认版本含该组件，替换 `HomeScreen` 里 `MiuixRefreshIndicator` 一处即可。
5. **主题模式下拉 + 悬浮 Tab 栏**：主题设置改成「当前值 + ⌄」的下拉选择器（对齐 InstallerX 图 1），弹出列表带 ✓ 勾选；新增「悬浮 Tab 栏」开关（`Prefs.floatingTab`，默认 false），开启后底部导航变成圆角悬浮胶囊。
6. **排序组件**：新增 `ui/SortSheet.kt`，复刻 HyperLyric「内容布局 → 双行歌词」排序弹窗——顶栏「✕ 标题 ✓」、圆形勾选、右侧 ≡ 拖拽手柄（长按纵向拖动跨行即交换）。常用功能排序放进首页常用功能卡「更多」的下拉栏，上限从 5 扩到 **8**；独立页面（原「首页功能」→ 现「板块排序」）只放板块排序，可勾选显隐 + 拖动顺序。
7. **UID 管理**：用同一套排序组件，`singleSelect` 实现「勾选 = 当前 UID」，≡ 拖动排序，昵称作为副标题显示；`EnkaApi` 查询成功后自动把游戏内昵称写进 `Prefs.uidNames`，页面里也有「同步账号昵称」按钮。
8. **账户页拆分**：`Route.UidManage` / `Route.PassportAccount` 两个独立页面，更多 Tab 的「账户管理」入口按「UID管理」→「通行证账号」顺序排列。
9. **弹窗与按钮**：登录渠道下拉栏和登录页底部都加 `navigationBarsPadding()`，避免与手势条重叠；登录页「重新检测 / 保存并返回」改成靠右的 36dp 紧凑按钮，不再撑满整行。
10. **清除缓存二次确认**：更多 →「清除网络缓存」先弹 Miuix 居中确认对话框，确认才 `Cache.clearAll()`。

版本 `0.2.6`（versionCode 8），`GithubApi.LOCAL_VERSION` 同步。按约定**仍未新增 7.0 及之后角色**。

---

## 0.2.5 修订

1. **设置页按钮统一换成工具页组件**：新增 `ui/SettingAction.kt`，完全复刻「工具」Tab 的工具入口 Card —— `insideMargin = 12.dp` + `PressFeedbackType.Sink` + `showIndication` + `body1` 主文案 + `footnote1` 描述行。替换范围：`MoreScreen` 全部菜单行、`ThemeScreen` 三个模式、`AccountScreen` 三个按钮（添加 UID / 登录 / 添加账号）、`HomeSettingsScreen` 添加功能列表、`DataSourceScreen` 保存 / 恢复默认、`LaunchAppScreen` 选择行与启动验证、`MaterialHistoryScreen` 清空 / 添加模拟记录。原来的「一行文字 + clickable」和扁 `TextButton` 在设置页不再使用。
2. **资讯展开栏与「更多」重排**：`pinned 2 条 → AnimatedVisibility(rest) → 「更多 ›」小字 → 展开/收起栏`。展开内容先渲染，所以展开栏展开后自然随内容落到卡片最下端；「更多 ›」保持原来的小字按钮样式（`footnote1 + sub 色 + clickable`），放在展开内容最下端、收起栏上方。没有更多资讯时「更多」仍保留在底部。
3. **修复下拉刷新不生效**：根因是 `detectVerticalDragGestures`（Main pass）挂在外层 Box，会被子层 `verticalScroll` 先消费掉拖拽，外层永远收不到。改用 `PointerEventPass.Initial` 在 `awaitPointerEventScope` 里**旁听**（完全不 consume），在 `scrollState.value == 0` 且向下拖时累积 `pullPx`，抬手超 90dp 触发 `refreshAll()`。`verticalScroll` / Miuix 越界回弹照常工作，互不抢事件。`refreshing` 用 `rememberUpdatedState` 包一层，避免 pointerInput 闭包捕获旧值。
4. **刷新分工**：`refreshAll()`（下拉，刷资讯+签到+状态）、`refreshNews()`（资讯卡「刷新」，只刷资讯）、`refreshState()`（状态卡「刷新」，只刷树脂/派遣时间戳）三个函数拆开，各自独立 loading 状态（`newsRefreshing` / `stateRefreshing` / `refreshing`），互不干扰。都加 `try/finally` 保证 loading 复位。
5. **登录渠道**：`Route.Login` 改为 `data class Login(val channel)`。点「App 内登录获取 Cookie」先弹 `LoginChannelSheet` —— 用的是 0.2.4 之前清空历史记录那套 `WindowBottomSheet`（底部滑起、标题 + 列表 + 取消），不是居中 `WindowDialog`。两个渠道：**国内 · 米游社通行证** `user.miyoushe.com/#/login`（新增）、**国际服 · 原有入口** `account.mihoyo.com/#/login`（保留不删）。`LoginScreen` 按渠道取 URL、标题显示当前渠道；`COOKIE_URLS` 扩成国内 + 国际两组域的并集，任一渠道都能抓全 Cookie。

版本 `0.2.5`（versionCode 7），`GithubApi.LOCAL_VERSION` 同步。按上轮约定，**仍未新增 7.0 及之后角色**。

---

## 0.2.4 修订

1. **首页下拉刷新**：列表滚到顶部后继续下拉，跟手位移 + 顶部胶囊提示（「下拉刷新 → 松开即可刷新 → 正在刷新…」），松手超过 90dp 触发 `refreshAll()`，一次刷新 **官方资讯 / 签到状态 / 树脂与探索派遣详情**。手势只在 `scrollState.value == 0 && !refreshing` 时接管，列表正常滚动不受影响；资讯卡「刷新」与状态卡「刷新」按钮作为兜底，任何情况下都能一键刷新全部。下拉与按钮共用同一个函数，避免多处逻辑不同步。
2. **实时状态占位卡**：放在语句卡与资讯卡之间，标题「实时状态」+「0.3 占位」标签，列四行：原粹树脂 `— / 200`、恢复至满 `0.3 接入`、探索派遣 `— / 5`、派遣详情 `0.3 接入`；底部显示「上次刷新 HH:mm:ss」。按用户要求**只是占位**，0.3 再接实时接口（需 Cookie + DS 签名），本版不发起任何账号请求。
3. **名台词卡片缩小**：`insideMargin` 从 16dp 收到 `14×10dp`，主文案从 `title2` 改为 `title3` + 15sp，署名间距 10→6dp，展开列表行 padding 8→5dp、字号降到 13sp，收起按钮 padding 8→4dp。整体高度明显收小，展开看全部 7 句的功能保留。
4. **资讯折叠**：默认只渲染最新 2 条，其余（`NewsApi` 最多取 8 条，即剩下 6 条）收进底部「展开其余 N 条资讯 / 收起其余 N 条」栏，用 `AnimatedVisibility` 展开。资讯行抽成文件级 `NewsRow`，两处复用同一套封面/点击逻辑。
5. **历史记录对话框换成 HyperLyric 风格**：`ConfirmDialog` 从 `WindowBottomSheet`（底部抽屉，观感接近 InstallerX 的安装/卸载确认界面）改为 Miuix **窗口级居中确认对话框** `WindowDialog`，标题 + 说明 + 底部「取消 / 确定」两个等宽按钮（确定用主色、统一 44dp 高）。HyperLyric 作为 Miuix 项目采用的就是这套居中确认形态；这里沿用工程已有的 window 弹窗体系，不依赖 Scaffold 弹层宿主。「清空历史记录」与「删除单条」两处共用该组件，一起生效。

版本 `0.2.4`（versionCode 6），`GithubApi.LOCAL_VERSION` 同步。按上轮约定，**仍未新增 7.0 及之后角色**。

---

## 0.2.3 修订

1. **资讯封面图**：`NewsApi.cover()` 现在兼容新版 `cover: {"url":...}` 对象、旧版字符串、`image_list` / `images` / `imageList` 的对象数组或字符串数组，最后还会从正文 HTML 里正则抓第一张图。首页资讯条目改成显示真实封面（72×56 横图，圆角裁剪），只有确实没有封面时才回退到原来的分类色块。远程 JSON 快照的 `image` 字段也接上了，服务器下发封面 URL 即可直接生效。图片加载复用已有 OkHttp + 内存 LruCache，没引入 Coil。
2. **正脸图标**：`AvatarIcon` 把 Enka 的 `UI_AvatarIcon_Side_XXX` 去掉 `_Side_` 得到正脸资源名，只请求 `enka.network` → `api.ambr.top` → `gi.yatta.moe` 的正脸 PNG，**不再请求侧脸图**。所有用到头像的页面（角色评分 / 展柜 / 伤害 / 配队选人）一起生效。
3. **配队选人弹窗**：候选从「全部内置角色」改为**当前 UID 展柜里实际展示的角色**；居中文字列表换成 Miuix 底部弹窗 + 4 列头像网格 + 选中高亮 + 搜索 + 清空/取消，点一下即上阵。默认队伍仍是展柜前 4 位，元素构成 / 共鸣 / 平均练度按自定义队伍实时重算。
4. **首页「启动原神」悬浮按钮**：右下角常驻。逻辑：设了默认且能启动 → 直接启动；只装一个 → 直接启动；装了多个 → 底部面板列出让用户选，面板里可勾「同时设为默认」。默认应用被卸载会自动退回询问。
   - 识别六类客户端，每类支持多个历史包名：官方 `com.miHoYo.Yuanshen`、B站 `com.miHoYo.ys.bilibili`、小米 `com.miHoYo.ys.mi`、国际服 `com.miHoYo.GenshinImpact`、官方云原神 `com.miHoYo.cloudgames.ys`、国际服云原神 `com.hoyoverse.cloudgames.GenshinImpact`；另外还会扫包名含 `yuanshen` / `genshinimpact` / `cloudgames` 的漏网客户端。
   - `AndroidManifest.xml` 的 `<queries>` 补齐全部包名（Android 11+ 包可见性必需），配合已有的 `QUERY_ALL_PACKAGES`。
   - 「更多 → 个性化 → 默认启动原神」可设默认 / 设回「每次询问」，未安装的客户端也能预设，装好即生效；页面里可「用当前默认启动一次」验证。

版本 `0.2.3`（versionCode 5），`GithubApi.LOCAL_VERSION` 同步。按上轮约定，**仍未新增 7.0 角色**。

---

## 0.2.2 修订

按用户要求：**本版不新增 7.0 及之后的角色**，角色元数据留作离线兜底，后期改由服务器下发。

1. **圣遗物词条不显示**：根因是新版 Enka 的 `flat.reliquarySubstats[].appendPropId` 是**字符串枚举**（如 `FIGHT_PROP_CRITICAL`），旧代码用 `optInt` 一律读成 0。现在统一走 `GenshinMeta.propId()`，数字 / 数字字符串 / 枚举名都兼容，并兼容 `appendPropID` / `propType` / `type` 等字段名、`statValue` 数字或字符串、数组在 `flat` 或 `equip` 顶层。主词条同样处理，还补了 `appendPropIdList` 兜底显示。
2. **角色伤害页**：解析 `avatarInfoList[].fightPropMap`，展示每个角色的生命 / 攻击 / 防御 / 暴击率 / 暴伤 / 充能 / 精通 / 伤害加成 / 圣遗物评分，并提供「填入该角色数据」按钮，一键把攻击、暴击、暴伤、增伤带进期望伤害计算器。
3. **旅行者元素**：旧表把空 / 荧硬写成「风」。现在按 `avatarId` 后缀（如 `10000005-502`）或 `skillDepotId` 查 `characters.json` 的变体表，得出火 / 水 / 风 / 岩 / 雷 / 草；查不到显示「可变」且不参与共鸣统计。
4. **配队评分自定义队伍**：4 个槽位，默认带出展柜前 4 位，可点选任意内置角色（带搜索框）、清空、恢复；元素构成 / 共鸣 / 平均练度按自定义队伍实时重算。
5. **首页语句随机**：新增 `enterTick`，切回首页 Tab 或从任意二级页面返回首页都会重新抽一条，不再固定第一条。
6. **资讯仍无法同步**：截图里 `getNewsList` 三个端点全 404/403 是**路径过期**，不是 UA 问题。主路径换成当前可用的 `/painter/wapi/getNewsList?client_type=4&gids=2&...`，旧 `/post/wapi/getNewsList` 仅作兼容回退。同时按「后期服务器形式」的规划新增**可配置远程 JSON 数据源**：米游社全挂时自动拉本仓库 `data/news.json` 快照（jsDelivr + GitHub raw 双地址），并在「更多 → 数据源设置」里可改成自己的服务器地址，之后只更新服务器文件即可换数据、App 不用发版。`cover` 字段新版是对象 `{"url":...}`，解析一并修正；`postId` 为空时点击跳官方板块而不是坏链。
7. **角色图标**：角色评分 / 角色展柜 / 角色伤害 / 自定义队伍新增侧脸图标。不引入 Coil，复用已有 OkHttp，按 `enka.network` → `api.ambr.top` → `gi.yatta.moe` 顺序回退下载 PNG，内存 LruCache，失败显示文字占位。图标名来自 Enka 官方 `store/characters.json` 的 `SideIconName`，已随表内置 113 个 ID。

> 数据源设置页写明了远程 JSON 格式（`{"items":[{title,date,postId,image,category}]}`，也支持直接数组）。角色元数据后期可按同样方式下发，当前不动 UI 层。

版本 `0.2.2`（versionCode 4），`GithubApi.LOCAL_VERSION` 同步。

---

## 0.2.1 修订

针对首个 0.2 包的 5 个实测问题：

1. **资讯无法更新**：米游社 WAF 会拦非浏览器 User-Agent，换成真实移动端 UA + 完整 `x-rpc-*` / `Referer` / `Origin` 头；公告 / 活动 / 资讯三种 type 独立尝试，任一成功即可；主站 → 静态站 → HoYoLAB 国际多端点回退。失败时把具体 HTTP / retcode 原因直接显示在资讯卡上（橙色「缓存」/红色「离线」标签），不再悄悄退回旧数据让人以为没更新。
2. **角色名与圣遗物评分**：旧角色表从 `10000081` 起整体错位（把芙宁娜标成希格雯）；依据 Enka 官方 `store/characters.json` 重建 **113 个 ID 的中文名 + 元素**，希格雯正确 ID 是 `10000095`。旧副词条 fightPropId 也错位（攻击力% 实际是 `6` 不是 `30`），导致圣遗物评分几乎全 0；一并改正，并新增逐件圣遗物明细（部位 / 主词条 / 副词条 / 分数）。`avatarId` 兼容字符串与带皮肤后缀的形式，不再把角色整条丢掉。
3. **6 个功能都是同一页**：`Route.EnkaPanel(mode)` 参数化，6 个入口各自独立页面与状态——角色评分（综合分排序）、圣遗物评分（逐件明细）、角色伤害（期望伤害计算器）、角色展柜（原始面板）、配队评分（元素构成 + 共鸣）、共鸣覆盖率（元素分布统计）。
4. **账户设置按钮尺寸**：`保存 UID` / `添加账号` 等按钮统一 `Modifier.fillMaxWidth()` + `minHeight = 44.dp`，与 Miuix 设置页一致。
5. **多 UID**：`Prefs` 新增 `uids` 列表与 `activeUid`，旧版单 UID 自动迁移；账户设置可添加 / 点选切换 / 删除，评分页顶部「切换 UID」可快速换号。

版本 `0.2.1`（versionCode 3），`GithubApi.LOCAL_VERSION` 同步。

---

## 0.2 数据接入

按确认的口径：**公开数据优先 + App 内登录页 + 缓存与内置兜底**。当前修订版为 `0.2.41`（versionCode 43）。

### 接了什么

| 模块 | 数据源 | 端点 | 需要登录 |
|---|---|---|---|
| 首页官方资讯 | 米游社原神官方板块 | `bbs-api.miyoushe.com/post/wapi/getNewsList?gids=2&type=1/3` | 否 |
| 角色展柜 / 评分 | Enka.Network | `enka.network/api/uid/{uid}` | 否 |
| 检查更新 | 本仓库 Releases | `api.github.com/repos/jinmu1757-ops/rimu-toolbox/releases/latest` | 否 |
| 更新日志 | 本仓库 Releases | `.../releases?per_page=10` | 否 |
| 通行证 Cookie | 官方登录页 | `account.mihoyo.com/#/login` | 是（仅本地保存） |

- 资讯卡合并「公告 + 资讯」，按时间倒序取 8 条，点条目走 `mihoyobbs://article/{postId}` 跳米游社 App，未安装回落浏览器；「更多」用 `mihoyobbs://webview?link=...` 打开官方板块。
- 评分板块 6 个入口在 0.2.1 已拆成 6 个独立页面。评分是**社区通用近似算法**（等级 20 / 武器 15 / 圣遗物副词条 40 / 天赋 15 / 命座 10），不是官方数据。
- 角色中文名与元素用 `GenshinMeta.kt` 内置映射（依据 Enka 官方角色表，113 个 ID），未命中显示「角色 #ID」。
- 「更多」新增「检查更新」（弹窗显示版本对比 + 前往 Release）、「更新日志」（按 Release 列表）、「使用说明」（内置说明）、「清除网络缓存」。

### 缓存 + 兜底（三级）

所有请求统一走 `ApiResult(data, source, message)`，`source` 是 `实时 / 缓存 / 离线`，UI 上有个小标签。

1. **实时**：缓存未过期直接读，不发请求；过期才拉。
2. **缓存**：请求失败（断网 / 接口改版 / 被限流 / 403）→ 即使过期也展示上次成功的数据。
3. **离线**：连缓存都没有 → 展示 `Fallback.kt` 里内置的示例，App 不白屏。

各数据源 TTL：资讯 30 分钟、GitHub 1 小时、Enka 取 `max(5 分钟, 响应里的 ttl 秒)`——后者是 Enka 官方建议的「下次拉取前等待时间」，照做能避免重复请求消耗动态限流额度。

### App 内登录（重要边界）

「账户设置 → App 内登录获取 Cookie」打开官方通行证 WebView，登录成功后从 `CookieManager` 提取 `ltoken_v2 / ltuid_v2 / cookie_token_v2 / account_mid_v2`（兼容旧键 `ltoken / ltuid / cookie_token / login_ticket` 等），**只写入本机 `SharedPreferences`**。

> ⚠️ 0.2 **不会用这个 Cookie 发起任何请求**。签到、树脂同步需要 DS 签名与设备风控，非官方调用有账号风险，按约定留到 0.3。Cookie 等同账号凭证，别截图外发；手动粘贴入口仍保留作备用。

### 依赖变化

只加了一个普通 Maven 依赖 `com.squareup.okhttp3:okhttp:4.12.0`（写在 `app/build.gradle.kts`，**没有新增任何 Gradle 插件**）。JSON 解析用 Android 内置的 `org.json`，避免引入 serialization 编译器插件、不给 CI 添新的解析风险。

### 已知边界

- 米游社资讯接口不是官方对外承诺的稳定 API，可能加签名 / 改字段 / 被网络环境拦截；解析全部用 `opt*` 容错，失败自动走缓存与内置示例。
- Enka 对方关闭「显示角色详情」时 `avatarInfoList` 为空，页面会提示而非报错。
- 「原神下载」仍是占位链接（指向官网），自动获取官方 APK 直链留到后续。
- 签到 / 抽卡分析 / 祈愿概率 / 材料表 / 角色进池次数仍是占位，按范围约定留到 0.3 及以后。

---

## 一、最快出包（不用装 Android Studio）

1. GitHub 新建仓库（公开或私有都行），把本目录所有文件传上去，默认分支 `main`。
2. 进仓库 **Actions** → 等「构建 日暮工具箱 APK」跑完 → 底部 **Artifacts** 下载 `rimu-toolbox-apk`。
3. 把 APK 传到手机安装（系统提示「允许安装未知来源应用」时放行）。
4. 想发到 Releases：打一个 `v0.1.0` 的 tag 再 push，workflow 会自动把 APK 挂到 Releases。

> 没配签名 Secrets 也能编译：会自动退回 debug 签名，先跑通再换正式签名。

---

## 二、更新代码（推荐：文件管理器 + GitHub 网页，全程不用命令行）

1. 用手机文件管理器（系统文件管理 / MT管理器 / ZArchiver 都行）**直接解压** `rimu-toolbox.zip`，不需要 Termux、不需要 `unzip` 命令。
2. 打开 GitHub 网页 → 你的仓库 → **Add file → Upload files**。
3. **进入解压出来的 `rimu-toolbox` 文件夹里面，全选里面所有内容再拖进上传区**（注意：不要拖最外层那个文件夹，否则路径会多套一层）。
4. 填一句提交说明 → **Commit changes**。
5. 去 **Actions** 等编译，下载 `rimu-toolbox-apk` 装手机。

> 本轮改动全是「覆盖同名文件 + 新增文件」，没有删除任何文件，所以网页上传完全够用；`.github/workflows/` 本轮未改动，不用管它。
> 手机上一次选不全时，可以分 2~3 批上传，最后一起提交即可。

**备用（解压仍用文件管理器，只借 Termux 同步）：**

```bash
cd ~/rimu-toolbox
cp -a ~/解压目录/rimu-toolbox/. .
git add -A
git commit -m "更新"
git push
```

`cp -a` 不会碰 `.git`，编译仍然全在云端，**Termux 不需要 Java / Android SDK**。

---

## 三、签名文件（重要）

仓库里现在有**两套签名**，各管各的：

**① CI 固定测试签名（已提交，公开无妨）**

- 文件：`ci-signing.jks` + `keystore.properties`
- 别名 `rimu`，密码 `rimu2026`
- SHA256: `87:35:B2:14:32:B5:A1:A7:EF:F9:5E:FB:3C:DC:04:9A:73:EB:F0:44:A2:93:F1:B7:CE:F1:A5:78:84:00:1A:D4`

这是专门给 GitHub Actions 用的**固定** key。以前没配 Secrets 时会退回 runner 临时生成的 debug keystore，每次编译都换一把，所以**每次更新测试包都提示「签名不一致」**；现在 release 和 debug 都固定用这一把，之后再也不会弹。

⚠️ 换新签名后**旧版要卸载一次**（最后一次提示签名不同），从这版起就一直稳定了。

**② 正式私钥（本地保管，绝不上传）**

随交付的 `rimu-toolbox.jks`：

- 别名 `rimu`，库密码 `rimu2026`，密钥密码 `rimu2026`
- 有效期约 30 年，SHA256: `89:C8:A8:97:F3:65:50:CF:04:7E:9F:9F:8A:4A:9B:FA:15:70:55:07:52:E2:74:1F:28:E6:B7:6D:24:D1:BD:4D`

⚠️ **`rimu-toolbox.jks` 绝对不要传进 GitHub**（`.gitignore` 已排除）。私钥泄漏 = 别人能签同名包覆盖你的应用。想用正式签名发版，把它的 base64 配到 Secrets，workflow 会自动覆盖 `keystore.properties` 切过去。建议尽快改密码：

```bash
keytool -storepasswd -keystore rimu-toolbox.jks -storepass rimu2026 -new 新密码
```

### GitHub Actions 用正式签名

仓库 **Settings → Secrets and variables → Actions → New repository secret**，加 4 个：

| Secret | 值 |
|---|---|
| `KEYSTORE_BASE64` | Termux 里执行 `base64 -w0 rimu-toolbox.jks` 的输出 |
| `KEYSTORE_PASSWORD` | 库密码 |
| `KEY_ALIAS` | `rimu` |
| `KEY_PASSWORD` | 密钥密码 |

workflow 会自动解码成 `.jks` 并生成 `keystore.properties`，`app/build.gradle.kts` 读它签 release 包。

---

## 四、已经做好的功能

**首页**
- 名台词卡片（对标 HyperLyric 诗词卡，点一下换一句）
- 官方资讯卡片（标题 / 日期 / 查看更多，样式对标小米游戏空间，示例数据取自你给的截图）
- 米游社签到卡片（当前账号、状态、一键签到按钮、右上角「更多」切换 Cookie 账号）
- 常用功能区：上限 5 个、可排序、可增删；卡片显隐（精选语句 / 资讯 / 签到）可开关
- 设置入口：首页右上角「更多」，与「更多 → 首页功能」是同一个界面

**工具**（探索 / 评分 / 祈愿 / 养成 四组，文案按你的需求写全）
- 探索：提瓦特大地图、空荧酒馆、影月月 B 站主页
- 评分：角色评分、圣遗物评分、角色伤害、角色展柜，另补了「配队评分」「共鸣覆盖率」
- 祈愿：抽卡分析、数据管理、祈愿概率、角色
- 养成：养成计算器、材料计算器、空荧酒馆

**空荧酒馆悬浮窗**
- 拖动柄 + 左侧收起按钮，点击拖动柄出「关闭 / 收起 / 全屏 / 浏览器打开」四项
- 收起贴边隐藏、全屏转回主程序窗口、浏览器打开不关悬浮窗
- 单例：已在运行再点会 Toast「已经有一个地图在运行啦，不能再启动了哦～」
- WebView 缓存留在应用数据目录，关闭不清除

**更多**
- 账户设置（UID、多组 Cookie 增删改与切换，明确标注 Cookie 风险）
- 主题设置（跟随系统 / 浅色 / 深色）
- 首页功能（与首页「更多」共用）
- 原神官网 / 原神下载（系统 DownloadManager）/ 项目地址 / 检查更新 / 更新日志 / 使用说明（后几项占位）

**材料计算器历史记录**：清空需二次确认、长按单条弹菜单、删除再二次确认，已实做。

**外链规则**：米游社优先 App scheme，没装或失效回退浏览器；大地图没装米游社只 Toast「你还没有安装米游社呢，试一试「空荧酒馆」吧～」；B 站优先 App、没装走网页。

---

## 五、v0.2 再接的部分（本版刻意留白）

- 资讯真实数据（米游社官方板块）、签到真实接口（Cookie + DS 签名 + 风控）
- App 内登录米哈游通行证拿 Cookie
- 角色 / 圣遗物 / 伤害评分算法、抽卡分析导入导出、祈愿概率模拟、角色进池查询
- 养成 / 材料计算器真实计算（历史记录的壳已好）
- 原神官方 APK 直链、更新日志拉取、检查更新
- 软件图标（按你说先不做，目前用系统默认图标）

`net/Api.kt` 是数据层唯一入口，里面写了每块的 TODO；`data/ToolCatalog.kt` 是所有工具的清单，加工具只改这一个文件。

---

## 六、几个必须知道的边界

1. **Cookie = 账号凭证**。当前只存本机应用私有目录、不上传；非官方客户端登录与自动签到有账号风险，本版不发起任何签到请求。
2. **米游社 / B 站的 App scheme 不是公开契约**，随时可能改。`util/Intents.kt` 里已做「失败即回退浏览器」，失效时改那一处常量即可。
3. `util/Intents.kt` 里 `YINGYUEYUE_MID` 是占位 `0`，换成影月月真实的 B 站 mid 才能跳对主页。
4. **悬浮窗权限**要用户手动开：首次点空荧酒馆会跳系统设置，开完回来再点一次。
5. 原神素材 / 资讯版权归米哈游，个人自用非商用；别去水印、别放进商店。
6. 不做注入、不改内存、不自动刷取——只做查询与工具。

---

## 七、编译报错怎么排查

| 现象 | 处理 |
|---|---|
| `Plugin [id: 'org.jetbrains.kotlin.plugin.compose' ...] was not found` / `plugin dependency must include a version number` / `could not resolve plugin artifact` | Kotlin 2.5.0（2026-12-02 发布）的制品在 CI 仓库 CDN 节点间同步有差异。**保持标准配置**：`libs.versions.toml` 里 `kotlin-compose` 必须带 `version.ref = "kotlin"`（Gradle 9 要求带版本），`pluginManagement.repositories` 只用 `mavenCentral() → google() → gradlePluginPortal()`，**不要**加 `resolutionStrategy` 映射到 `compose-compiler-gradle-plugin`（该实现 artifact 同样会拉不到）、也**不要**去掉插件版本改走 buildscript。workflow 已对这类解析失败自动刷新依赖重试一次 |
| ⚠️ 为什么不能降 Kotlin | Miuix 0.9.5-rc04 的 Release Notes 明确写了「Upgrade Kotlin to 2.5.0」，它是用 Kotlin 2.5.0 编译的。降到 2.4.x 会报 `Module was compiled with an incompatible version of Kotlin`。要降版本就得同时把 Miuix 降到 0.9.5-rc03 |
| `None of the following candidates is applicable` / `No value passed for parameter 'onClick'` / `actual type is '() -> Unit', but 'Boolean' was expected` | 新版 Compose 把 `Modifier.clickable` 的首个位置参数改成了 `enabled: Boolean`，不能再写 `clickable(lambda)`。`HomeScreen.kt` 已改为 `clickable(onClick = ...)`；自己加点击时统一用命名参数 `onClick =` 或尾随 lambda `clickable { }` |
| `Unsupported compileSdk 37.2` / `android.suppressUnsupportedCompileSdk=37.2` | AGP 9.2.1 认为 37.2 超出官方支持上限，但 Miuix AAR 硬性要求它。`gradle.properties` 已加该属性只抑制警告，不是错误 |
| `Warning: Failed to find package 'platforms;android-37'` / `❌ 仍缺 platforms/android-37` | API 37 的平台包**带小版本名**：真实包名是 `platforms;android-37.2`，裸 `platforms;android-37` 在新 SDK 仓库已不存在（可 `sdkmanager --list` 看到 37.0 / 37.1 / 37.2）。workflow 已改装 37.2 并建 `android-37` 软链兼容 |
| `checkReleaseAarMetadata` / `16 issues ... requires ... compile against version 37.2` | Miuix 0.9.5-rc04 的 AAR 硬性要求 `compileSdk 37.2`。`app/build.gradle.kts` 已写成 `compileSdk = 37` + `compileSdkMinor = 2`，workflow 也不再降级到 36。若本地编译报这个，确认 SDK 里装了 `platforms;android-37.2` |
| `Warning: Failed to find package 'tools'` / `setup-android@v3` 报 exit 1 | 旧版 action 默认装已被 Google 下架的 legacy `tools` 包。workflow 已**彻底移除** `android-actions/setup-android`，改用 runner 预装的 sdkmanager |
| `TypeError: Input does not meet YAML 1.2 ... accept-android-sdk-licenses` | v4 的该输入是布尔值，只认 `true/false`，不认 `'yes'`。workflow 已不再调用该 action；若自己保留 v4，把两处改成不带引号的 `true` / `false` |
| `Wrong version in preinstalled sdkmanager` / 下载 `commandlinetools-linux-15859902_latest.zip` | v4 嫌 runner 预装的 20.0 太旧、要额外下 22.0。移除 action 后不会再触发 |
| `AgpWithBuiltInKotlinAppliedCheck` / `Failed to apply plugin 'org.jetbrains.kotlin.android'` / `Cannot add extension with name 'kotlin'` | AGP 9.x 默认内置 Kotlin，**禁止**再显式应用 `kotlin.android`。`app/build.gradle.kts` 与根 `build.gradle.kts` 已删掉该行，只保留 `kotlin.compose`。临时回退可在 `gradle.properties` 加 `android.builtInKotlin=false` 并恢复插件行（AGP 10 会移除此开关） |
| `Could not find top.yukonga.miuix.kmp:miuix-ui:0.9.5-rc04` | 把 `gradle/libs.versions.toml` 里两个 `name` 改成 `miuix-ui-android` / `miuix-icons-symbol-android`（HyperLyric 同款 GitHub Packages 坐标），或把 `miuix` 版本改成 Maven Central 上最新正式版 |
| `compileSdk 37 not found` / `Failed to find target with hash string 'android:37'` | 装 `sdkmanager "platforms;android-37.2"`（不是裸 `android-37`），本地可在 `local.properties` 写 `sdk.dir=/路径/to/sdk`；**不要降到 36**，Miuix 不允许 |
| 签名相关报错 | 不配 Secrets 时会自动用 debug 签名；确认 `keystore.properties` 没被误传 |
| `gradlew: Permission denied` | workflow 已 `chmod +x gradlew`；本地 `chmod +x gradlew` 即可 |

版本组合（已对齐 HyperLyric 在 2026-12 的可用配置）：AGP 9.2.1 / Gradle 9.5.0 / Kotlin 2.5.0 / JDK 21 / Compose BOM 2026.11.01 / Miuix 0.9.5-rc04。

> 本工程在交付前未在本地跑 Android 编译（环境无 Android SDK），编译以 GitHub Actions 结果为准；Kotlin/Gradle 配置已按上游可编译项目逐项对齐。
