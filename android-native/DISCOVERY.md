# 发现页书源配置

发现页展示用户启用的书源，通过顶部标签切换。每个书源提供自己的榜单，保持网站返回的顺序；支持刷新、分栏目重试和分页，不使用随机本地书籍填充。

在现有拾页书源 JSON 顶层添加 `explore` 数组（也支持单个对象）：

```json
"explore": [
  {
    "title": "热门",
    "url": "{{baseUrl}}/rank?page={{page}}",
    "list": ".book",
    "fields": {
      "name": "a.title@text",
      "bookUrl": "a.title@href",
      "author": ".author@text",
      "cover": "img@src",
      "intro": ".intro@text"
    }
  }
]
```

上面是字段示例，地址和选择器需要按实际网站填写，不能直接用作书源。可增加“推荐”“月榜”等多个栏目。JSON 接口书源沿用 `engine: "json"` 及搜索使用的字段路径规则。请求沿用书源 headers，链接支持相对地址。只有 URL 包含 `{{page}}` 的栏目才显示“加载更多”；空页或整页重复时停止。

Legado 导入支持静态 `exploreUrl`（`标题::地址`，多项使用 `&&` 或换行分隔，以及 `[{"title":"热门","url":"..."}]`）配合 `ruleExplore`。旧书源需重新导入才能转换发现配置。不执行动态 JavaScript，也不直接兼容 Venera JS 插件。

实现参考 Venera 的发现页设计：书源提供栏目、分块加载、刷新、分页。参考文件为 `lib/pages/explore_page.dart` 和 `lib/foundation/comic_source/parser.dart`；本项目实现为原生 Java 和声明式 JSON 规则。
