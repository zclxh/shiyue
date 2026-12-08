package com.shiyue.reader;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Transparent source management: inspect, import, test, disable, delete. */
public final class SourcesScreen extends Screen {
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ScrollView scroller;
    private LinearLayout page;
    private EditText sourceUrlInput;

    public SourcesScreen(MainActivity app) {
        super(app);
    }

    @Override
    public int navId() {
        return app.currentTabId();
    }

    @Override
    protected void build() {
        scroller = Ui.scroll(app, theme);
        page = pageColumn();
        scroller.addView(page, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        addView(scroller, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        page(page, 10, 36);
        populate();
    }

    @Override
    public void onShown() {
        if (page != null) populate();
    }

    private void populate() {
        page.removeAllViews();
        LinearLayout top = Ui.row(app);
        top.setMinimumHeight(Ui.dp(app, 52));
        top.addView(Ui.iconButton(app, theme, Glyph.Type.BACK, 22f, "返回", v -> app.back()));
        TextView heading = Ui.black(app, "书源", 30f, theme.ink);
        heading.setLetterSpacing(-0.03f);
        heading.setPadding(Ui.dp(app, 6), 0, 0, 0);
        top.addView(heading, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(Ui.iconButton(app, theme, Glyph.Type.PLUS, 22f, "添加书源", v -> {
            scroller.smoothScrollTo(0, 0);
            sourceUrlInput.requestFocus();
            MainActivity.showKeyboard(sourceUrlInput);
        }));
        page.addView(top);
        TextView intro = Ui.sans(app, "自行添加书源配置，或通过书源列表选择安装。",
                13f, theme.ink2, 1.55f);
        intro.setPadding(0, Ui.dp(app, 14), 0, Ui.dp(app, 22));
        page.addView(intro);
        buildAddPanel();

        LinearLayout customHeader = Ui.row(app);
        customHeader.setPadding(0, Ui.dp(app, 24), 0, 0);
        TextView customTitle = Ui.bold(app, "自定义", 22f, theme.ink);
        customHeader.addView(customTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView count = Ui.sansMedium(app, state.sources().size() + " 个", 12f, theme.ink2);
        customHeader.addView(count);
        page.addView(customHeader);
        List<Source> sources = state.sources();
        if (sources.isEmpty()) {
            TextView empty = Ui.sans(app, "还没有自定义书源。添加一个 JSON 规则，搜索就会多一个来源。",
                    13f, theme.ink2, 1.6f);
            empty.setPadding(0, Ui.dp(app, 12), 0, Ui.dp(app, 18));
            page.addView(empty);
            TextView add = Ui.button(app, theme, "粘贴配置", Ui.ButtonStyle.ACCENT, v -> showImportSheet());
            page.addView(add, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(app, 52)));
        } else {
            page.addView(Ui.divider(app, theme.line));
            for (Source source : sources) addSourceRow(source);
        }
        TextView footnote = Ui.sans(app, "按当前顺序搜索启用的书源。失败会保留在搜索结果里，方便修正规则。",
                11f, theme.ink3, 1.5f);
        footnote.setPadding(0, Ui.dp(app, 28), 0, 0);
        page.addView(footnote);
    }

    private void addSourceRow(Source source) {
        LinearLayout row = Ui.row(app);
        row.setPadding(0, Ui.dp(app, 10), 0, Ui.dp(app, 10));
        row.setClickable(true);
        row.setFocusable(true);
        row.setContentDescription(source.name + "，点击查看书源详情");
        Ui.installPress(row, false);
        FrameLayout icon = new FrameLayout(app);
        icon.setBackground(Ui.rounded(app, source.enabled ? theme.deep : theme.surfaceAlt, 12));
        TextView initial = Ui.bold(app, source.icon == null || source.icon.isEmpty() ? "源" : source.icon,
                16f, source.enabled ? theme.onDeep : theme.ink2);
        initial.setGravity(Gravity.CENTER);
        icon.addView(initial, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(app, 48), Ui.dp(app, 48)));
        LinearLayout copy = Ui.column(app);
        copy.setPadding(Ui.dp(app, 13), 0, Ui.dp(app, 8), 0);
        TextView name = Ui.bold(app, source.name, 16f, theme.ink);
        name.setMaxLines(1);
        name.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(name);
        String status = source.host() + " · " + source.typeLabel();
        if (!source.warnings.isEmpty()) status += " · " + source.warnings.size() + " 个提示";
        TextView desc = Ui.sans(app, status, 11.5f, theme.ink2);
        desc.setMaxLines(1);
        desc.setEllipsize(TextUtils.TruncateAt.END);
        desc.setPadding(0, Ui.dp(app, 3), 0, 0);
        copy.addView(desc);
        row.addView(copy, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        ToggleSwitch toggle = new ToggleSwitch(app, theme, source.enabled, null);
        toggle.setOnTouchListener((v, event) -> {
            // Let the switch handle its own click without opening the row sheet.
            v.getParent().requestDisallowInterceptTouchEvent(true);
            return false;
        });
        toggle.setOnClickListener(v -> {
            boolean next = !source.enabled;
            state.setSourceEnabled(source.id, next);
            toggle.setChecked(next, true);
            source.enabled = next;
            app.showSnackbar(next ? "已启用「" + source.name + "」" : "已停用「" + source.name + "」");
        });
        FrameLayout toggleHost = new FrameLayout(app);
        toggleHost.addView(toggle, new FrameLayout.LayoutParams(Ui.dp(app, 48), Ui.dp(app, 30), Gravity.CENTER));
        row.addView(toggleHost, new LinearLayout.LayoutParams(Ui.dp(app, 48), Ui.dp(app, 48)));
        row.setOnClickListener(v -> showSourceSheet(source));
        page.addView(row);
        page.addView(Ui.divider(app, theme.line));
    }

    private EditText urlField(String hint) {
        EditText field = new EditText(app);
        field.setSingleLine(true);
        field.setTextSize(14f);
        field.setTextColor(theme.ink);
        field.setHintTextColor(theme.ink3);
        field.setHint(hint);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        field.setPadding(Ui.dp(app, 12), 0, Ui.dp(app, 12), 0);
        field.setBackground(Ui.outlined(app, theme.surface, theme.line, 1, 12));
        return field;
    }

    private void buildAddPanel() {
        page.addView(Ui.bold(app, "添加书源", 22f, theme.ink));
        LinearLayout row = Ui.row(app);
        row.setPadding(0, Ui.dp(app, 12), 0, Ui.dp(app, 10));
        sourceUrlInput = urlField("URL · 书源配置链接");
        row.addView(sourceUrlInput, new LinearLayout.LayoutParams(0, Ui.dp(app, 50), 1f));
        row.addView(Ui.button(app, theme, "添加", Ui.ButtonStyle.PRIMARY,
                v -> installUrl(sourceUrlInput.getText().toString(), null)));
        sourceUrlInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        sourceUrlInput.setOnEditorActionListener((v, action, event) -> {
            if (action != android.view.inputmethod.EditorInfo.IME_ACTION_GO) return false;
            installUrl(sourceUrlInput.getText().toString(), null);
            return true;
        });
        page.addView(row);
        LinearLayout first = Ui.row(app);
        addAction(first, "书源列表", v -> showCatalog());
        addAction(first, "配置文件", v -> app.pickSourceFile((text, error) -> {
            if (error != null) { app.showSnackbar(error); return; }
            if (text != null) importFileText(text);
        }));
        page.addView(first);
        LinearLayout second = Ui.row(app);
        second.setPadding(0, Ui.dp(app, 8), 0, 0);
        addAction(second, "粘贴配置", v -> showImportSheet());
        addAction(second, "帮助", v -> showHelp());
        page.addView(second);
    }

    private void addAction(LinearLayout row, String label, View.OnClickListener click) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, Ui.dp(app, 46), 1f);
        if (row.getChildCount() > 0) params.leftMargin = Ui.dp(app, 8);
        row.addView(Ui.button(app, theme, label, Ui.ButtonStyle.SECONDARY, click), params);
    }

    private void saveImported(SourceEngine.ImportResult result) {
        for (Source source : result.sources) {
            Source old = state.source(source.id);
            if (old != null) {
                source.enabled = old.enabled;
                if (source.importUrl.isEmpty()) source.importUrl = old.importUrl;
            }
            state.addSource(source);
        }
    }

    private String importMessage(SourceEngine.ImportResult result) {
        return "已添加或更新 " + result.sources.size() + " 个书源"
                + (result.errors.isEmpty() ? "" : " · " + result.errors.size() + " 项无法导入");
    }

    private void importFileText(String text) {
        final Sheet sheet = new Sheet(app, theme);
        LinearLayout body = Sheet.body(app);
        TextView status = Ui.sans(app, "正在读取配置…", 14f, theme.ink);
        body.addView(status);
        sheet.setContent(body);
        app.showSheet(sheet);
        EXECUTOR.submit(() -> {
            try {
                SourceEngine.ImportResult result = SourceEngine.importSources(text);
                MAIN.post(() -> {
                    if (!sheet.isShowing() || app.isDestroyed()) return;
                    saveImported(result);
                    sheet.dismiss();
                    populate();
                    app.showSnackbar(importMessage(result));
                });
            } catch (Exception error) {
                MAIN.post(() -> { if (sheet.isShowing()) status.setText(error.getMessage()); });
            }
        });
    }

    private void installUrl(String rawUrl, Source update) {
        final String url;
        try { url = SourceLinks.resolve(rawUrl, ""); }
        catch (Exception error) { app.showSnackbar(error.getMessage()); return; }
        MainActivity.hideKeyboard(this);
        Sheet sheet = new Sheet(app, theme);
        LinearLayout body = Sheet.body(app);
        body.addView(Ui.bold(app, update == null ? "添加书源" : "更新书源", 22f, theme.ink));
        TextView status = Ui.sans(app, "正在下载并检查配置…", 13f, theme.ink2);
        status.setPadding(0, Ui.dp(app, 16), 0, Ui.dp(app, 16));
        body.addView(status);
        body.addView(Ui.button(app, theme, "取消", Ui.ButtonStyle.SECONDARY, v -> sheet.dismiss()));
        sheet.setContent(body);
        app.showSheet(sheet);
        EXECUTOR.submit(() -> {
            try {
                SourceEngine.ImportResult result = SourceEngine.importSourcesUrl(url);
                if (update != null) {
                    Source replacement = null;
                    for (Source candidate : result.sources) if (candidate.id.equals(update.id)) replacement = candidate;
                    if (replacement == null) throw new Exception("配置中没有找到原书源，已保留旧配置。请通过添加入口重新导入。");
                    result.sources.clear();
                    result.sources.add(replacement);
                }
                MAIN.post(() -> {
                    if (!sheet.isShowing() || app.isDestroyed()) return;
                    saveImported(result);
                    sheet.dismiss();
                    populate();
                    app.showSnackbar(importMessage(result));
                });
            } catch (Exception error) {
                MAIN.post(() -> {
                    if (sheet.isShowing()) { status.setTextColor(theme.danger); status.setText(error.getMessage()); }
                });
            }
        });
    }

    private void showCatalog() {
        Sheet sheet = new Sheet(app, theme);
        LinearLayout body = Sheet.body(app);
        body.addView(Ui.bold(app, "书源列表", 22f, theme.ink));
        TextView hint = Ui.sans(app, "填写自己的 index.json 链接，加载后逐项添加。", 12f, theme.ink2);
        hint.setPadding(0, Ui.dp(app, 8), 0, Ui.dp(app, 12));
        body.addView(hint);
        EditText address = urlField("书源列表 URL");
        address.setText(app.getPreferences(Context.MODE_PRIVATE).getString("sourceCatalogUrl", ""));
        body.addView(address, new LinearLayout.LayoutParams(-1, Ui.dp(app, 50)));
        TextView status = Ui.sans(app, "", 12f, theme.ink2);
        body.addView(status);
        LinearLayout entries = Ui.column(app);
        TextView load = Ui.button(app, theme, "加载列表", Ui.ButtonStyle.PRIMARY, null);
        body.addView(load, new LinearLayout.LayoutParams(-1, Ui.dp(app, 48)));
        body.addView(entries);
        load.setOnClickListener(v -> {
            final String url;
            try { url = SourceLinks.resolve(address.getText().toString(), ""); }
            catch (Exception error) { status.setText(error.getMessage()); return; }
            load.setEnabled(false);
            address.setEnabled(false);
            entries.removeAllViews();
            status.setText("正在加载…");
            MainActivity.hideKeyboard(address);
            EXECUTOR.submit(() -> {
                try {
                    List<SourceEngine.CatalogEntry> items = SourceEngine.loadCatalog(url);
                    MAIN.post(() -> {
                        if (!sheet.isShowing() || app.isDestroyed()) return;
                        load.setEnabled(true);
                        address.setEnabled(true);
                        app.getPreferences(Context.MODE_PRIVATE).edit().putString("sourceCatalogUrl", url).apply();
                        status.setText(items.isEmpty() ? "列表为空" : items.size() + " 个配置 · 点击添加");
                        for (SourceEngine.CatalogEntry item : items) {
                            LinearLayout entry = Ui.column(app);
                            entry.setPadding(0, Ui.dp(app, 16), 0, Ui.dp(app, 8));
                            entry.addView(Ui.bold(app, item.name + (item.version.isEmpty() ? "" : " · " + item.version), 16f, theme.ink));
                            if (!item.description.isEmpty()) entry.addView(Ui.sans(app, item.description, 12f, theme.ink2));
                            boolean installed = false;
                            for (Source source : state.sources()) if (item.url.equals(source.importUrl)) installed = true;
                            entry.addView(Ui.button(app, theme, installed ? "重新导入" : "添加", Ui.ButtonStyle.SECONDARY,
                                    button -> installUrl(item.url, null)));
                            entries.addView(entry);
                        }
                    });
                } catch (Exception error) {
                    MAIN.post(() -> {
                        if (!sheet.isShowing()) return;
                        load.setEnabled(true); address.setEnabled(true); status.setText(error.getMessage());
                    });
                }
            });
        });
        sheet.setContent(body);
        app.showSheet(sheet);
    }

    private void showHelp() {
        Sheet sheet = new Sheet(app, theme);
        LinearLayout body = Sheet.body(app);
        body.addView(Ui.bold(app, "添加书源帮助", 22f, theme.ink));
        TextView help = Ui.sans(app, "URL：填写直接返回书源 JSON 的链接，也支持 GitHub 文件页面链接。\n\n配置文件：选择拾页或 Legado JSON。\n\n书源列表：填写自己的 index.json，每项包含 name、url（或相对路径 filename），可附 version、description。列表仅用于浏览，不会自动添加所有书源。\n\n更新：通过 URL 添加后，可在书源详情中从原链接更新；失败会保留原配置。\n\nVenera 的 JavaScript 漫画插件与本应用不兼容。这里使用小说 JSON 规则，不支持登录脚本和付费章节解锁。", 13f, theme.ink2, 1.6f);
        help.setPadding(0, Ui.dp(app, 16), 0, 0);
        body.addView(help);
        sheet.setContent(body);
        app.showSheet(sheet);
    }

    private void showImportSheet() {
        Sheet sheet = new Sheet(app, theme);
        LinearLayout body = Sheet.body(app);
        TextView title = Ui.bold(app, "添加书源", 22f, theme.ink);
        body.addView(title);
        TextView hint = Ui.sans(app, "粘贴书源 JSON 或 http(s) 链接，也可以选择文件。链接需直接返回 shiyue / Legado 书源 JSON。",
                12f, theme.ink2, 1.5f);
        hint.setPadding(0, Ui.dp(app, 6), 0, Ui.dp(app, 14));
        body.addView(hint);
        EditText input = new EditText(app);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12.5f);
        input.setTextColor(theme.ink);
        input.setHintTextColor(theme.ink3);
        input.setHint("https://example.com/sources.json\n\n或粘贴书源 JSON");
        input.setTypeface(theme.sans);
        input.setBackground(Ui.outlined(app, theme.surface, theme.lineStrong, 1.1f, 14));
        input.setPadding(Ui.dp(app, 12), Ui.dp(app, 12), Ui.dp(app, 12), Ui.dp(app, 12));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(6);
        input.setMaxLines(9);
        input.setLineSpacing(0, 1.35f);
        body.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(app, app.isExpanded ? 184 : 150)));
        TextView error = Ui.sans(app, "", 12f, theme.danger, 1.45f);
        error.setPadding(0, Ui.dp(app, 8), 0, 0);
        error.setVisibility(View.GONE);
        body.addView(error);
        LinearLayout pasteRow = Ui.row(app);
        TextView paste = Ui.button(app, theme, "粘贴", Ui.ButtonStyle.SECONDARY, v -> {
            ClipboardManager clipboard = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null || !clipboard.hasPrimaryClip()) {
                app.showSnackbar("剪贴板是空的");
                return;
            }
            ClipData clip = clipboard.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                app.showSnackbar("剪贴板是空的");
                return;
            }
            CharSequence text = clip.getItemAt(0).coerceToText(getContext());
            if (text == null || text.length() == 0) {
                app.showSnackbar("剪贴板没有文字");
                return;
            }
            input.setText(text);
            input.setSelection(input.length());
        });
        LinearLayout.LayoutParams pasteParams = new LinearLayout.LayoutParams(
                0, Ui.dp(app, 48), 1f);
        pasteRow.addView(paste, pasteParams);
        TextView file = Ui.button(app, theme, "文件", Ui.ButtonStyle.SECONDARY, v -> {
            MainActivity.hideKeyboard(input);
            app.pickSourceFile((text, fileError) -> {
                if (fileError != null) {
                    error.setVisibility(View.VISIBLE);
                    error.setText(fileError);
                    return;
                }
                if (text == null) return;
                input.setText(text);
                input.setSelection(input.length());
                error.setVisibility(View.GONE);
            });
        });
        LinearLayout.LayoutParams fileParams = new LinearLayout.LayoutParams(
                0, Ui.dp(app, 48), 1f);
        fileParams.leftMargin = Ui.dp(app, 8);
        pasteRow.addView(file, fileParams);
        TextView importButton = Ui.button(app, theme, "导入", Ui.ButtonStyle.PRIMARY, v -> {
            String raw = input.getText().toString().trim();
            if (raw.isEmpty()) {
                error.setVisibility(View.VISIBLE);
                error.setText("请输入书源 URL、粘贴 JSON 或选择文件。");
                return;
            }
            v.setEnabled(false);
            input.setEnabled(false);
            error.setVisibility(View.VISIBLE);
            error.setTextColor(theme.ink2);
            error.setText("正在读取书源…");
            MainActivity.hideKeyboard(input);
            EXECUTOR.submit(() -> {
                try {
                    SourceEngine.ImportResult result = raw.startsWith("http://") || raw.startsWith("https://")
                            ? SourceEngine.importSourcesUrl(raw) : SourceEngine.importSources(raw);
                    MAIN.post(() -> {
                        if (app.isFinishing() || app.isDestroyed() || !sheet.isShowing()) return;
                        saveImported(result);
                        sheet.dismiss();
                        populate();
                        String message = "已添加 " + result.sources.size() + " 个书源";
                        if (!result.errors.isEmpty()) message += " · " + result.errors.size() + " 个失败";
                        app.showSnackbar(message);
                    });
                } catch (Exception exception) {
                    MAIN.post(() -> {
                        if (app.isFinishing() || app.isDestroyed() || !sheet.isShowing()) return;
                        v.setEnabled(true);
                        input.setEnabled(true);
                        error.setTextColor(theme.danger);
                        error.setText(exception.getMessage() == null ? "导入失败，请检查 URL 或 JSON。" : exception.getMessage());
                    });
                }
            });
        });
        LinearLayout.LayoutParams importParams = new LinearLayout.LayoutParams(
                0, Ui.dp(app, 48), 1f);
        importParams.leftMargin = Ui.dp(app, 8);
        pasteRow.addView(importButton, importParams);
        LinearLayout.LayoutParams pasteRowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pasteRowParams.topMargin = Ui.dp(app, 14);
        body.addView(pasteRow, pasteRowParams);
        sheet.setContent(body);
        app.showSheet(sheet);
        input.postDelayed(() -> {
            input.requestFocus();
            MainActivity.showKeyboard(input);
        }, 320);
    }

    private void showSourceSheet(Source source) {
        Sheet sheet = new Sheet(app, theme);
        LinearLayout body = Sheet.body(app);
        TextView title = Ui.bold(app, source.name, 22f, theme.ink);
        body.addView(title);
        TextView meta = Ui.sans(app, source.host() + " · " + source.typeLabel()
                + (source.enabled ? " · 已启用" : " · 已停用"), 12f, theme.ink2);
        meta.setPadding(0, Ui.dp(app, 6), 0, Ui.dp(app, 18));
        body.addView(meta);
        if (!source.importUrl.isEmpty()) {
            TextView origin = Ui.sans(app, "配置来源：" + source.importUrl, 11f, theme.ink2);
            origin.setTextIsSelectable(true);
            body.addView(origin);
            body.addView(Ui.button(app, theme, "从原链接更新", Ui.ButtonStyle.SECONDARY,
                    v -> installUrl(source.importUrl, source)), new LinearLayout.LayoutParams(-1, Ui.dp(app, 48)));
        }
        if (!source.description.isEmpty()) {
            TextView desc = Ui.sans(app, source.description, 13f, theme.ink2, 1.55f);
            body.addView(desc);
        }
        if (!source.warnings.isEmpty()) {
            LinearLayout warningBox = Ui.column(app);
            warningBox.setPadding(0, Ui.dp(app, 14), 0, 0);
            for (String warning : source.warnings) {
                TextView line = Ui.sans(app, "· " + warning, 11.5f, theme.ink2, 1.45f);
                line.setPadding(0, Ui.dp(app, 2), 0, 0);
                warningBox.addView(line);
            }
            body.addView(warningBox);
        }
        TextView testResult = Ui.sans(app, "", 12f, theme.ink2);
        testResult.setPadding(0, Ui.dp(app, 16), 0, 0);
        body.addView(testResult);
        LinearLayout testRow = Ui.row(app);
        TextView test = Ui.button(app, theme, "测试连接", Ui.ButtonStyle.SECONDARY, null);
        test.setOnClickListener(v -> {
            testResult.setText("正在连接…");
            test.setEnabled(false);
            EXECUTOR.submit(() -> {
                try {
                    int count = SourceEngine.test(source);
                    MAIN.post(() -> {
                        test.setEnabled(true);
                        testResult.setText(count > 0 ? "连接成功，搜索「书」得到 " + count + " 个结果。" : "连接成功，但「书」没有结果。");
                    });
                } catch (Exception exception) {
                    MAIN.post(() -> {
                        test.setEnabled(true);
                        testResult.setText("失败：" + (exception.getMessage() == null ? "网络错误" : exception.getMessage()));
                    });
                }
            });
        });
        testRow.addView(test, new LinearLayout.LayoutParams(
                0, Ui.dp(app, 48), 1f));
        TextView delete = Ui.button(app, theme, "删除", Ui.ButtonStyle.DANGER, v -> {
            sheet.dismiss();
            state.removeSource(source.id);
            populate();
            app.showSnackbar("书源已删除");
        });
        LinearLayout.LayoutParams deleteParams = new LinearLayout.LayoutParams(
                Ui.dp(app, 92), Ui.dp(app, 48));
        deleteParams.leftMargin = Ui.dp(app, 10);
        testRow.addView(delete, deleteParams);
        LinearLayout.LayoutParams testRowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        testRowParams.topMargin = Ui.dp(app, 10);
        body.addView(testRow, testRowParams);
        sheet.setContent(body);
        app.showSheet(sheet);
    }
}
