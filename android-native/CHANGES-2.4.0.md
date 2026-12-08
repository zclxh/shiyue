# 2.4.0

书源添加流程参考 Venera 的公开界面与列表协议，使用原生 Java 独立实现，未复制其 Dart 代码。

- 书源页顶部可直接填写 URL 添加，下方提供书源列表、配置文件、粘贴配置和帮助。
- 用户自行设置列表地址，不预置列表。支持 JSON 数组条目：name、url 或相对 filename，及可选 version、description。
- GitHub blob 文件链接自动转为 raw 内容地址。
- URL 来源持久化；详情页支持从原链接更新。更新失败或取消保留原配置；重复导入保留启停状态。
- 支持拾页/Legado JSON，不支持 Venera 的 JavaScript 漫画插件。列表中的版本只展示，不自动比较版本或后台更新。

参考：https://github.com/venera-app/venera/blob/master/lib/pages/comic_source_page.dart
协议：https://github.com/venera-app/venera/blob/master/doc/comic_source.md
