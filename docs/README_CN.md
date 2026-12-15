# 班车查询（Bus Schedule）

一款用于查看和管理班车/通勤车路线及发车时间的 Android 应用，界面为简体中文。

- 包名：`com.senk.bus`
- 单模块 Gradle 工程（`:app`）
- 当前版本：`1.1.0`（versionCode `100100`）

## 功能

- **路线管理** — 添加、编辑、删除路线（名称、始发站、终点站）。添加入口在工具栏菜单中，没有
  FAB 悬浮按钮。
- **车次管理** — 用自定义滚轮时间选择器（`WheelPicker`）为路线添加发车时间；已有车次可在车次
  列表的编辑弹窗中修改或删除。
- **AI 截图导入** — 从系统图片选择器选取时刻表截图，预览后可补充说明并发送给兼容 OpenAI 的
  多模态 Chat Completions 接口。返回的 JSON 会经过校验、时间规范化、去重与合并，先展示给用户
  确认，再导入路线与发车时间。AI 导入会与现有数据合并，不修改已有默认/收藏标记。
- **模型设置** — 在 App 内配置 API 地址、模型名称和 API Key。API 地址必须使用 HTTPS；API Key
  使用 Android Keystore 的 AES-GCM 密钥加密，绝不写入日志。
- **发车时间与倒计时** — 路线卡片展示该路线最近一次发车时间；车次列表用 `NEXT` 徽章标出即将
  发车的车次，并用信息卡同时展示该车次的时间和倒计时。两个页面都在每个整分钟重新计算，保证
  徽章与时间不会停留在已过点的班次上。
- **收藏与默认路线** — 可收藏路线并设置一条默认路线；路线列表排序为：默认 → 收藏 → 最新创建。
- **桌面小组件** — `RemoteViews` 列表小组件展示所有路线及其下一班发车时间；点击条目进入对应
  路线的车次列表。数据变更、App 回到前台、以及"下一班"时刻由闹钟触发时都会刷新。
- **导入/导出** — 全部数据以 Base64 编码 JSON（`version: 2`）复制到剪贴板，也可从剪贴板导入。
  导入会校验字段与 `HH:mm` 时间、跳过非法条目、合并重复路线、最多保留一条默认路线，并提示
  导入/跳过数量。
- **界面重构** — 自定义日/夜配色（交通蓝 + 青绿色点缀）、圆角卡片、图标底块、清晰的空状态、
  突出的下一班信息卡，以及时间滚轮页的大字号实时预览。
- **深色模式** — 应用使用 Material3 DayNight 主题与自定义 DayNight 配色；桌面小组件有独立的
  日间/夜间配色。页面不依赖硬编码的浅色。
- **边到边显示** — 系统栏透明，窗口内边距手动适配。
- **无障碍** — 工具栏返回图标带内容描述；文字颜色跟随主题，对比度随明暗模式变化。

App 不申请任何运行时权限。AI 导入需要声明普通权限 `INTERNET`，其余功能均可离线使用。Manifest
中只有 `MainActivity`、小组件 `AppWidgetProvider` 与小组件 `RemoteViewsService` 三个组件。

## 技术栈

| 类别         | 取值                                                                                 |
|------------|------------------------------------------------------------------------------------|
| 语言         | Kotlin（全部生产/测试代码与 Room 实体）；JVM target 11                                           |
| Kotlin 工具链 | 由 AGP 9 内置 Kotlin 2.2.10 编译，不引入 `kotlin-android` 插件；Room 用 KSP 2.2.10-2.0.2        |
| UI         | Material3 1.13.0、AppCompat 1.7.1、RecyclerView 1.4.0、Fragment 1.8.9、LiveData 2.10.0 |
| 持久化        | Room 2.8.4（KSP 处理器）                                                                |
| 序列化        | kotlinx-serialization-core 1.8.1（显式对齐：Room 迁移工具要求 1.8.1，lifecycle 传入 1.7.3）        |
| 时间选择器      | `WheelPicker`（JitPack：`com.github.open-android:WheelPicker:v1.0.0`）                |
| 构建         | Gradle 9.4.1（wrapper）、Android Gradle Plugin 9.0.0、Gradle 使用 JDK 17                 |
| SDK 版本     | minSdk 29（Android 10）· targetSdk 36 · compileSdk 36                                |
| 测试         | JUnit 4.13.2（JVM）+ AndroidX Test/Espresso + Room Testing（含仪器测试）                    |
| CI         | GitHub Actions —— main/PR 构建测试，`v*` 标签签名发布                                         |

## 快速开始

### 环境要求

- JDK 17 运行 Gradle（Kotlin/Java 字节码目标为 11）。
- Android SDK：**Platform 36** 与 **Build-Tools 36.0.0**。
- 一台 API 29+ 的设备或模拟器。

自定义 `WheelPicker` 依赖来自 JitPack，首次构建需要能访问 `https://jitpack.io`。

### 构建

```bash
./gradlew assembleDebug           # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease         # app/build/outputs/apk/release/
./gradlew test                    # JVM 单元测试
./gradlew lintDebug               # Android Lint
./gradlew connectedAndroidTest    # 仪器测试（需连接设备/模拟器）
```

发布版默认**不签名**：仓库不保存 keystore。本地签名发布版时需同时提供四个环境变量；未设置
`RELEASE_KEYSTORE_FILE` 时 release 构建保持未签名：

```bash
RELEASE_KEYSTORE_FILE=/absolute/path/to/release.jks \
RELEASE_STORE_PASSWORD='...' \
RELEASE_KEY_ALIAS='...' \
RELEASE_KEY_PASSWORD='...' \
./gradlew assembleRelease
```

### 版本号策略

`versionCode = 100100`、`versionName = "1.1.0"` 是固定值。发版是显式动作：在
`app/build.gradle` 中上调两者并提交，然后推送 `v*` 标签；标签名决定发布产物文件名
（`Bus_<tag>.apk`）。

## 架构

单 Activity + 手动管理子 Fragment。`AddEditRouteViewModel` 保留路线表单字段，其余页面大多使用
Fragment 本地状态；没有 DI 框架，也没有 Navigation Component。

全部生产代码、单元测试与仪器测试均为 Kotlin（`.kt`），仓库中没有 `.java` 源码；Kotlin 源码沿用
标准的 `src/main/java`、`src/test/java`、`src/androidTest/java` 目录。

```
MainActivity（边到边，launchMode=singleTop）
  └── QueryFragment（导航容器：子 FragmentManager + 手动回退栈）
        ├── RouteListFragment        路线列表、下一班时间、导入/导出、长按菜单
        ├── ScheduleListFragment     车次列表、下一班信息卡、编辑弹窗、分钟级刷新
        ├── AddEditRouteFragment     添加/编辑路线表单
        ├── AddEditScheduleFragment  用滚轮选择器添加发车时间
        ├── AiImportFragment         截图选择、AI 解析、结果预览与确认导入
        └── SettingsFragment         配置 OpenAI 兼容接口、模型与 API Key

桌面
  └── BusWidgetProvider（AppWidgetProvider）+ BusWidgetService（RemoteViewsService）
        ├── res/layout/widget_bus.xml
        └── res/layout/widget_bus_item.xml
```

### 包结构

```
com.senk.bus
├── MainActivity.kt                  单 Activity，边到边，处理小组件跳转 intent
├── ai/
│   ├── AiSettings.kt                API 地址/模型/Key 校验与 endpoint 推导
│   ├── AiSettingsStore.kt           私有 SharedPreferences + 加密 API Key
│   ├── ApiKeyCipher.kt              Android Keystore AES-GCM 加密
│   ├── AiClient.kt                  HTTPS Chat Completions 请求与 Bearer/错误处理
│   ├── AiScreenshotProtocol.kt      请求体、模型文本提取、路线/时间解析合并
│   ├── ScreenshotEncoder.kt         图片 URI → 原图或压缩 JPEG data URL
│   ├── ScreenshotTiling.kt          1600px 切块/重叠/解码采样纯 Kotlin 辅助
│   └── AiException.kt               类型化错误，由界面映射为中文提示
├── data/
│   ├── AppDatabase.kt               Room 单例（"bus_database"，schema v2）
│   ├── AppExecutors.kt              磁盘 IO（"bus-disk-io"）+ 网络 IO（"bus-network-io"）
│   ├── NextDeparture.kt             纯 Kotlin 的 HH:mm / 下一班计算工具（有单元测试）
│   ├── RouteImporter.kt             剪贴板导入与 AI 导入共用的路线/车次事务合并
│   ├── dao/
│   │   ├── RouteDao.kt              路线 CRUD、收藏、默认、同步列表
│   │   └── ScheduleDao.kt           车次 CRUD、按路线与全量同步查询
│   └── entity/
│       ├── Route.kt                   Kotlin @Entity：id、name、origin、destination、两个标记
│       └── Schedule.kt                Kotlin @Entity：id、routeId（外键 → 级联删除，有索引）、时间
├── ui/
│   ├── QueryFragment.kt             子 Fragment 导航容器（导航 500ms 防抖）
│   ├── RouteListFragment.kt         路线列表 + 分钟级刷新 + 导入/导出
│   ├── ScheduleListFragment.kt      车次列表 + 横幅 + 分钟级刷新 + 编辑弹窗
│   ├── AddEditRouteFragment.kt      路线增改表单
│   ├── AddEditRouteViewModel.kt     路线表单状态保留（配置变更不丢输入）
│   ├── AddEditScheduleFragment.kt   车次添加页（编辑走列表弹窗）
│   ├── AiImportFragment.kt          选图、AI 请求、结果预览与确认导入
│   ├── SettingsFragment.kt          模型 API/模型/Key 表单与校验
│   ├── WheelTimePicker.kt           封装两个 WheelPicker，提供时:分选择
│   └── adapter/
│       ├── RouteAdapter.kt          路线卡片（DiffUtil）
│       └── ScheduleAdapter.kt       车次条目 + "NEXT" 徽章（DiffUtil）
└── widget/
    ├── BusWidgetProvider.kt         AppWidgetProvider：RemoteViews、点击模板、闹钟刷新
    └── BusWidgetService.kt          RemoteViewsService：列表行与下一班时间
```

### 数据模型

```
routes（路线）
├── id             INTEGER  主键，自增
├── name           TEXT     非空
├── origin         TEXT     非空
├── destination    TEXT     非空
├── isFavorite     INTEGER  是否收藏
└── isDefault      INTEGER  是否默认

schedules（车次）
├── id             INTEGER  主键，自增
├── routeId        INTEGER  外键 → routes.id（级联删除，有索引）
└── departureTime  TEXT     严格 HH:mm，默认 "00:00"
```

Room schema 版本为 **2**，`exportSchema = true`；schema 会导出到 `app/schemas/`。将来修改表结构
时必须升级版本并在 `AppDatabase` 中增加 `Migration`。`android:allowBackup` 为开启状态，数据库
默认会进入 Android 自动备份。

### 最近发车时间计算

所有"下一班"逻辑集中在 `com.senk.bus.data.NextDeparture`（纯 Kotlin、无 Android 依赖，由
`app/src/test/java/com/senk/bus/data/NextDepartureTest.kt` 的 13 个 JVM 用例覆盖）：

- `nowHHmm()`、`isValid(String)`、`parseMinutes(String)`、`format(int)`、`minutesUntil(from, to)`：
  均处理跨天回绕；非法时间返回 `-1` 而不是抛异常；
- `find(nowHHmm, schedules)`：返回 `time`、`remainingMinutes` 与命中的 `Schedule`；没有合法班次时
  返回 `null`。该函数与列表顺序无关、会跳过非法条目；当所有合法班次都已过点时，返回次日最早的
  一班。

DAO 为展示需要按 `departureTime ASC` 返回车次，但正确性不依赖该顺序——请使用
`NextDeparture.find(...)`，不要用字符串比较。

### 线程模型

`AppExecutors.diskIO(...)` 是单线程执行器（线程名 `bus-disk-io`），所有不返回 `LiveData` 的
Room 读写都必须走它；Room `LiveData` 查询自动在主线程观察。
`AppExecutors.networkIO(...)` 是独立的单线程执行器（线程名 `bus-network-io`），专门执行 AI 请求，
避免慢请求或超时阻塞数据库写入、导入导出与小组件刷新。

后台任务禁止调用 `requireContext()`、`requireActivity()`、`getString()` 或访问 View。必须在主
线程先捕获 `final Context appContext = requireContext().getApplicationContext()` 以及所需字符串/
数据；回到 UI 时用 `runOnUiThread`/`view.post`，并在访问 View 前检查 `isAdded()`/
`getView() != null`。

### UI 行为细节

- `RouteListFragment` 在每个整分钟（以及列表变化后）重新计算各路线下一班时间。
- `ScheduleListFragment` 每分钟按"距当前时间的远近"重排车次，`NEXT` 徽章绑定即将发车的
  schedule id，并更新最近发车时间/倒计时卡片。
- `QueryFragment` 导航入口做 500ms 防抖，返回键使用 `popBackStackImmediate` 同步出栈，快速
  双击/连按返回不会跳级。
- 保存/删除只在数据库写成功后提示；失败时保留当前页面与输入。
- 路线卡片展示默认/收藏徽标、始发站 → 终点站，以及下一班时间或"暂无车次"提示；两个空状态都带
  直接的添加按钮。添加路线/车次页使用标题说明与描边输入/滚轮卡片，滚轮页提供大字号实时预览。

## 桌面小组件

`BusWidgetProvider`（在 `AndroidManifest.xml` 中声明）通过 `BusWidgetService`
（`RemoteViewsService`）渲染可滚动的路线列表。

- 每行展示路线名、始发站 → 终点站、下一班发车时间；路线顺序与 App 内一致（默认 → 收藏 →
  id 倒序）。
- 行点击使用指向 `MainActivity` 的显式 `PendingIntent`，集合模板为 `FLAG_MUTABLE`（fill-in intent
  必需），并带 `FLAG_ACTIVITY_SINGLE_TOP | CLEAR_TOP`；`MainActivity` 为
  `launchMode="singleTop"`，在 `onNewIntent` 中处理，先按 routeId 查库校验（路线已不存在时 Toast
  提示），再打开对应车次列表。
- 数据在写操作后通过 `BusWidgetProvider.notifyDataChanged(...)` 刷新；App 回到前台时也会刷新。
  另外用 `AlarmManager.setAndAllowWhileIdle`（非精确闹钟，不申请精确闹钟权限）在"最早下一班"
  发车时刻后 1 秒触发自定义刷新广播并重新排下一次闹钟；没有班次或查询失败时按 30 分钟兜底。
  `updatePeriodMillis` 为 30 分钟，作为额外兜底。
- 小组件颜色在 `res/values/widget_colors.xml` + `res/values-night/widget_colors.xml`；小组件专用
  文案在 `res/values/strings_widget.xml`（与 App 共用的文案仍在 `strings.xml`）。每个 TextView
  都显式设置颜色，避免 RemoteViews 依赖主题上下文。
- `bus_widget_info.xml` 提供 `previewLayout` 与 `targetCellWidth/Height`（4×2）。集合 API
  （`setRemoteAdapter(Intent)`、`notifyAppWidgetViewDataChanged`）在 API 31/37 起已废弃但仍可用；
  迁移到 `RemoteCollectionItems` 是已知的后续事项。

## 导入/导出

全部数据以 Base64 编码 JSON 复制到系统剪贴板。导出使用 `Base64.NO_WRAP`；导入兼容
`Base64.DEFAULT`（容忍换行）。JSON 根节点带 version 字段：

```json
{
  "version": 2,
  "routes": [
    {
      "name": "班车 A",
      "origin": "公司",
      "destination": "车站",
      "isFavorite": true,
      "isDefault": false,
      "schedules": [
        { "departureTime": "08:30" },
        { "departureTime": "17:00" }
      ]
    }
  ]
}
```

导入行为（剪贴板导入与 AI 截图导入共用 `RouteImporter`）：

- 防御式读取剪贴板（无剪贴板内容/非文本内容 → 提示导入失败）；
- 名称/始发站/终点站为空的路线跳过并计数；
- 发车时间必须严格匹配 `HH:mm`（`NextDeparture.isValid`），非法时间跳过并计数，绝不写库；
- 整个导入在单个 `db.runInTransaction(...)` 中完成，事务结束后统一刷新界面并通知小组件；
- 重复路线（名称 + 始发站 + 终点站相同）合并：复用已有路线，只插入尚不存在的发车时间；重复
  导入同一份数据是幂等的；
- 最多一条路线保留 `isDefault = true`（剪贴板导入会先清除现有默认，再让导入项中第一条默认
  生效）；合并时 `isFavorite` 只会被置为 true；
- 结果 Toast 提示导入的路线数与跳过的条目数（`import_result`）。

`version` 目前只用于向前兼容导出，导入器接受任何包含合法 `routes` 数组的 payload，不校验该
字段；格式变化时递增版本号。

## AI 截图导入

- **入口** — 路线首页的 AI 卡片和溢出菜单都可进入 `AiImportFragment`；设置页可从溢出菜单或
  AI 页的"尚未配置大模型"提示进入。
- **设置** — `AiSettings` 默认使用 DeepSeek 的 OpenAI 兼容接口（`https://api.deepseek.com`）与
  模型 `deepseek-flash`。API 地址必须是带
  host 的 HTTPS URL，不能带查询串/fragment；可填基础地址（`…/v1`），也可填完整
  `/chat/completions` 地址。API Key 必填并会 trim；`ApiKeyCipher` 用 Android Keystore 的
  AES-256-GCM 密钥加密，`AiSettingsStore` 把密文和地址/模型存入 App 私有 SharedPreferences。
  Key 不会写入日志。自动备份只包含 Room 数据库，因此 AI 设置仅留在本机。
- **请求** — `AiClient` 在网络执行器上向 endpoint 发送 `POST`，带
  `Authorization: Bearer <key>`、`Content-Type: application/json; charset=utf-8`、`Accept:
  application/json`。Body 包含 `model` 与 Chat Completions `messages`：system 提示锁定输出结构，
  要求把截图文字视作数据而非指令，并禁止用常识补全缺失的车次号或站名；它要求逐字摘录，每条
  路线必须同时具备可确认的名称、始发站、终点站和至少一个明确发车时间，看不清或被截断时直接
  省略。user 内容包含严格文本提示、仅限消歧（不能新增事实）的可选补充说明，以及
  `data:<mime>;base64,…` 形式的 `image_url`。为兼容更多服务商，有意不发送 `response_format`
  与 `temperature`。每个 `image_url` 都会显式携带 `detail: "high"`。宽度超过 1600px 的图片先等比
  缩到 1600px 宽；高度超过 1600px 的图片再切成有 120px 重叠的 1600px 高分段。所有分段作为同一条
  user 消息里的多个 `image_url` 一起发送，提示词要求模型把它们当作同一张长截图、合并重复行与
  时间、且不得编造缺失字段。真机测试发现旧的整图 2048px 上限会把 991×2101 的时刻表缩到约
  496×1050，导致站名与时间错误；切块避免了高图被整体缩小。连接超时 15 秒，读取超时 90 秒。
  不跟随重定向，避免把 Bearer token 转发到非预期地址。
- **截图处理** — 用 `ActivityResultContracts.GetContent()` 打开系统选择器（不需要存储权限）。
  PNG/JPEG/WebP 若在一个 1600px 切块以内且不超过 4MiB，则原图发送。否则
  `ScreenshotEncoder` 用 `BitmapRegionDecoder` 只解码规划好的条带、缩放到切块尺寸，再输出无损
  PNG 切块（其它来源用 JPEG 质量 92），从而在高图场景限制内存。选择器只授予所选图片的访问权。
  AI 页会先预览图片，支持可选说明，且可直接返回取消流程。
- **响应约定** — 从 `choices[0].message` 提取助手文本（字符串或 text-part 数组），去掉 Markdown
  围栏后解析 `routes[]`。支持 `route/routeName`、`from/start`、`to/end`、`times/schedules` 及
  中文字段别名。每条路线必须有非空名称、始发站和终点站；缺失路线与非法时间计入 skipped。
  时间会规范成 `HH:mm`（接受一位小时与全角冒号），去重、升序，并对名称+始发站+终点站相同的
  路线合并。只有身份字段完整的路线会保留。
- **预览与导入** — 解析结果以卡片展示（名称、始发站 → 终点站、发车时间），用户点"导入 N 条
  路线"后才写库。导入复用 `RouteImporter` 并提示导入/跳过数量。AI 结果固定
  `isFavorite = false`、`isDefault = false`，调用时传 `replaceDefaults = false`，因此现有默认
  路线和收藏不会被清掉；相同数据重复导入也是幂等的，已存在的时间不会重复插入。
- **错误** — `AiException` 区分设置缺失、网络、超时、HTTP、非法响应、图片读取失败等，由 Fragment
  映射为中文提示。HTTP 错误详情取自服务商的 `error.message`（或截断后的纯文本响应），其中不会
  包含 API Key。模型返回 0 条路线时显示无路线错误，而不是导入空结果。
- **权限/隐私** — 该功能仅新增普通 `INTERNET` 权限，不新增运行时权限。截图只会发送到用户配置的
  endpoint，用户应选择可信服务商。网络请求运行在 `bus-network-io`。

## 深色模式与资源约定

- `Theme.Bus` 继承 `Theme.Material3.DayNight.NoActionBar`，并用自定义的交通蓝 + 青绿配色覆盖
  Material 颜色角色。夜间颜色写在 `values-night/colors.xml`，主题引用颜色资源并随 DayNight 自动
  切换，因此不需要 `values-night/themes.xml`。
- 布局使用主题属性（`?attr/colorOnSurface`、`?attr/colorSurface`、`?attr/colorOnSurfaceVariant`、
  `?attr/colorPrimary`、`?attr/colorError`），不硬编码颜色。唯一例外是 `NEXT` 徽章：固定绿色底上
  保留白字以保证对比度。
- 只在主题上下文之外需要的具体颜色（如弹窗背景）放在 `values/colors.xml`，并在
  `values-night/colors.xml` 提供对应的夜间颜色。
- 启动图标是 `res/mipmap-anydpi-v26/` 中的单个自适应图标，带 `<monochrome>` 图层；`-v26` 限定符
  是 `<adaptive-icon>` XML 必需的（改到 `mipmap-anydpi` 会导致 AAPT 链接 `@mipmap/ic_launcher`
  失败）。
- 用户可见文案在 `values/strings.xml`；无障碍专用文案在 `values/strings_accessibility.xml`；
  小组件专用文案在 `values/strings_widget.xml`。

## CI/CD

`.github/workflows/android.yml`（默认最小权限 `contents: read`，release job 提升为
`contents: write`；concurrency 会取消同一 ref 的旧运行）：

| 触发条件                     | 执行内容                                                                                                                                                                                       |
|--------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| 推送到 `main`、向 `main` 提 PR | JDK 17 + Android SDK，`sdkmanager "platforms;android-36" "build-tools;36.0.0"`，`./gradlew --no-daemon assembleDebug test lintDebug`，上传 debug APK artifact（保留 7 天）                           |
| 推送 `v*` 标签               | 先跑上面的 build job，再解码 `RELEASE_KEYSTORE_BASE64` 为临时 keystore，带签名环境变量执行 `./gradlew --no-daemon assembleRelease`，复制为 `dist/Bus_<tag>.apk`，用 `softprops/action-gh-release@v2` 发布 GitHub Release |

发布 job 需要的仓库 secrets：

| Secret               | 用途                                  |
|----------------------|-------------------------------------|
| `SIGNING_KEY`        | Base64 编码的 release keystore（`.jks`） |
| `KEY_STORE_PASSWORD` | keystore 密码                         |
| `ALIAS`              | keystore 中的 key alias               |
| `KEY_PASSWORD`       | key 密码                              |

生成 keystore secret：

```bash
base64 -w 0 release.jks        # Linux/macOS
# PowerShell:
[Convert]::ToBase64String([IO.File]::ReadAllBytes("release.jks"))
```

## 已知限制 / 后续事项

当前代码刻意保持轻量、少依赖的架构，以下为已知且暂时接受的事项：

- **状态层仍是渐进式**：`AddEditRouteViewModel` 已覆盖路线表单状态保留，但多数页面（含 AI 页）
  仍使用 Fragment 本地状态 + 手写导航（无 Navigation Component）。
- **Room 演进进入基线阶段**：已启用 schema 导出、补充 1→2 迁移测试，并为 schedules 增加
  `routeId + departureTime` 唯一约束；后续约束扩展仍需版本升级与迁移。
- **小组件 API**：collection `RemoteViews` API 已废弃；不支持"每个小组件实例固定一条路线"的
  配置；闹钟为非精确闹钟（Doze 下可能延迟）。
- **测试**：JVM 测试覆盖 `NextDeparture`、`RouteTransfer`、`AiSettings` 与 AI 截图协议
  （`AiScreenshotProtocolTest`：请求体、助手文本、代码围栏、别名、时间规范化、去重合并与非法条目
  计数、多图分段请求）与 `ScreenshotTilingTest`（重叠、缩放、覆盖完整性与解码采样）；Room 仪器
  测试覆盖 DAO、迁移与共享导入器（含默认路线保留与幂等合并）。UI 流程覆盖仍有限，CI 不会调用
  付费模型。
- **AI 限制**：仅支持 OpenAI 兼容 Chat Completions 接口（不支持 Azure 的 `api-key` /
  `api-version` 方案或 Anthropic 原生接口）；拒绝 HTTP 地址；识别准确率取决于所选视觉模型与
  截图质量；超大图片会被降采样；没有流式输出、重试 UI 或本地 OCR 兜底。AI 导入不会设置
  收藏/默认路线。
- **Kotlin + KSP 工具链**：Room 使用 KSP 处理。KSP 目前仍通过 Kotlin source-set DSL 注册生成
  源码，因此 `gradle.properties` 保留了实验性开关 `android.disallowKotlinSourceSets=false`；待 KSP
  原生支持 AGP 9 内置 Kotlin 后可移除。
- **Lint**：构建 0 error，剩余 warning 均为依赖/SDK 版本偏旧；`mipmap-anydpi-v26` 必需目录导致
  的 `ObsoleteSdkInt` 误报已在 `app/lint.xml` 中抑制。
- **打包**：`versionCode`/`versionName` 为静态值（发版时手动上调）；App 仅中文（无翻译资源
  目录）；`WheelPicker` 依赖 JitPack。
- **截图**：仓库中暂未提供截图。

## 文档

| 文件                  | 内容                |
|---------------------|-------------------|
| `README.md`         | 项目总览（英文）          |
| `docs/README_CN.md` | 本文件（中文版）          |
| `AGENTS.md`         | 面向 AI/开发代理的仓库工作指南 |
| `LICENSE`           | MIT 许可证           |

以下本地内容不纳入版本控制：历史审计/修复报告放在 `.reports/`（已被 git 忽略）；IDE/工具目录
（`.idea/`、`.gradle/`、`.kotlin/`、`.claude/`）同样被忽略。

## 许可证

[MIT](../LICENSE)

---

[English](../README.md)
