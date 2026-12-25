# 换电脑继续做「卷阅」— 交接说明

这份文件是给我（或另一台机器上的我）看的。读完这页，即使没有对话记录也能接着干。

---

## 1. 现状

- 工程：`AlbumFlow/`，单模块 `:app`，包名 `com.albumflow`，应用名「卷阅」
- 版本：**0.8.1**，`versionCode 17`
- 产物：`app/build/outputs/apk/debug/app-debug.apk`（约 12.3 MB）
- 数据库：Room **version 5**，六张表 + `trash_items` = 七张；迁移链 2→3→4→5 都是手写 Migration，覆盖安装不清库
- 已完成的大功能：SAF 多根目录扫描、相册/章节浏览、长条+单张两种阅读版式（含整列缩放）、收藏与分类、搜索、排序、三种排版、删除到回收站（30 天）、删除整个相册、扫描诊断

## 2. 在这台机器上怎么构建

```powershell
$ws='D:\HuaweiMoveData\Users\Admin\Documents\deepseek-harness\default-workspace'
$env:GRADLE_USER_HOME = Join-Path $ws '.gradle-home'          # 沙箱不许写 C:\Users\Admin\.gradle
$env:JAVA_HOME        = 'C:\Users\Admin\.jdks\temurin-17.0.21'
$env:ANDROID_HOME     = 'D:\Android\Sdk'
$env:ANDROID_SDK_ROOT = 'D:\Android\Sdk'
& 'D:\Android\gradle\gradle-8.9\bin\gradle.bat' -p (Join-Path $ws 'AlbumFlow') `
    assembleDebug --no-daemon --no-watch-fs --console=plain
```

换机器后要改的只有三个路径（JDK / SDK / gradle），另外 `AlbumFlow/local.properties` 里的 `sdk.dir` 要指向新机器的 SDK。

已知的两个环境坑：

1. `local.properties` / `build.gradle.kts` **不能被写成 UTF-8 带 BOM**，否则 Gradle 报 `SDK location not found` 或解析失败。写文件时用 `UTF8Encoding($false)`，或者干脆用编辑器工具而不是 PowerShell 的 `Set-Content -Encoding UTF8`。
2. Kotlin 编译守护进程在某些沙箱里起不来（`AccessDeniedException: ...\kotlin\daemon\...`）。`gradle.properties` 里已经写了 `kotlin.compiler.execution.strategy=in-process` 规避。

## 3. 代码地图

```
app/src/main/java/com/albumflow/
├── data/db/          Entities / Daos / AlbumDatabase（含 MIGRATION_2_3、3_4、4_5）
├── data/saf/         SafScanner：批量列子项、读宽高、删文档
├── data/scan/        ScanManager：多根逐棵扫，扫完一个相册写一个相册
├── data/repo/        AlbumRepository：唯一的数据门面
├── data/trash/       TrashStore：回收站（复制→记 pending→删原件→markReady）
├── data/thumb/       ThumbCache：WebP 缩略图磁盘缓存 + LRU
├── data/settings/    SettingsStore：主题 / 排序 / 排版 / 阅读版式
├── debug/            Diagnostics：崩溃文件 + 扫描轨迹
├── domain/           NaturalOrder、AlbumSorter
└── ui/               albums / chapters / preview / reader / favorites / roots / trash / common
```

## 4. 几条不能违反的设计约束

- **网格与封面绝不解码原图**。没有缩略图就显示灰块，后台生成后替换。这是用户明确要求的第一优先级。
- **扫描与删除共用 `MediaLock.mutex`**。扫描拿到旧快照会把刚删的行写回。
- **清扫按根做**：`DELETE ... WHERE rootTreeUri = :root AND scanId != :scanId`。全局清扫会在扫第二棵树时删光第一棵。
- **读不到的树一行都不删**（SD 卡拔掉 / 授权失效），只报 `ROOT_UNAVAILABLE`。
- **删除必须在 IO 线程**。`SafScanner.deleteDocument` 已经自带 `withContext(IO)`，别在别处再退化成 Main。
- **改写源码用 edit/write 工具**。曾用 PowerShell 读写 `ReaderScreen.kt`，UTF-8 中文注释被按 GBK 解码成乱码、行被合并，只能整文件重写。

## 5. 用户偏好（多次确认过）

- 只要 **debug APK**，自己装
- 界面**全中文**
- 破坏性操作要**二次确认**，并且先报量级（`12 章 · 486 张 · 1.2 GB`）
- 提出方案时**先说清楚代价和坑**，别只报喜
- 改动要**一次出**（不要拆成多个中间版本让他反复装）

## 6. 待办 / 已知问题

- 扫描到三分钟闪退：0.8.1 已把"攒到最后一次性写"改成"一个相册一个事务"，但**尚未被用户验证**。若仍复现，要用户从设置菜单「导出诊断文件」拿 `crash-*.txt` + `scan-trace.txt`。
- 待验证项：从章节返回相册是否停在原位、单根重扫是否只动那一棵、直接删除是否不再卡死、扫描三行进度是否在动。
- 可做未做：根目录离线标记、收藏分类多选与排序、放大后按原始分辨率重解码、批量整理散图、WorkManager 后台增量扫描。

## 7. 换电脑后怎么恢复"对话"

代码是 `AlbumFlow/` 整个目录，拷走即可（排除 `build/`、`.gradle`、`.idea`、`.kotlin`）。

对话本身在 DSH 的会话库里：

```
C:\Users\Admin\.dsh\sessions\--D-HuaweiMoveData-Users-Admin-Documents-deepseek-harness-default-workspace--\session-<uuid>\
```

目录名是把工作区的**绝对路径**里的 `:` `\` 换成 `-` 得到的。要让旧会话在新机器上被识别，工作区必须放在**完全相同的绝对路径**，或者把那个目录名改成新机器上对应的编码。会话文件是 `session.v4.jsonl`，纯文本。

更稳的做法：不迁会话，把这份 `HANDOFF.md` 和新机器上的我一起看一遍，然后从"待办"接着做。
