# 拾页 Shiyue

原生 Android 小说阅读应用，当前版本 **2.8.0**。使用 Java 和 Android View，无需 Gradle。

## 功能

- 导入本地 TXT / EPUB，自行添加 JSON 书源，支持 URL、文件及粘贴导入。
- 书架阅读卡片左右切换，最多五个位置指示点。
- 搜索本地书籍及已启用书源。
- 发现页按书源展示推荐、热门等栏目，支持刷新和分页；书源需提供对应规则。
- 平板双列阅读。
- 左右分页与上下滚动二选一，支持滑动跨章；左右模式按完整文字行分页。
- 多款中文字体及跟随系统字体，阅读设置在本机保存。
- 阅读页常驻书名、章节页码、时间和电量，避让摄像头及系统安全区域。

应用不预装书源，不包含摇一摇功能。书源兼容性及发现配置见 [发现页说明](android-native/DISCOVERY.md)。Venera 的 JavaScript 插件不能直接导入。

## 构建

需要 Python 3.10+、JDK 17/21 和 Android SDK（build-tools 34+、platforms/android-34+）。设置 `JAVA_HOME` 和 `ANDROID_SDK_ROOT`，然后执行：

```powershell
py android-native/build_apk.py
```

生成文件：`android-native/dist/Shiyue-2.8.0.apk`。

签名密钥不随源码上传。构建脚本在本地缺少密钥时创建密钥；使用新密钥生成的 APK 无法覆盖安装由其他密钥签名的旧版。发布时应妥善保管并复用自己的密钥。

## 验证

2.8.0 已通过独立阅读器编译、APK 构建及签名校验。此前已验证书源导入、发现解析、翻页边界及字体和阅读模式的设置保存；测试源码在 `android-native/tests/`，涉及 JSON 的测试需要 JVM 版 org.json 库。最新完整行分页和阅读页布局尚未完成实机验证。页码目前为本章页码。

## 参考

书源导入和发现页交互参考 [Venera](https://github.com/venera-app/venera)，本项目采用原生 Java 与声明式 JSON 规则实现。

## 许可证

[MIT](LICENSE)
