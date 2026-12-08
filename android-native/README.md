# 拾页 2.1 · 原生 Android

这是拾页 2.1 的 Android 工程。它**不包含 WebView、HTML、CSS 或 JavaScript**，界面全部由 Android 框架 View 与自定义绘制组成。

## 产物

```text
dist/Shiyue-2.1.0.apk
8,692,972 bytes
SHA-256 deb68adf030ef9bb86dbe6fa29b758a6105a7a8b747da93836d5cc20fd72e740
package: com.shiyue.reader
versionCode: 3
versionName: 2.1.0
minSdkVersion: 26
targetSdkVersion: 34
signature SHA-1: 346af72c7f7ea4fcb55b2cd3a87f22bfcc777552
```

## 依赖

- JDK 17 或 21
- Android SDK：`build-tools` 34+、`platforms/android-34+`
- Python 3.10+

不需要 Gradle、Node、Android Studio 插件或第三方 Java 库。

## 构建

在 `shiyue/` 下执行：

```bash
python android-native/build_apk.py
```

脚本会：

1. 用 `aapt2 compile/link` 编译资源与 manifest；
2. 用 `javac` 编译 `java/` 下的原生源码；
3. 把 class 文件打成一个 `classes.jar`，用 `d8` 生成 `classes.dex`；
4. 将 dex 写入 APK；
5. 用本地 keystore 做 zipalign + apksigner；
6. 生成 SHA-256。

脚本还会在构建前检查 `assets/` 中没有 `.html/.css/.js/.mjs/.webmanifest`，并检查 Java 源码没有引入 `android.webkit`。

## 结构

```text
AndroidManifest.xml
assets/library.json              离线书库（12 本 / 71 章）
assets/fonts/                    Noto Serif SC Regular + SIL OFL 1.1
java/com/shiyue/reader/
  MainActivity.java              单 Activity、原生页面栈、安全区、导入 picker
  Screen.java                    页面基类
  HomeScreen / DiscoverScreen / SearchScreen / BookScreen
  ProfileScreen / SourcesScreen  书架、发现、搜索、详情、我的、书源
  ReaderScreen.java              沉浸阅读器、目录、设置、计时
  AppState / Repo / Book / ...   本地状态、内容模型、导入书籍私有文件
  SourceEngine / Html / Source   JSON / HTML / Legado 子集解析
  Importer.java                  TXT / EPUB → 章节与正文
  Theme / Ui / Motion / Glyph    token、原生控件、缓动、手绘图标
  CoverView / BrandMarkView      代码绘制封面与品牌标记
res/                             主题、颜色、启动图标
build_apk.py                     Gradle-free 构建
```

## 原生实现要点

- **单 Activity**：页面是 `FrameLayout` 子类，显式维护返回栈，系统 Back 和屏幕返回按钮走同一条路径。
- **Edge-to-edge**：顶部状态栏、底部手势区、刘海、IME 都由 `WindowInsets` 计算；手机底栏和平板侧栏不会压住内容。
- **自适应**：`screenWidthDp >= 720` 使用侧边导航栏；`>= 1000` 的宽屏使用双栏详情/我的；阅读器限制正文宽度。
- **主题**：`values-night` + 原生调色板；阅读器另有四套纸张主题，和 app 深浅色相互独立。
- **字体**：界面用系统 Noto Sans CJK；阅读器内置 Noto Serif SC Regular，避免不同厂商设备把中文正文回退成黑体。OFL 文本随包。
- **动效**：`PathInterpolator` 自定义 ease-out / drawer 曲线；按压缩放 0.97（100ms），输入/页面 180–240ms，底部面板 300ms；系统「移除动画」时降级为淡入或直切。
- **图标**：`Glyph.java` 用统一 24×24 笔画手绘，不使用 emoji 或系统菜单图标。
- **封面**：`CoverView` 用 Canvas 绘制，不下载图片、不需要封面占位图；每本书根据 id 决定配色与几何版式。

## 本地书籍导入

- 入口：书架右上角「导入」、我的 → 本地导入。
- 文件选择器使用 `ACTION_OPEN_DOCUMENT`，不需要存储权限。
- **TXT**：BOM / UTF-8 / UTF-16 / GB18030 解码；按「第 X 章 / 回 / 卷 / 节」「序章 / 楔子 / 番外」等标题分章，没有标题时作为「全文」；文件名支持「书名 - 作者」。
- **EPUB**：ZipInputStream 读 `META-INF/container.xml` → OPF manifest/spine → XHTML 正文；`dc:title` / `dc:creator` 作为元数据；忽略图片、样式、脚本和远程资源；会去掉正文开头与章节标题重复的一行。
- 限制：单文件 40 MB，解压后 70 MB；不支持 PDF/MOBI/AZW3/DRM。
- 持久化：书籍 JSON（含章节正文）写入应用私有目录 `files/imported/`，`SharedPreferences` 只保存导入 key；删除书籍时一并删除进度与书签。
- 导入后进入详情页，并可在书架「本地」筛选、搜索和阅读。

## 书源

支持：

- shiyue 原生 JSON 源：`search` / `detail` / `toc` / `content`；
- shiyue HTML 源：内置一个容错 HTML 树和 CSS 子集选择器；
- Legado 基础字段：`bookSourceName`、`searchUrl`、`ruleSearch`、`ruleToc`、`ruleContent` 等；
- 导入方式：粘贴、剪贴板、系统文件选择器。

限制：

- 不执行 `@js:`、`<js>` 或任何书源脚本；
- 不支持复杂 XPath、登录、Cookie 签名流程；
- 网络请求只允许 http(s)，超时 12s/18s，响应上限 6MB。

## 签名

使用 `keystore/shiyue-release.jks` 自签名，方便侧载升级。该证书只用于本地演示与个人安装，不适合应用商店分发。2.1 不读取 1.0 WebView 版本的 localStorage，升级后旧书架进度、书签和书源需要重新导入。

## 本版验证状态

已完成：

- `aapt2` 资源编译、`javac` 编译、D8、zipalign、v2/v3 签名；
- D8 输入改为单个 classes.jar，避免 Windows 命令行长度上限；
- 旧 APK 与新 APK 证书 SHA-1 一致，可覆盖升级；
- 选中 Android Lint 检查（API、权限、资源、内容描述、点击可访问性、硬编码文本、回收等）：No issues found；
- APK 内容检查：无 HTML/CSS/JS/WebManifest，无 WebView；
- 构建脚本原生资产守门；
- Android 15 模拟器实测：手机 1080×1920 / 420 dpi、平板 1600×2560 / 320 dpi，覆盖书架、发现、搜索、详情、阅读器、目录、设置、我的、书源、TXT/EPUB 导入、深色模式、1.3× 字体；平板横屏 2560×1600 双栏详情；
- 本地导入实测：中文文件名 TXT → 书名/作者解析、3 章；EPUB → `dc:title`/`dc:creator`、2 个 spine 章节；重启后仍保留；本地筛选、搜索、阅读、删除通过；
- 本地 HTTP 测试书源（adb reverse）完成搜索 → 详情 → 目录 → 正文全流程；
- JVM 规则引擎测试：导入、搜索 2 条、详情 3 章、正文提取与段落分隔通过。

剩余风险：

- 未覆盖真机厂商字体/系统栏差异，仍建议在目标手机安装后检查一次；
- 外部书源真实可用性取决于站点结构，需用户用「测试连接」验证；
- TXT 章节识别是启发式规则，极端排版可能需要手动整理；
- 没有自动化 UI 回归套件；截图与人工验收记录见 `../docs/native-qa.md`。
