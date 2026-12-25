# 卷阅（AlbumFlow）界面重设计方案 v1.0

> 交接对象：Gemini（负责实现）
> 适用版本：基于 0.8.2（versionCode 18），目标 **0.9.0（versionCode 19）**
> 范围：**只改 UI 层**（`ui/**`、`res/**`、`MainActivity` 主题部分）。数据层、扫描、回收站、缩略图缓存逻辑一律不动。

---

## 0. 给实现者的硬约束（先读）

1. **不改任何业务行为**，除非本文档在“交互变更”里明确写了（见 §9 汇总表）。所有现有功能、入口、二次确认、量级提示都要保留。
2. **网格与封面绝不解码原图**：所有封面/缩略图只能用 `ThumbImage`。本方案删掉了封面的“虚化衬底”，每个格子从加载 2 张缩略图降为 1 张——这是性能收益，别再加回去。
3. 改源码**用编辑工具，不要用 PowerShell 读写**（中文注释会被 GBK 打乱）；`.kts / .properties` 不能带 BOM。
4. 界面全中文；新加文案全部进 `strings.xml`，不要在 Composable 里硬编码中文（现有的 `"两列"`、`"${n} 本相册"` 等也顺手挪进去）。
5. 用户偏好“**改动一次出**”：下面的分阶段只是你的施工顺序，最终只交一个 debug APK。
6. 不新增重量依赖：**不引入** `material-icons-extended`（太大）、不打包中文字体文件、不引入 Palette/Accompanist。图标用手写 VectorDrawable（§5）。

---

## 1. 现状诊断（为什么“不好看”）

| # | 问题 | 位置 | 后果 |
|---|---|---|---|
| 1 | **没有视觉身份**：通用 M3 松林绿，和“卷阅”这个名字无关；启动图标却是 `#1F6FEB` 蓝色 | `Theme.kt`、`ic_launcher.xml` | 像模板 App，图标与界面割裂 |
| 2 | **处处是卡片**：0.5dp 描边 + 阴影 + 圆角叠满每个格子、每行、每个按钮、每个胶囊 | `AlbumCells.kt`、`HeaderControls.kt`、`ChaptersScreen.kt` | 画面“碎”、噪点多，封面反而不突出 |
| 3 | **封面处理浑浊**：底层同图虚化 + 上层 Fit，留边处是一团灰糊；再叠底部黑色渐变 + 白字标题 + 左上徽章 + 右上星标，一个格子 4 层浮层 | `GalleryFramedThumb`、`AlbumGridCard` | 封面被遮挡，三列模式尤其拥挤；且每格解两张图 |
| 4 | **首页顶部过重**：标题行 + 排序/视图控制条两行固定不收起，约 120dp；视图切换是“两列/三列/列表”纯文字 | `AlbumsScreen`、`FavoritesScreen` | 首屏可视内容少，控制条信息密度低 |
| 5 | **风格不统一**：首页是自定义顶栏，章节/预览/根目录/回收站是默认 `TopAppBar`；扫描横幅是自定义 Surface，问题横幅和权限提示是默认 `Card`；对话框全是默认 `AlertDialog` | 多处 | 各页像不同人写的 |
| 6 | **详情页信息层级弱**：封面 96×136 偏小，“继续阅读”不告诉你续读哪一话；删除放在顶栏一级按钮；每个章节一张卡 + 一个播放按钮，长列表很重 | `ChaptersScreen` | 主操作不突出，危险操作太近 |
| 7 | **阅读器控件“文字按钮化”**：底部两层胶囊 + 纯文字快捷按钮；阅读设置弹层跟随 App 主题，浅色模式下在黑色阅读器上弹出一张白色大面板 | `ReaderScreen` | 刺眼、廉价感 |
| 8 | **空状态/首屏只有一行字**，无插图、无引导 | `RootScreen`、各 `EmptyHint` | 第一印象差 |
| 9 | 排版细节：数字不等宽（页码跳动）、标题没有层级对比、硬编码颜色分散在阅读器各处 | 全局 | 精致度不足 |

---

## 2. 设计方向：「纸本 · 墨色 · 朱印」

**关键词**：安静的书房、线装书、宣纸、墨、朱砂印章。

- 界面是“纸”，内容（封面）是唯一的色彩来源；UI 自己几乎不用颜色。
- **墨色**做主色（按钮、选中态），**朱砂红**只做极少量点缀（收藏、未读点、进度、当前 tab 指示），像书页上的一枚印章。
- 去卡片化：封面有阴影，其余元素**平铺在纸面上**，用留白和细分隔线组织层级，而不是用框。
- 深色模式是“夜读”：暖调墨黑，不是冷灰。

---

## 3. 设计令牌（Design Tokens）

新建 `ui/theme/Tokens.kt`，所有页面只引用令牌，**禁止页面里再写 `Color(0x...)`**（阅读器专用色也放进令牌）。

### 3.1 颜色

| 角色 | 浅色（纸） | 深色（夜墨） | 用途 |
|---|---|---|---|
| `background` / `surface` | `#F6F2EA` | `#141210` | 页面底色 |
| `surfaceContainerLowest` | `#FFFDF9` | `#0F0D0C` | 浮层底（Dock、搜索框） |
| `surfaceContainerLow` | `#F1ECE3` | `#1A1816` | 弱分区 |
| `surfaceContainer` | `#ECE6DB` | `#1F1C19` | 分段控件底、chip 底 |
| `surfaceContainerHigh` | `#E5DED2` | `#282420` | 封面占位、对话框底 |
| `surfaceContainerHighest` | `#DDD5C7` | `#322D28` | 进度条轨道 |
| `onBackground` / `onSurface` | `#1F1B17` | `#ECE5DA` | 正文、标题 |
| `onSurfaceVariant` | `#6B6258` | `#A39A8E` | 次要文字、元信息 |
| `outline` | `#A89E92` | `#6E665C` | 图标描边 |
| `outlineVariant` | `#DDD5C9` | `#3A352F` | 分隔线（仅此用途） |
| `primary`（墨） | `#2A2520` | `#ECE5DA` | 主按钮底、选中态 |
| `onPrimary` | `#F6F2EA` | `#1F1B17` | 主按钮文字 |
| `primaryContainer` | `#E9E2D6` | `#3A342D` | 次按钮/选中 chip 底 |
| `onPrimaryContainer` | `#2A2520` | `#ECE5DA` | |
| `tertiary`（朱砂，**Accent**） | `#C2502F` | `#E07A5F` | 收藏、未读点、进度、tab 指示 |
| `onTertiary` | `#FFFFFF` | `#2A1208` | |
| `tertiaryContainer` | `#F6DED5` | `#4A2318` | 多选态底色、“上次读到”标记底 |
| `error` | `#B3261E` | `#F2B8B5` | 只用于破坏性操作 |

阅读器专用（不随主题变）：

```kotlin
object ReaderColors {
    val BgBlack   = Color(0xFF000000)
    val BgGray    = Color(0xFF1A1918)
    val Chrome    = Color(0xE6151311) // 底部面板、预览卡
    val ChromeLine= Color(0x1FFFFFFF) // 面板描边 12%
    val Text      = Color(0xFFF2ECE2)
    val TextDim   = Color(0xB3F2ECE2) // 70%
    val Accent    = Color(0xFFE07A5F)
}
```

- `FavoriteTint` 从琥珀金 `#FBBF24` 改为 `MaterialTheme.colorScheme.tertiary`（朱砂），全局只此一处定义。
- `dynamicColor` 保持 `false`（品牌色不让系统取色覆盖）。

### 3.2 字体与排版

不打包字体文件。标题用 `FontFamily.Serif`（Android 上会落到 Noto Serif CJK，宋体感，契合“卷”的书卷气）；正文/控件用默认无衬线。

| 令牌 | 字号/行高 | 字重 | 字族 | 用途 |
|---|---|---|---|---|
| `displayTitle` | 26/32 | SemiBold | Serif | 首页标题“全部相册”、引导页标题 |
| `headlineSmall` | 22/28 | SemiBold | Serif | 详情页书名 |
| `titleLarge` | 18/24 | SemiBold | Sans | 二级页顶栏标题 |
| `titleMedium` | 16/22 | Medium | Sans | 列表行主标题 |
| `titleSmall` | 14/20 | Medium | Sans | 网格书名（两列） |
| `bodyMedium` | 14/20 | Normal | Sans | 正文 |
| `bodySmall` | 12/16 | Normal | Sans | 元信息 |
| `labelLarge` | 14/20 | Medium | Sans | 按钮 |
| `labelMedium` | 12/16 | Medium | Sans | chip、分段控件 |
| `labelSmall` | 11/14 | Medium | Sans | 角标、页码 |
| `sectionLabel` | 12/16 | Medium, letterSpacing 1.5sp | Sans | 分组小标题（如“章节”“外观”） |

- 所有**数字**（页码、计数、进度）加 `fontFeatureSettings = "tnum"`，防止拖动进度条时数字宽度跳动。
- 取消现有的负字距（`-0.3sp`），中文负字距会挤。

> [!WARNING]
> 部分国产 ROM 会把 `serif` 映射到非宋体字体。实现后请在目标设备上看一眼；若效果差，把 `Serif` 改成 `Default + FontWeight.Bold` 即可，令牌集中定义所以只改一处。

### 3.3 间距、圆角、阴影

- **间距**：只用 4 / 8 / 12 / 16 / 20 / 24 / 32。页面左右边距统一 **16dp**（三列模式 12dp）。
- **圆角**：
  - 封面 **6dp**（真书的角很小，大圆角会显得像 App 图标）；三列/列表小封面 4dp
  - 按钮、搜索框：全圆角（`CircleShape`）
  - 底部弹层顶部 28dp；对话框 24dp；横幅 16dp
- **阴影策略**（重点）：
  - **只有封面和浮层（Dock、阅读器面板、弹层）有阴影**；
  - 描边与阴影**二选一，不得同时出现**；
  - 列表行、章节行、设置项：**无底、无框、无阴影**，用 0.5dp `outlineVariant` 分隔线（左缩进对齐文字）。
  - 封面阴影：`shadowElevation = 3.dp`，`ambientColor/spotColor = Color(0x402A2520)`（暖色阴影，不用纯黑）。

### 3.4 动效

| 场景 | 时长 | 曲线 |
|---|---|---|
| 颜色/透明度切换 | 150ms | `FastOutSlowIn` |
| 浮层进出（顶栏、面板） | 220ms | `EmphasizedDecelerate` 进 / 180ms 出 |
| 页面转场 | 保持现有 | |
| 收藏点亮 | 星标 scale 1→1.2→1，200ms，**去掉 bouncy spring** | |

---

## 4. 公共组件（新建 `ui/components/`）

先做组件，再改页面。每个组件都要有 `@Preview`（浅/深各一）。

| 组件 | 说明 |
|---|---|
| `BookCover(uri, target, ratio=0.71f, corner=6.dp, modifier)` | 单层 `ThumbImage`，`ContentScale.Crop` + `Alignment.TopCenter`（竖版漫画封面通常重要信息在上半）。占位色 `surfaceContainerHigh`。阴影按 §3.3。**替代 `GalleryFramedThumb`** |
| `HomeHeader(...)` | 首页/收藏页共用顶栏，见 §6.2 |
| `SubPageTopBar(title, subtitle?, onBack, actions, transparent=false)` | 二级页统一顶栏：返回 + 标题（`titleLarge`）+ 可选副标题（`bodySmall`）+ 右侧动作。底色 `background`，滚动后底部出现 0.5dp 分隔线 |
| `SectionLabel(text, trailing?)` | 分组小标题：`sectionLabel` 样式、`onSurfaceVariant`，右侧可放计数或文字按钮。**替代 `BookshelfSectionHeader` 的竖条+胶囊** |
| `ViewModeToggle(layout, onSelect)` | 三个图标的分段控件（两列/三列/列表），32dp 高，选中项 `surfaceContainerLowest` 底 + `onSurface` 图标，未选 `onSurfaceVariant`。contentDescription 用原文案 |
| `SortChip(sortMode, onSelect)` | 文字 + ▾ 的轻量 chip，无描边，`surfaceContainer` 底 |
| `InfoBanner(icon, title, lines, progress?, actionText?, onAction?, onDismiss?)` | **统一**扫描进度/扫描问题/缺写权限/扫描失败四种横幅。底 `surfaceContainerLow`，圆角 16，无阴影无描边；进度条 3dp 贴在横幅顶部内侧 |
| `EmptyState(illustration, title, message, actionText?, onAction?)` | 插图 160dp + 标题 `titleMedium` + 说明 `bodyMedium/onSurfaceVariant` + 可选按钮，整体垂直居中略偏上（`Arrangement.spacedBy` + 顶部 weight 0.4 / 底部 0.6） |
| `AppDialog(title, content, confirm, dismiss, destructive=false)` | 统一对话框：圆角 24、底 `surfaceContainerHigh`；`destructive=true` 时确认按钮为 `error` 色实心按钮 |
| `MagnitudeRow(items: List<Pair<String,String>>)` | 量级展示：“12 / 章 ｜ 486 / 张 ｜ 1.2 GB / 大小”，大号数字（`headlineSmall`, tnum）+ 小号单位，用于删除确认 |
| `ProgressGlyph(state)` | 章节状态标：未读=6dp 朱砂实心点；在读=20dp 环形进度（朱砂，轨道 `surfaceContainerHighest`）；读完=`Check` 图标 `outline` 色 |
| `illustration(name)` | 根据**当前 Compose 主题深浅**返回 `R.drawable.illus_<name>_light / _dark`（见 §7.3 的坑） |

---

## 5. 图标（手写 VectorDrawable，不引入 extended 包）

从 **Material Symbols Rounded（weight 400, grade 0, 24px）** 官方 SVG 拷贝 path 转成 `res/drawable/ic_*.xml`（Apache 2.0 许可，可直接用）。`material-icons-core` 已有的（`ArrowBack`、`Search`、`MoreVert`、`Close`、`Check`、`Delete`、`Add`、`Edit`、`Star`、`PlayArrow`、`Refresh`、`Settings`、`KeyboardArrowLeft/Right`）继续用 core。

| 文件名 | Material Symbol 名 | 用途 |
|---|---|---|
| `ic_shelf.xml` | `auto_stories` | Dock「相册」 |
| `ic_bookmark.xml` / `ic_bookmark_filled.xml` | `bookmark` | Dock「收藏」、“上次读到”标记 |
| `ic_grid_two.xml` | `grid_view` | 两列 |
| `ic_grid_three.xml` | `apps` | 三列 |
| `ic_view_list.xml` | `view_agenda` | 列表 |
| `ic_sort.xml`（替换现有） | `sort` | 排序 |
| `ic_reader_strip.xml` | `view_day` | 长条模式 |
| `ic_reader_single.xml` | `crop_portrait` | 单张模式 |
| `ic_rotate.xml` | `screen_rotation` | 方向 |
| `ic_tune.xml` | `tune` | 阅读设置 |
| `ic_folder.xml` | `folder_open` | 根目录 |
| `ic_restore.xml` | `restore_from_trash` | 回收站恢复 |
| `ic_tag.xml` | `sell` | 标签 |
| `ic_grid_preview.xml` | `photo_library` | 章节行“预览”入口（如采用 §6.4 方案） |

删除现有 `ic_layout.xml`（被 `ViewModeToggle` 取代）。

---

## 6. 逐页设计

### 6.1 全局骨架

- 开启 edge-to-edge（`enableEdgeToEdge()`），状态栏图标深浅跟随**Compose 主题**而非系统（在 `MainActivity` 用 `SystemBarStyle` 按 `themeMode` 设置）。
- 页面底色统一 `background`，不再给每块内容套 `Surface`。

### 6.2 首页 · 相册（`AlbumsScreen`）

```
┌──────────────────────────────────────┐
│ 全部相册 ▾                    🔍   ⋮ │  ← 第1行 64dp，标题 displayTitle(Serif)
│ 128 本                                │     副标题 bodySmall，点击标题弹根目录菜单
│ 名称 ↑ ▾                  [▦][▤][☰]  │  ← 第2行 44dp，随下滑收起、上滑出现
├──────────────────────────────────────┤
│ ▔▔▔ 扫描横幅（InfoBanner，按需）▔▔▔ │
│                                      │
│ ┌────────┐   ┌────────┐              │
│ │        │   │        │              │  两列：封面 0.71 比例，圆角 6，暖阴影
│ │ 封面    │   │ 封面  ◤│ ← 已收藏：右上角朱砂三角书签
│ │        │   │        │              │
│ └────────┘   └────────┘              │
│ 海贼王（第一部）  进击的巨人          │  书名 titleSmall 2行，封面下方 8dp
│ 12 章 · 486 张    34 章 · 1,204 张    │  元信息 bodySmall onSurfaceVariant
│                                      │
│ ───── DCIM · 42 ─────────────────    │  多根分组：SectionLabel + 细线
│                                      │
│          ╭──────────────────╮        │
│          │ 📖 相册 │ 🔖 收藏 │        │  Dock 悬浮，见 §6.9
│          ╰──────────────────╯        │
└──────────────────────────────────────┘
```

**规格**
- 顶栏：`TopAppBarScrollBehavior`（`enterAlwaysScrollBehavior`）+ `nestedScroll`，**第 2 行**随滚动收起；第 1 行常驻。按钮改为无底无框的 40dp `IconButton`（去掉 `RoundHeaderIconButton` 的圆形描边底）；搜索激活时图标变 `tertiary` 色并显示小圆点。
- `⋮` 打开现有设置弹层（替代齿轮图标，语义更准确）。
- **搜索**：点 🔍 后第 1 行**原地变形**为搜索框（全圆角，`surfaceContainerLowest` 底，自动聚焦 + 弹键盘，左侧返回箭头关闭搜索），标签筛选栏 `TagFilterBar` 出现在第 2 行位置。**不再把搜索框塞进网格第一项**（现在的写法会随列表滚走）。
- **网格（两列）**：左右 16dp，列间距 12dp，行间距 20dp（因为标题在封面外）；`coverTarget=480` 不变。
- **网格（三列）**：左右 12dp，列间距 10dp，行间距 16dp；书名 `labelMedium` 2 行；元信息只显示“12 章”或“48 张”一项。
- **封面上只允许一个浮层**：已收藏时右上角一个朱砂色**三角书签角**（16dp，`tertiary`，无文字）。章数/张数徽章和白字标题**全部移到封面下方**。
- **列表模式**：去掉卡片。每行：封面 56×79（圆角 4）｜书名 `titleMedium` 2 行 + 元信息 + **前 2 个标签**（小号 `surfaceContainer` 底 chip，数据已在 `tagIdsByAlbum` 里）｜行尾星标按钮。行高约 104dp，行间 0.5dp 分隔线，左缩进 88dp。
- 收藏星标：两列/三列模式**不在封面上放星标按钮**；收藏入口改为长按菜单（见 §9 #1）。列表模式保留行尾星标按钮。
- 横幅：`ScanBanner` / `ScanIssueBanner` / 缺写权限卡 / 扫描失败卡，全部改用 `InfoBanner`。扫描中保留现在的“三行”信息（README 说这是“它还在动”的唯一证据），但排成：第 1 行 `扫描「DCIM」· 相册 12/300`（`labelLarge`），第 2 行相册名 + 第 3 行“已收集 1,284 张”（`bodySmall`，同一行用 ` · ` 连接，超长省略）。
- 空状态：`roots_empty_hint` / `albums_empty` / `search_empty` 换成 `EmptyState` + 插图（§7）。`albums_empty` 带按钮“重新扫描”。

### 6.3 首页 · 收藏（`FavoritesScreen`）

- 顶栏与相册页**同一个 `HomeHeader`**：标题“收藏”，副标题“32 本”。
- 分类筛选：FilterChip 横排改为**文字 Tab 行**（`ScrollableTabRow`，edgePadding 16dp）：`全部 32  未分组 5  热血 12  …`，选中项 `onSurface` + 底部 2dp 朱砂短指示条（宽 16dp 居中），未选 `onSurfaceVariant`；数字用 `labelSmall` 跟在名字后。
- 分类管理：去掉顶栏里随选中态变化的“编辑/删除/新建”按钮，统一放进 Tab 行最右侧的 `⋯` 菜单：新建分类 / 重命名当前分类 / 删除当前分类（“全部/未分组”时后两项置灰）。
- 网格、列表、搜索、空状态规则同 §6.2。空状态用 `illus_favorites_empty`。

### 6.4 相册详情 · 章节列表（`ChaptersScreen`）

```
┌──────────────────────────────────────┐
│ ←                                 ⋮  │ ← 透明顶栏，叠在头图上；下滑超过头图后变实色并显示书名
│  ░░░░░░ 虚化封面背景（渐隐到纸色）░░ │
│  ┌──────┐  海贼王                     │  书名 headlineSmall(Serif) 3行
│  │      │  12 章 · 486 张              │  bodySmall
│  │ 封面  │  ⌗热血  ⌗冒险  ＋标签        │  标签行（AlbumDetailTagsRow 重做样式）
│  │112×158│                             │
│  └──────┘                              │
│ ┌──────────────────────────────┐ ┌──┐ │
│ │ ▶ 继续阅读 · 第 3 话 第 12 张 │ │☆ │ │ ← 主按钮 48dp 全圆角 primary；右侧收藏按钮 48dp 圆形
│ └──────────────────────────────┘ └──┘ │
│                                      │
│ 章节 · 24              已读 10 / 24   │ ← SectionLabel
│ ┌───┐ 第 01 话                     ✓ │
│ │   │ 36 张 · 已读完                    │  已读完：文字 onSurfaceVariant，缩略图 alpha 0.6
│ └───┘─────────────────────────────── │
│ ┌───┐ 第 03 话                     ◔ │  在读：环形进度 + “读到第 12 张”用 tertiary 色
│ │   │ 40 张 · 读到第 12 张              │
│ └───┘─────────────────────────────── │
│ ┌───┐ 第 04 话                     • │  未读：朱砂小圆点
└──────────────────────────────────────┘
```

**规格**
- 头图区：沿用现有“单张 `ThumbImage` target=320 + blur（API31+）+ 渐变”思路，但**延伸到状态栏后面**；API < 31 不 blur，改为 `surfaceContainer → background` 纯渐变（别再 alpha 叠图，糊）。
- 封面 112×158，圆角 6，暖阴影 6dp。
- **主按钮文案带上下文**：未开始 → “开始阅读”；已开始 → “继续阅读 · {章节名} 第 {n} 张”（超长时章节名省略）。数据已有：`resumeChapter.name`、`resumeChapter.lastReadIndex`。新增字符串 `chapter_continue_reading_detail`。
- 顶栏 `⋮` 菜单：编辑标签 / 删除相册（红字）。**删除相册从顶栏一级按钮挪进菜单**，仍是“进相册 → 点菜单 → 点删除 → 确认”多道门，且比原来更不容易误触。
- 章节行：**无卡片**，行高 76dp：缩略图 44×62（圆角 4）｜章节名 `titleMedium` 1~2 行 + `张数 · 进度文字` `bodySmall`｜右侧 `ProgressGlyph`。分隔线左缩进 72dp。
- 行交互：**整行点击 = 进预览（保持现状）**；`ProgressGlyph` 所在的右侧 48dp 触控区 = 直接阅读（替代原来的 `FilledTonalIconButton` 播放键，视觉更轻但功能不丢）。为了可发现性，`ProgressGlyph` 外加一个 32dp 的 `surfaceContainer` 圆底，未读/在读时里面画 ▶（在读时 ▶ 外圈是进度环），读完时画 ✓。
- 删除对话框改为 `AppDialog` + `MagnitudeRow`：

```
 删除相册「海贼王」
 ┌────────┬────────┬────────┐
 │   12   │  486   │ 1.2 GB │
 │   章   │   张   │  大小  │
 └────────┴────────┴────────┘
 图片会移进回收站，30 天内可以恢复；这个相册的阅读进度会一起消失。

 [        移到回收站         ]   ← primary 实心，满宽
 [         直接删除          ]   ← error 色文字按钮，满宽
 [           取消            ]   ← 文字按钮
```
  按钮**纵向堆叠**（三个横排太挤）；“直接删除”后的二次确认框用 `destructive=true`。删除进度框、结果框、无权限框、扫描中框全部换 `AppDialog`，文案不变。

### 6.5 章节预览（`PreviewScreen`）

- 顶栏 `SubPageTopBar`：标题=章节名，副标题=“36 张”；右侧“继续阅读”改为小号 tonal 胶囊按钮（`primaryContainer` 底，36dp 高）。
- 网格：保持 3 列、2dp 间距（图库式密排是对的）。页码角标改为左下角、`labelSmall` tnum、`Color.Black@45%` 底、圆角 4，**选中态不再改变角标位置**（现在会从 3dp 跳到 8dp）。
- **“上次读到”标记**：`chapter.lastReadIndex` 对应的格子右上角显示朱砂 `ic_bookmark_filled`（14dp），未读完时才显示。进入页面时若上次位置不在首屏，自动滚动到该行（`scrollToItem(lastReadIndex / 3)`）。
- 多选态：
  - 顶栏背景变 `tertiaryContainer`，标题“已选 12 张”，左侧 ×。
  - “全选 / 删除”从顶栏挪到**底部操作条**（悬浮，`surfaceContainerLowest` 底，圆角 28，阴影 8dp）：左“全选”文字按钮，右“删除 (12)”`error` 实心按钮。拇指可达，且与顶栏标题不抢。
  - 选中格：保留现有的内缩动画，内缩 6dp、圆角 8dp，2dp `tertiary` 描边；勾选圆圈移到右上角 22dp，选中为 `tertiary` 实心 + 白勾。
  - 长按拖选手势逻辑**一行不改**。
- 空状态用 `illus_chapter_empty`。

### 6.6 阅读器（`ReaderScreen`）—— 只改浮层，阅读手势/缩放/进度逻辑不动

```
┌──────────────────────────────────────┐
│ ←  海贼王                          ⚙ │  顶栏：黑 60% → 透明渐变（比现在的 86% 轻）
│    第 03 话 · 12 / 40                 │  第一行相册名 bodySmall TextDim；第二行章节名+页码 titleMedium
│                                      │
│              （图片）                 │
│                                      │
│ ╭──────────────────────────────────╮ │
│ │ ‹   12 ━━━━━━━●──────────── 40   › │ │  第1行：上一章 / 页码 / 进度条 / 总页 / 下一章
│ │──────────────────────────────────│ │
│ │   ▤        ⟳         ⚙          │ │  第2行：图标在上 + 11sp 文字在下
│ │  长条     跟随系统   阅读设置     │ │
│ ╰──────────────────────────────────╯ │  单个面板，ReaderColors.Chrome，圆角 24，水平边距 12dp
└──────────────────────────────────────┘
```

**规格**
- 底部两个胶囊**合并为一个面板**，两行之间 0.5dp `ChromeLine` 分隔；面板外不要再叠整屏黑色渐变（面板自己有底色就够了），只保留顶部渐变。
- 快捷按钮：`ic_reader_strip`/`ic_reader_single`（随当前版式切换图标）、`ic_rotate`、`ic_tune`，图标 22dp + 文字 11sp，纵向排列，每个 64dp 宽触控区。
- 进度条 `ReaderSeekBar`：轨道 3dp `White@20%`，已读部分 `ReaderColors.Accent`，拇指 14dp 白色圆 + 拖动时放大到 18dp。页码数字 tnum。
- 拖动预览卡：保留，改用 `ReaderColors.Chrome`，缩略图 96×134 圆角 6，页码 `titleLarge` tnum。
- 常驻页码角标：从右下角改为**底部居中**胶囊，`labelSmall` tnum，`Black@40%`，距底 12dp（居中不和右手拇指打架）。
- 章节末尾 `ChapterFooter` / `SingleFooterBar`：统一成一个卡片——上方小字“本章完”，中间“下一章”+ 章节名 `titleMedium`，下方满宽按钮“看下一章”（`Accent` 底、深色字）。没有下一章时显示 `illus_reader_end` 插图 + “全部读完了”。
- 测尺寸进度胶囊：换 `ReaderColors`，其余不变。
- **阅读设置弹层强制深色**：用 `MaterialTheme(colorScheme = ReaderDarkScheme)` 包住 `ReaderSettingsSheet`，`containerColor = Color(0xFF1C1A18)`。弹层内 FilterChip 改为分段控件样式（同 `ViewModeToggle`，但文字版），四组：阅读版式 / 屏幕方向 / 背景色调 / 页码角标开关。

### 6.7 根目录管理（`RootsScreen`）与首屏引导（`RootScreen`）

**首屏 `RootScreen`**

```
┌──────────────────────────────────────┐
│                                      │
│        （illus_onboarding 插图）      │  宽度 = 屏宽 - 64dp，4:3
│                                      │
│  卷阅                                 │  displayTitle Serif 32sp，左对齐
│  把文件夹，读成一本书。                │  titleMedium onSurfaceVariant（新文案 root_slogan）
│                                      │
│  ┌ 根目录 ┐ › ┌ 相册 ┐ › ┌ 章节 ┐ › ┌ 图片 ┐ │  目录结构示意：4 个小 chip + 箭头
│                                      │
│  只读取你选中的目录，不扫描全盘。      │  bodySmall
│                                      │
│  [          选择根目录           ]   │  primary 实心 52dp 全圆角，距底 32dp + 导航栏
└──────────────────────────────────────┘
```
- 内容整体左对齐（比居中更像书的扉页）。原 `root_hint` 文案拆成“结构示意 chip”+“只读取…”一句，原字符串保留不删，新加 `root_slogan`、`root_privacy_hint`。

**根目录管理 `RootsScreen`**
- `SubPageTopBar`：标题“根目录”，右侧“添加”文字按钮（带 + 图标）。
- 顶部说明 `roots_hint` 用 `bodySmall onSurfaceVariant` 平铺，不套卡片。
- 每行：`ic_folder`（24dp，`tertiary`）｜目录名 `titleMedium` + “42 本相册 · 上次扫描 3 天前”（若数据层没现成字段，只显示相册数，**不要为此改数据层**）｜`⋮` 菜单（重新扫描 / 增量扫描 / 补授权 / 移除）。如果原来每行是平铺的多个按钮，收进菜单；移除仍走确认框（`AppDialog destructive`）。
- 扫描中的行：右侧显示 16dp 环形进度替代 `⋮`。

### 6.8 回收站（`TrashScreen`）

- `SubPageTopBar`：标题“回收站”，副标题“占用 1.2 GB · 保留 30 天”（复用 `trash_hint` 数据），右侧“清空”`error` 色文字按钮（为空时隐藏）。
- 列表行：缩略图 56×56（圆角 6）｜文件名 `titleMedium` 1 行 + `3 天前删除 · 2.1 MB` + **“27 天后自动清除”**（由 `deletedAt` 计算，纯 UI；≤3 天时用 `error` 色）｜右侧 `ic_restore` 图标按钮 + `⋮`（永久删除）。
- 空状态 `illus_trash_empty`。

### 6.9 底部 Dock（`AppNav.FloatingHomeDock`）

- 保留“居中悬浮药丸”思路（这是现有设计里做对的地方），精修：
  - 高 56dp，底 `surfaceContainerLowest@96%`，**去掉描边**，阴影 12dp（暖色 spot）。
  - 每项：图标 22dp + 文字 `labelLarge`；选中项底色 `primary`（墨）、字和图标 `onPrimary`；未选 `onSurfaceVariant`。
  - 图标：相册 `ic_shelf`，收藏 `ic_bookmark`（替代 List / Star，更贴“书”）。
  - 列表向下滚动时 Dock 下沉隐藏（`translationY` 动画 200ms），上滑出现——和顶栏第 2 行同一个滚动信号。
- 网格/列表 `contentPadding.bottom` 保持 96dp。

### 6.10 底部弹层（设置、标签、分类）

- 统一 `ModalBottomSheet(containerColor = surfaceContainerLow, shape = 顶部 28dp, dragHandle = 默认)`。
- **设置弹层**（`AlbumsSettingsSheet`）：
  - 分组：`SectionLabel("外观")` → 三段控件（跟随系统 / 浅色 / 深色），每段左侧一个 14dp 的小色块预览（纸色/墨色/半半）。
  - `SectionLabel("扫描")` → 增量扫描、全量重新扫描（带说明文字）。
  - `SectionLabel("管理")` → 管理根目录、回收站、导出诊断文件。
  - 每项左侧 24dp 图标、标题 `bodyLarge`、说明 `bodySmall`，行高 ≥ 56dp，无卡片。扫描中时两项扫描置灰并在说明处显示“正在扫描…”。
- **标签弹层 / 分类弹层**（`TagSheets.kt`、`CategoryPickDialog.kt`）：只做换皮——标题 `titleLarge`，输入框全圆角，chip 用 `surfaceContainer` 底、选中 `primary` 底；分类列表行选中态用左侧 ✓ + `primary` 文字，不要整行高亮块。

---

## 7. 美术素材

### 7.1 素材清单

| ID | 文件名（`res/drawable-nodpi/`） | 用在哪 | 显示尺寸 | 导出尺寸 | 需要深色版 |
|---|---|---|---|---|---|
| A1 | `illus_onboarding_light/_dark.webp` | 首屏引导 `RootScreen` | 屏宽-64dp，4:3 | 1200×900 | 是 |
| A2 | `illus_albums_empty_light/_dark.webp` | 相册空 / 没有根目录 | 160dp | 640×640 | 是 |
| A3 | `illus_favorites_empty_light/_dark.webp` | 收藏空 / 某分类空 | 160dp | 640×640 | 是 |
| A4 | `illus_search_empty_light/_dark.webp` | 搜索无结果 | 140dp | 640×640 | 是 |
| A5 | `illus_trash_empty_light/_dark.webp` | 回收站空 | 160dp | 640×640 | 是 |
| A6 | `illus_scan_error_light/_dark.webp` | 扫描失败 / 根目录读不到（横幅左侧小图 48dp，或空状态） | 48–160dp | 640×640 | 是 |
| A7 | `illus_chapter_empty_light/_dark.webp` | 章节没有图片 | 140dp | 640×640 | 是 |
| A8 | `illus_reader_end.webp` | 阅读器“全部读完了” | 120dp | 480×480 | 只要深色（阅读器永远是黑底） |
| A9 | 启动图标（见 §7.5） | Launcher | — | — | — |
| A10（可选） | `tex_paper.webp` | 浅色模式背景纸纹 | 平铺 | 512×512 无缝 | 否 |

### 7.2 统一风格（每条提示词都要带上）

**风格前缀（英文，直接拼在每条提示词前面）：**

```
Minimalist editorial spot illustration inspired by Chinese ink-wash (sumi-e) and modern line art.
Loose, confident single-weight brush lines in warm charcoal ink, very few strokes, generous negative space.
Exactly one small accent of vermilion red, like a traditional seal stamp.
Flat, no gradients, no shading, no 3D, no photorealism, no text, no letters, no Chinese characters, no watermark, no signature, no frame, no border.
Centered composition with empty margins of at least 15% on every side.
```

**浅色版追加：**

```
Ink color #2B2622, accent color #C2502F, on a pure flat white #FFFFFF background.
```

**深色版追加：**

```
Ink color #E6DED2 (warm off-white), accent color #E07A5F, on a pure flat black #000000 background.
```

> [!IMPORTANT]
> 1. **不要让模型写字**：图像模型画中文/印章文字基本必错。提示词里已写 `no text, no Chinese characters`；印章只画成一个**空白的朱红小方块**。
> 2. **同一批生成**：A1–A8 尽量在同一会话里连续生成，并把第一张满意的图作为参考图喂给后续生成，保证笔触粗细一致。
> 3. **深色版优先“以图生图”**：把浅色成品作为参考图，提示“same illustration, same composition, recolor for dark mode: ink #E6DED2, accent #E07A5F, black background”，比重新生成更一致。

### 7.3 每张素材的提示词

**A1 首屏引导 `illus_onboarding`（4:3 横版）**

```
[风格前缀] [浅色/深色追加]
Aspect ratio 4:3, landscape.
Subject: a few plain paper file folders on the left gradually transforming, from left to right, into a neat stack of hand-bound Chinese thread-sewn books, and finally into a half-unrolled horizontal hand scroll on the right. The transformation reads as a gentle flowing motion. A tiny blank vermilion square seal sits on the corner of the scroll. A couple of floating loose pages drift between the folders and the books.
Mood: calm, quiet study room, elegant, welcoming.
```
中文说明：左边是文件夹，往右渐变成线装书，最右是半展开的手卷，寓意“把文件夹读成一本书”。

**A2 相册为空 `illus_albums_empty`（1:1）**

```
[风格前缀] [浅色/深色追加]
Aspect ratio 1:1.
Subject: a simple empty low wooden bookshelf drawn in a few lines, completely empty except for one single thin book leaning at an angle on the right end. A small blank vermilion square seal floats near the top-left corner like a stamp on paper.
Mood: quiet, waiting, a little lonely but warm.
```

**A3 收藏为空 `illus_favorites_empty`（1:1）**

```
[风格前缀] [浅色/深色追加]
Aspect ratio 1:1.
Subject: a single closed hardcover book lying flat, seen from a slight three-quarter top view. A long silk ribbon bookmark hangs out from between the pages and trails softly downward; the ribbon is the only vermilion element.
Mood: gentle, inviting, "nothing saved yet".
```

**A4 搜索无结果 `illus_search_empty`（1:1）**

```
[风格前缀] [浅色/深色追加]
Aspect ratio 1:1.
Subject: a simple round magnifying glass resting diagonally over a blank sheet of paper; inside the lens there is nothing but empty paper and three tiny ink dots. A very small blank vermilion square seal at the bottom-right corner of the paper.
Mood: light, slightly playful, "nothing found".
```

**A5 回收站为空 `illus_trash_empty`（1:1）**

```
[风格前缀] [浅色/深色追加]
Aspect ratio 1:1.
Subject: an empty woven bamboo basket, clean and tidy, with a single fallen ginkgo leaf resting beside it on the ground. The ginkgo leaf is the vermilion accent.
Mood: clean, tidy, peaceful.
```

**A6 扫描异常 / 目录读不到 `illus_scan_error`（1:1）**

```
[风格前缀] [浅色/深色追加]
Aspect ratio 1:1.
Subject: a rolled hand scroll whose tying string has come loose and curls away in the air, the scroll slightly unrolled with a blank surface. A small blank vermilion square seal is tilted at an angle, as if it slipped.
Mood: a minor hiccup, not alarming, calm and reassuring. Avoid any warning signs, exclamation marks, red crosses or broken objects.
```
注意：这张在横幅里会缩到 48dp，线条要够粗——如果缩小后看不清，追加 `bold thick brush lines, readable at very small size`。

**A7 章节没有图片 `illus_chapter_empty`（1:1）**

```
[风格前缀] [浅色/深色追加]
Aspect ratio 1:1.
Subject: an open book seen from the front, both pages completely blank, a thin ink brush resting across the bottom edge of the book. A small blank vermilion square seal on the lower corner of the right page.
Mood: empty, quiet.
```

**A8 阅读器“全部读完了” `illus_reader_end`（只要深色）**

```
[风格前缀] [深色追加]
Aspect ratio 1:1.
Subject: a closed book with a calligraphy brush laid neatly on top of it, and a small steaming teacup beside it, drawn with very few lines. The tea steam is a soft curl. A small blank vermilion square seal on the book cover.
Mood: satisfying ending, rest, "you finished it".
```

**A10（可选）纸纹 `tex_paper`**

```
Seamless tileable texture, 512x512, subtle handmade rice paper (xuan paper) surface, very low contrast,
off-white base color #F6F2EA, faint natural fibers and tiny irregular specks, no folds, no stains, no vignette,
no text, perfectly even lighting, edges must tile seamlessly in both directions.
```
用法：仅浅色模式，在 `background` 上用 `ShaderBrush(ImageShader(..., TileMode.Repeated))` 以 **alpha 0.5** 平铺；深色模式不用。**若真机上看着脏或影响滚动帧率，直接不用**，它只是锦上添花。

### 7.4 后处理与接入规范

1. **去背景**：生成图都是白底/黑底。浅色版用抠图工具（如 `rembg`、Photoshop“移除背景”、remove.bg）转成透明 PNG；黑底的深色版同理。抠完检查线条边缘没有白边/黑边。
   - 偷懒方案（可接受）：**浅色版不抠**，直接把白底改成纸色 `#F6F2EA`（用色阶/替换颜色），深色版把黑底改成 `#141210`。前提是插图永远只放在 `background` 上，不放在卡片或横幅上。A6 用在横幅里时必须抠成透明。
2. **压缩**：转 WebP（有透明的用无损或 quality 90 有损带 alpha），单张 ≤ 80 KB，A1 ≤ 150 KB。
3. **放置**：`app/src/main/res/drawable-nodpi/`。
4. **⚠ 深浅版切换的坑**：App 的深浅色是 **DataStore 里的 `themeMode` + Compose 主题**控制的，**不会**改变 Android 的 `uiMode` 配置，所以 `drawable-night/` 限定符**不会**跟随应用内切换。必须用 `_light / _dark` 两个文件名，在代码里按当前 Compose 主题选：

```kotlin
// ui/theme/Theme.kt
val LocalIsDarkTheme = staticCompositionLocalOf { false }
// AlbumFlowTheme 里 CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) { MaterialTheme(...) }

// ui/components/Illustration.kt
@Composable
fun illustration(@DrawableRes light: Int, @DrawableRes dark: Int): Painter =
    painterResource(if (LocalIsDarkTheme.current) dark else light)
```

5. 插图 `contentDescription = null`（装饰性），文案由下方文字承担。

### 7.5 启动图标（A9）

推荐**手写矢量**而不是位图：现有 `ic_launcher.xml` 已是矢量，且矢量在所有尺寸下都清晰。

**矢量设计规格**（改为自适应图标 `mipmap-anydpi-v26/ic_launcher.xml` + `ic_launcher_round.xml`，foreground/background 分层）：
- 背景层 `ic_launcher_background.xml`：纯色 `#F6F2EA`（纸）。
- 前景层 `ic_launcher_foreground.xml`（108×108 画布，内容控制在中心 66dp 安全区内）：
  - 一个竖立的“书卷”剪影：两条 6dp 宽圆角竖条（卷轴两端）夹着一块 `#2A2520` 墨色矩形（卷面），整体约 44×54，居中略偏左上；
  - 卷面上 3 条细横线（`#F6F2EA`，2dp，长度递减）表示文字行；
  - 右下角压一枚 14×14 的朱砂方块 `#C2502F`（圆角 2），部分盖在卷面边缘上——“印章”。
- 单色图标层（Android 13 主题图标）`monochrome`：用前景层同一路径。
- `AndroidManifest.xml` 的 `android:icon` / `android:roundIcon` 指向 `@mipmap/ic_launcher` / `@mipmap/ic_launcher_round`。

**如需先出概念图再描矢量，可用这个提示词：**

```
App icon design, flat vector style, rounded square canvas with warm paper background #F6F2EA.
Centered: a minimal stylized vertical hand scroll — two rounded vertical rollers holding a dark charcoal #2A2520 panel with three thin light horizontal lines suggesting text.
A small solid vermilion #C2502F square seal overlaps the lower-right edge of the scroll panel.
Geometric, bold, simple shapes, no gradients, no shadows, no text, no letters, no Chinese characters,
high contrast, readable at 48px, generous padding (content within the central 60% of the canvas).
```
出图后按上面的几何规格**用 path 重新画成 VectorDrawable**，不要直接把 PNG 塞进 mipmap。

---

## 8. 文件级改动清单

| 文件 | 动作 |
|---|---|
| `ui/theme/Theme.kt` | 换色板（§3.1）、排版（§3.2）、形状（§3.3）；加 `LocalIsDarkTheme`；加 `ReaderDarkScheme` |
| `ui/theme/Tokens.kt` | **新建**：`ReaderColors`、间距常量、封面比例、阴影色 |
| `ui/components/*.kt` | **新建**：§4 全部组件 |
| `ui/common/AlbumCells.kt` | 重写 `AlbumGridCard` / `AlbumListRow`（用 `BookCover`），删除 `GalleryFramedThumb`；`BookshelfSectionHeader` 改为调用 `SectionLabel`（或直接替换引用）；`FavoriteTint` 改引用主题色 |
| `ui/common/HeaderControls.kt` | `ShelfControlBar` → `SortChip + ViewModeToggle`；删 `RoundHeaderIconButton`（或保留但不再使用） |
| `ui/common/ThumbImage.kt` | 只改占位样式颜色为 `surfaceContainerHigh`，**加载逻辑不动** |
| `ui/common/TagSheets.kt`、`CategoryPickDialog.kt` | 换皮（§6.10） |
| `ui/common/ScrollIndicator.kt` | 只改颜色：拇指 `onSurfaceVariant@60%`，拖动时 `primary`；气泡 `primary` 底 `onPrimary` 字，tnum。**手势逻辑不动** |
| `ui/nav/AppNav.kt` | Dock 精修 + 滚动隐藏（需要把滚动信号从两个 tab 传上来：建议 `HomeScreen` 持有一个 `MutableState<Boolean> dockVisible`，通过参数传给两个页面，由它们的 `nestedScroll` 回调写入）；`LoadingScreen` 换纸色底 + 小号 `CircularProgressIndicator(color = tertiary)` |
| `ui/albums/AlbumsScreen.kt` | 顶栏、搜索变形、网格/列表规格、横幅、空状态（§6.2）。ViewModel 不动 |
| `ui/favorites/FavoritesScreen.kt` | §6.3。ViewModel 不动 |
| `ui/chapters/ChaptersScreen.kt` | §6.4。ViewModel 不动 |
| `ui/preview/PreviewScreen.kt` | §6.5。手势与 ViewModel 不动 |
| `ui/reader/ReaderScreen.kt` | §6.6，只动 `ReaderScreen` 里的浮层、`ReaderQuickAction`、`ReaderSettingsSheet`、`SingleFooterBar`、`ChapterFooter`、`ReaderSeekBar` 外观；**`StripReader` / `SingleReader` / `clampPan` / 进度保存逻辑一行不改** |
| `ui/roots/RootScreen.kt`、`RootsScreen.kt` | §6.7 |
| `ui/trash/TrashScreen.kt` | §6.8 |
| `MainActivity.kt` | `enableEdgeToEdge` + 按 `themeMode` 设置系统栏图标深浅 |
| `res/drawable/ic_*.xml` | §5 新图标；删 `ic_layout.xml` |
| `res/drawable-nodpi/illus_*.webp` | §7 插图 |
| `res/mipmap-anydpi-v26/`、`res/drawable/ic_launcher_*.xml` | §7.5 自适应图标 |
| `res/values/themes.xml`、`values-night/themes.xml` | `windowBackground` 改纸色 / 夜墨色，避免冷启动白闪 |
| `res/values/strings.xml` | 新增文案（见下），已有文案保留 |
| `app/build.gradle.kts` | `versionCode 19`，`versionName "0.9.0"`（注意无 BOM） |

**新增字符串（建议值）**

```xml
<string name="root_slogan">把文件夹，读成一本书。</string>
<string name="root_privacy_hint">只读取你选中的目录，不扫描全盘。</string>
<string name="root_structure_root">根目录</string>
<string name="root_structure_album">相册</string>
<string name="root_structure_chapter">章节</string>
<string name="root_structure_image">图片</string>
<string name="albums_count">%1$d 本</string>
<string name="favorites_count">%1$d 本</string>
<string name="layout_two_columns">两列</string>
<string name="layout_three_columns">三列</string>
<string name="chapter_continue_reading_detail">继续阅读 · %1$s 第 %2$d 张</string>
<string name="chapters_read_summary">已读 %1$d / %2$d</string>
<string name="album_actions_title">相册操作</string>
<string name="album_action_edit_tags">编辑标签</string>
<string name="album_action_favorite">收藏到分类…</string>
<string name="album_action_unfavorite">取消收藏</string>
<string name="preview_last_read">上次读到这里</string>
<string name="reader_chapter_end">本章完</string>
<string name="reader_all_finished">全部读完了</string>
<string name="trash_expires_in">%1$d 天后自动清除</string>
<string name="trash_deleted_ago">%1$s删除</string>
<string name="settings_scan_section">扫描</string>
<string name="settings_manage_section">管理</string>
<string name="action_more">更多</string>
<string name="search_close">关闭搜索</string>
```

---

## 9. 交互变更汇总（需用户确认的点）

除下表外，**所有交互保持原样**。

| # | 变更 | 原来 | 现在 | 理由 / 代价 |
|---|---|---|---|---|
| 1 | 网格模式收藏入口 | 封面右上角星标按钮，单击收藏 | 封面只显示“已收藏”书签角；**长按封面弹“相册操作”小弹层**：收藏到分类… / 取消收藏 / 编辑标签 | 封面清爽；代价：网格里收藏多一步。列表模式和详情页保留一键星标 |
| 2 | 长按相册 | 直接打开标签编辑 | 打开“相册操作”弹层，其中第一项“编辑标签” | 同上，多一步 |
| 3 | 删除相册入口 | 详情页顶栏一级垃圾桶 | 详情页顶栏 `⋮` 菜单里 | 更难误触；确认流程不变 |
| 4 | 预览页多选操作 | 顶栏“全选”+垃圾桶 | 底部悬浮操作条 | 拇指可达 |
| 5 | 搜索框位置 | 网格第一项，会随列表滚走 | 顶栏原地变形 | 常驻可见 |
| 6 | 首页控制条 | 常驻 | 下滑收起、上滑出现；Dock 同步隐藏 | 多出约 1.5 行封面 |
| 7 | 预览页进入时 | 停在顶部 | 自动滚到“上次读到”那一行 | 如不想要，去掉这一条即可 |
| 8 | 封面裁切 | Fit 完整显示 + 虚化衬底 | **Crop 顶部对齐**（会裁掉横版图两侧） | 更像书架、每格少解一张图；**若坚持完整显示**，改为 Fit + `surfaceContainerHigh` 纯色衬底（不要虚化） |

---

## 10. 验收清单

**视觉**
- [ ] 全 App 搜不到 `Color(0x`（`Tokens.kt` / `Theme.kt` 除外）
- [ ] 除封面和浮层外，没有任何元素同时带描边和阴影
- [ ] 浅色/深色/跟随系统三种模式下逐页截图检查，插图深浅版正确切换（**用 App 内切换测试，不是系统切换**）
- [ ] 阅读器在浅色主题下打开设置弹层，弹层是深色
- [ ] 页码在拖动进度条时不左右跳动（tnum 生效）
- [ ] 启动图标在桌面、设置-应用列表、最近任务里显示正常，Android 13+ 主题图标正常

**功能回归（一个都不能坏）**
- [ ] 三种排版切换后滚动位置保留；从章节返回相册停在原位
- [ ] 多根目录分组、根目录下拉切换、管理根目录入口
- [ ] 搜索 + 标签 AND/OR 筛选；从详情页点标签跳回首页自动筛选
- [ ] 收藏/取消/归类、分类新建/重命名/删除
- [ ] 预览页长按拖选（含边缘自动滚动）、批量删除到回收站
- [ ] 阅读器：两种版式、双指缩放、音量键翻页、方向锁定、进度条松手跳转、上/下一章、页码角标开关、背景色切换
- [ ] 删除相册：量级显示、移到回收站、直接删除二次确认、进度取消、无写权限补授权
- [ ] 回收站恢复/永久删除/清空；扫描三行进度在动；扫描问题横幅可关闭、可“查看全部”
- [ ] 1000+ 相册时首页滑动无明显掉帧（对比 0.8.2，应该更流畅，因为每格少一张缩略图）

---

## 11. 建议施工顺序（最终仍一次出包）

1. `Theme.kt` + `Tokens.kt` + 图标 + 字符串 → 编译通过
2. `ui/components/` 全部组件 + Preview
3. 首页（相册 + 收藏 + Dock）
4. 详情页 + 预览页
5. 阅读器浮层
6. 引导页 / 根目录 / 回收站 / 弹层 / 对话框
7. 接入插图与启动图标
8. 按 §10 验收 → 出 0.9.0 debug APK，同步更新 `README.md` 里涉及界面描述的段落（如“右上角星标收藏”“顶栏垃圾桶”）和 `HANDOFF.md` 版本号
