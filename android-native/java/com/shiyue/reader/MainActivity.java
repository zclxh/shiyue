package com.shiyue.reader;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** One native Activity. Screens are views; navigation is a small explicit back stack. */
public class MainActivity extends Activity {
    public Theme theme;
    public AppState state;
    public Repo repo;
    public boolean isExpanded;
    public boolean isWide;
    public FrameLayout overlay;
    public Sheet activeSheet;
    public ReaderScreen reader;
    public int topInset;
    public int bottomInset;
    public int leftInset;
    public int rightInset;
    public int imeBottom;

    private FrameLayout root;
    private FrameLayout contentHost;
    private FrameLayout navHost;
    private NavBars.Bottom bottomNav;
    private NavBars.Rail rail;
    private boolean chromeReady;
    private boolean keyboardOpen;
    private Screen current;
    private final Deque<Screen> backStack = new ArrayDeque<>();
    private int currentTab = NavBars.SHELF;
    private int contentWidthPx;
    private View snackbarView;
    private Runnable snackbarRemove;

    private String pendingBookKey;
    private String pendingReaderKey;
    private int pendingReaderChapter;
    private float pendingReaderFraction;
    private FilePickerCallback filePickerCallback;
    private LocalBookCallback localBookCallback;
    private static final int REQUEST_SOURCE_FILE = 0x61;
    private static final int REQUEST_BOOK_FILE = 0x62;
    private static final int MAX_LOCAL_BOOK_BYTES = 40 * 1024 * 1024;
    private static final ExecutorService IMPORT_EXECUTOR = Executors.newSingleThreadExecutor();

    public interface FilePickerCallback {
        void onResult(String text, String error);
    }

    public interface LocalBookCallback {
        void onResult(String name, Uri uri, String error);
    }

    private static final int NAV_HEIGHT_DP = 64;
    private static final int RAIL_WIDTH_DP = 88;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        theme = Theme.of(this);
        repo = Repo.get(this);
        state = AppState.get(this);
        isExpanded = Theme.isExpanded(this);
        isWide = Theme.isWide(this);
        contentWidthPx = getResources().getDisplayMetrics().widthPixels - (isExpanded ? Ui.dp(this, RAIL_WIDTH_DP) : 0);

        configureWindow();
        buildRoot();

        if (savedInstanceState != null) {
            currentTab = savedInstanceState.getInt("tab", NavBars.SHELF);
            pendingBookKey = savedInstanceState.getString("bookKey");
            pendingReaderKey = savedInstanceState.getString("readerKey");
            pendingReaderChapter = savedInstanceState.getInt("readerChapter", 0);
            pendingReaderFraction = savedInstanceState.getFloat("readerFraction", 0f);
        }

        root.post(() -> {
            ensureChrome();
            applyLayout();
            switchTab(currentTab, false);
            if (pendingBookKey != null) {
                Book book = state.resolve(pendingBookKey);
                if (book != null) {
                    openBook(book);
                    if (pendingReaderKey != null) {
                        root.post(() -> openReader(book, pendingReaderChapter, pendingReaderFraction));
                    }
                } else if (pendingReaderKey != null) {
                    pendingReaderKey = null;
                }
            }
        });
    }

    private void configureWindow() {
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(theme.navBg);
        if (Build.VERSION.SDK_INT >= 29) {
            getWindow().setNavigationBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 28) {
            getWindow().setNavigationBarDividerColor(Color.TRANSPARENT);
        }
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void buildRoot() {
        root = new FrameLayout(this);
        root.setBackgroundColor(theme.bg);

        contentHost = new FrameLayout(this);
        contentHost.setClipToPadding(false);
        root.addView(contentHost, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        navHost = new FrameLayout(this);
        root.addView(navHost, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        overlay = new FrameLayout(this);
        root.addView(overlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        root.setOnApplyWindowInsetsListener((view, insets) -> {
            readInsets(insets);
            if (chromeReady) applyLayout();
            return insets;
        });
        setContentView(root);
        if (Build.VERSION.SDK_INT >= 29) {
            getWindow().setNavigationBarContrastEnforced(false);
        }
        applyAppSystemBars();
    }

    private void readInsets(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= 30) {
            android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            topInset = bars.top;
            bottomInset = bars.bottom;
            leftInset = bars.left;
            rightInset = bars.right;
            if (insets.isVisible(WindowInsets.Type.ime())) {
                imeBottom = insets.getInsets(WindowInsets.Type.ime()).bottom;
            } else {
                imeBottom = 0;
            }
        } else {
            topInset = insets.getSystemWindowInsetTop();
            bottomInset = insets.getSystemWindowInsetBottom();
            leftInset = insets.getSystemWindowInsetLeft();
            rightInset = insets.getSystemWindowInsetRight();
            imeBottom = bottomInset > Ui.dp(this, 110) ? bottomInset : 0;
            if (imeBottom > 0) bottomInset = 0;
        }
        keyboardOpen = imeBottom > Ui.dp(this, 60);
    }

    private void ensureChrome() {
        if (chromeReady) return;
        chromeReady = true;
        if (isExpanded) {
            rail = new NavBars.Rail(this, theme, currentTab, topInset, bottomInset, this::switchTab);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    Ui.dp(this, RAIL_WIDTH_DP), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.START);
            params.leftMargin = leftInset;
            navHost.addView(rail, params);
        } else {
            bottomNav = new NavBars.Bottom(this, theme, currentTab, bottomInset, this::switchTab);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
            navHost.addView(bottomNav, params);
        }
    }

    private void applyLayout() {
        if (navHost == null) return;
        int width = root.getWidth() > 0 ? root.getWidth() : getResources().getDisplayMetrics().widthPixels;
        int railWidth = isExpanded ? Ui.dp(this, RAIL_WIDTH_DP) : 0;
        contentWidthPx = Math.max(1, width - leftInset - rightInset - railWidth);
        int bottomPad;
        if (keyboardOpen) {
            bottomPad = imeBottom;
        } else if (isExpanded) {
            bottomPad = bottomInset;
        } else {
            bottomPad = Ui.dp(this, NAV_HEIGHT_DP) + bottomInset;
        }
        contentHost.setPadding(leftInset + railWidth, topInset, rightInset, bottomPad);
        if (rail != null) {
            rail.setInsets(topInset, bottomInset);
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) rail.getLayoutParams();
            params.leftMargin = leftInset;
            rail.setLayoutParams(params);
        }
        if (bottomNav != null) {
            bottomNav.setBottomInset(bottomInset);
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) bottomNav.getLayoutParams();
            params.bottomMargin = 0;
            bottomNav.setLayoutParams(params);
        }
        boolean hideNav = keyboardOpen || reader != null;
        navHost.setVisibility(hideNav ? View.GONE : View.VISIBLE);
        overlay.setPadding(0, 0, 0, keyboardOpen ? imeBottom : 0);
        if (current != null) current.refreshPagePadding();
        if (activeSheet != null) activeSheet.setBottomInset(bottomInset);
    }

    public int contentWidth() {
        if (contentWidthPx > 0) return contentWidthPx;
        return getResources().getDisplayMetrics().widthPixels;
    }

    public int currentTabId() {
        return currentTab;
    }

    public Screen currentScreen() {
        return current;
    }

    public void switchTab(int id) {
        switchTab(id, true);
    }

    private void switchTab(int id, boolean animate) {
        if (reader != null) return;
        if (id < NavBars.SHELF || id > NavBars.SEARCH) id = NavBars.SHELF;
        hideKeyboard(getWindow().getDecorView());
        if (current != null && currentTab == id && backStack.isEmpty()) {
            navSelect(id);
            return;
        }
        currentTab = id;
        backStack.clear();
        Screen screen = createTab(id);
        replaceScreen(screen, animate);
        navSelect(id);
    }

    private Screen createTab(int id) {
        switch (id) {
            case NavBars.DISCOVER:
                return new DiscoverScreen(this);
            case NavBars.SEARCH:
                return new SearchScreen(this);
            case NavBars.SHELF:
            default:
                return new HomeScreen(this);
        }
    }

    private void replaceScreen(Screen screen, boolean animate) {
        contentHost.removeAllViews();
        current = screen;
        screen.create();
        contentHost.addView(screen, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        screen.onShown();
        if (animate) Motion.screenIn(screen);
    }

    public void pushScreen(Screen screen) {
        if (screen == null) return;
        hideKeyboard(getWindow().getDecorView());
        if (current != null) backStack.push(current);
        contentHost.removeAllViews();
        current = screen;
        screen.create();
        contentHost.addView(screen, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        screen.onShown();
        navSelect(screen.navId());
        Motion.screenIn(screen);
    }

    private void navSelect(int id) {
        if (rail != null) rail.select(NavBars.indexFor(id), true);
        if (bottomNav != null) bottomNav.select(NavBars.indexFor(id), true);
    }

    public void openBook(Book book) {
        if (book == null) return;
        hideKeyboard(getWindow().getDecorView());
        pushScreen(new BookScreen(this, book));
    }

    /** Called by in-screen back affordances. */
    public void back() {
        onBackPressed();
    }

    public void openSources() {
        pushScreen(new SourcesScreen(this));
    }

    /** Opens the native local-book import sheet and the system document picker. */
    public void openLocalImport() {
        if (reader != null) return;
        Sheet sheet = new Sheet(this, theme);
        LinearLayout body = Sheet.body(this);

        TextView title = Ui.black(this, "导入本地书籍", 24f, theme.ink);
        body.addView(title);
        TextView intro = Ui.sans(this,
                "TXT 与 EPUB 会在本机解析，只保存在这台设备。不会上传，也不会执行书里的脚本。",
                12.5f, theme.ink2, 1.55f);
        intro.setPadding(0, Ui.dp(this, 8), 0, 0);
        body.addView(intro);

        LinearLayout formats = Ui.row(this);
        formats.setPadding(0, Ui.dp(this, 16), 0, 0);
        formats.addView(Ui.chip(this, theme, "TXT", true));
        TextView epubChip = Ui.chip(this, theme, "EPUB", false);
        LinearLayout.LayoutParams epubParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(this, 32));
        epubParams.leftMargin = Ui.dp(this, 8);
        formats.addView(epubChip, epubParams);
        body.addView(formats);

        TextView status = Ui.sans(this, "支持 TXT / EPUB · 单个文件最大 40 MB", 11.5f, theme.ink3, 1.5f);
        LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = Ui.dp(this, 12);
        body.addView(status, statusParams);

        TextView choose = Ui.button(this, theme, "选择文件", Ui.ButtonStyle.PRIMARY, null);
        choose.setContentDescription("选择 TXT 或 EPUB 文件");
        choose.setOnClickListener(v -> {
            if (!choose.isEnabled()) return;
            choose.setEnabled(false);
            choose.setAlpha(0.55f);
            status.setTextColor(theme.ink2);
            status.setText("等待选择文件…");
            pickLocalBook((pickedName, uri, pickerError) -> {
                if (pickerError != null) {
                    choose.setEnabled(true);
                    choose.setAlpha(1f);
                    status.setTextColor(theme.danger);
                    status.setText(pickerError);
                    return;
                }
                if (uri == null) {
                    choose.setEnabled(true);
                    choose.setAlpha(1f);
                    status.setTextColor(theme.ink3);
                    status.setText("已取消选择。");
                    return;
                }
                status.setTextColor(theme.ink2);
                status.setText("正在读取 " + pickedName + "…");
                IMPORT_EXECUTOR.submit(() -> {
                    try {
                        byte[] bytes = readLocalBookBytes(uri);
                        runOnUiThread(() -> status.setText("正在解析 " + pickedName + "…"));
                        Book book = Importer.parse(pickedName, bytes);
                        state.importBook(book);
                        runOnUiThread(() -> {
                            if (isFinishing()) return;
                            if (sheet.isShowing()) sheet.dismiss();
                            showShelfAfterImport();
                            openBook(book);
                            showSnackbar("已导入《" + book.title + "》，共 "
                                    + book.chapters.size() + " 章。");
                        });
                    } catch (Exception error) {
                        runOnUiThread(() -> {
                            choose.setEnabled(true);
                            choose.setAlpha(1f);
                            status.setTextColor(theme.danger);
                            status.setText(messageOf(error, "导入失败，请检查文件。"));
                        });
                    }
                });
            });
        });
        LinearLayout.LayoutParams chooseParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 50));
        chooseParams.topMargin = Ui.dp(this, 20);
        body.addView(choose, chooseParams);

        TextView hint = Ui.sans(this,
                "EPUB 只读取文字和章节结构，封面会由拾页重新绘制。",
                11f, theme.ink3, 1.5f);
        hint.setPadding(0, Ui.dp(this, 12), 0, 0);
        body.addView(hint);

        sheet.setContent(body);
        showSheet(sheet);
    }

    public void pickLocalBook(LocalBookCallback callback) {
        localBookCallback = callback;
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                    "text/plain", "application/epub+zip", "application/zip", "application/octet-stream"});
            startActivityForResult(intent, REQUEST_BOOK_FILE);
        } catch (Exception error) {
            localBookCallback = null;
            if (callback != null) callback.onResult(null, null, "没有可用的文件选择器。");
        }
    }

    private byte[] readLocalBookBytes(Uri uri) throws IOException {
        InputStream stream = getContentResolver().openInputStream(uri);
        if (stream == null) throw new IOException("无法读取这个文件。");
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = stream.read(buffer)) >= 0) {
                total += read;
                if (total > MAX_LOCAL_BOOK_BYTES) {
                    throw new IOException("文件太大了，最大支持 40 MB。");
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        } finally {
            try {
                stream.close();
            } catch (IOException ignored) {
            }
        }
    }

    private String displayName(Uri uri) {
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri,
                    new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (name != null && !name.trim().isEmpty()) return name;
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        String last = uri == null ? null : uri.getLastPathSegment();
        return last == null || last.isEmpty() ? "本地书籍" : last;
    }

    private static String messageOf(Exception error, String fallback) {
        String message = error == null ? null : error.getMessage();
        return message == null || message.trim().isEmpty() ? fallback : message;
    }

    private void showShelfAfterImport() {
        if (currentTab == NavBars.SHELF && backStack.isEmpty() && current instanceof HomeScreen) {
            replaceScreen(new HomeScreen(this), true);
            navSelect(NavBars.SHELF);
        } else {
            switchTab(NavBars.SHELF);
        }
    }

    public void pickSourceFile(FilePickerCallback callback) {
        filePickerCallback = callback;
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES,
                    new String[]{"application/json", "text/plain", "application/octet-stream"});
            startActivityForResult(intent, REQUEST_SOURCE_FILE);
        } catch (Exception error) {
            filePickerCallback = null;
            if (callback != null) callback.onResult(null, "没有可用的文件选择器。");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_BOOK_FILE) {
            LocalBookCallback callback = localBookCallback;
            localBookCallback = null;
            if (callback == null) return;
            if (resultCode != RESULT_OK || data == null || data.getData() == null) {
                callback.onResult(null, null, null);
                return;
            }
            Uri uri = data.getData();
            callback.onResult(displayName(uri), uri, null);
            return;
        }
        if (requestCode != REQUEST_SOURCE_FILE) return;
        FilePickerCallback callback = filePickerCallback;
        filePickerCallback = null;
        if (callback == null) return;
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            callback.onResult(null, null);
            return;
        }
        Uri uri = data.getData();
        try {
            InputStream stream = getContentResolver().openInputStream(uri);
            if (stream == null) {
                callback.onResult(null, "无法读取这个文件。");
                return;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) builder.append(line).append('\n');
            reader.close();
            callback.onResult(builder.toString(), null);
        } catch (Exception error) {
            callback.onResult(null, "读取文件失败：" + error.getMessage());
        }
    }

    public void openReader(Book book, int chapterIndex) {
        openReader(book, chapterIndex, 0f);
    }

    public void openReader(Book book, int chapterIndex, float fraction) {
        if (book == null || reader != null) return;
        if (activeSheet != null) activeSheet.dismiss();
        hideKeyboard(getWindow().getDecorView());
        reader = new ReaderScreen(this, book, chapterIndex, fraction);
        reader.create();
        overlay.addView(reader, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        navHost.setVisibility(View.GONE);
        applyReaderSystemBars(reader.isNight(), true);
        reader.open();
    }

    public void onReaderClosed(ReaderScreen closed) {
        if (reader != closed) return;
        reader = null;
        overlay.removeView(closed);
        applyAppSystemBars();
        navHost.setVisibility(keyboardOpen ? View.GONE : View.VISIBLE);
        if (current != null) current.onShown();
    }

    public ReaderScreen activeReader() {
        return reader;
    }

    public void showSheet(Sheet sheet) {
        if (sheet == null) return;
        if (activeSheet != null) activeSheet.dismiss();
        activeSheet = sheet;
        sheet.show();
    }

    public void showSnackbar(String message) {
        showSnackbar(message, null, null);
    }

    public void showSnackbar(String message, String action, Runnable actionRun) {
        if (message == null || message.isEmpty()) return;
        if (snackbarView != null) {
            overlay.removeView(snackbarView);
            if (snackbarRemove != null) snackbarView.removeCallbacks(snackbarRemove);
        }
        LinearLayout bar = Ui.row(this);
        bar.setBackground(Ui.rounded(this, theme.ink, 16));
        bar.setElevation(Ui.dp(this, 8));
        bar.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        TextView label = Ui.sansMedium(this, message, 13f, theme.bg);
        bar.addView(label, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (action != null && actionRun != null) {
            TextView actionView = Ui.bold(this, action, 13f, theme.accent);
            actionView.setPadding(Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
            actionView.setClickable(true);
            actionView.setOnClickListener(v -> {
                actionRun.run();
                removeSnackbar();
            });
            bar.addView(actionView);
        }
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                Math.min(Ui.dp(this, 520), getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 32)),
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        int navSpace = (isExpanded || reader != null) ? 0 : Ui.dp(this, NAV_HEIGHT_DP);
        params.bottomMargin = bottomInset + Ui.dp(this, 14) + navSpace;
        snackbarView = bar;
        overlay.addView(bar, params);
        bar.setAlpha(0f);
        bar.setTranslationY(Ui.dp(this, 12));
        bar.animate().alpha(1f).translationY(0f).setDuration(220).setInterpolator(Motion.EASE_OUT).start();
        snackbarRemove = this::removeSnackbar;
        bar.postDelayed(snackbarRemove, 3400);
    }

    private void removeSnackbar() {
        if (snackbarView == null) return;
        View view = snackbarView;
        snackbarView = null;
        view.animate().alpha(0f).translationY(Ui.dp(this, 10)).setDuration(160)
                .withEndAction(() -> overlay.removeView(view)).start();
    }

    @Override
    public void onBackPressed() {
        if (activeSheet != null && activeSheet.isShowing()) {
            activeSheet.dismiss();
            return;
        }
        if (reader != null) {
            reader.handleBack();
            return;
        }
        if (current != null && current.onBack()) return;
        if (!backStack.isEmpty()) {
            Screen previous = backStack.pop();
            contentHost.removeAllViews();
            current = previous;
            contentHost.addView(previous, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            previous.onShown();
            navSelect(previous.navId());
            Motion.screenIn(previous);
            return;
        }
        if (currentTab != NavBars.SHELF) {
            switchTab(NavBars.SHELF);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (reader != null) reader.pauseSession();
        state.save();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (reader != null) reader.resumeSession();
        else applyAppSystemBars();
    }

    @Override
    protected void onDestroy() {
        if (reader != null) reader.finishSession();
        state.save();
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab", currentTab);
        if (current instanceof BookScreen) {
            outState.putString("bookKey", ((BookScreen) current).book().key);
        }
        if (reader != null) {
            outState.putString("readerKey", reader.bookKey());
            if (!(current instanceof BookScreen)) {
                outState.putString("bookKey", reader.bookKey());
            }
            outState.putInt("readerChapter", reader.currentChapterIndex());
            outState.putFloat("readerFraction", reader.chapterFraction());
        }
    }

    public void applyAppSystemBars() {
        boolean lightContent = !theme.dark;
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                WindowInsetsController controller = getWindow().getInsetsController();
                if (controller != null) {
                    controller.show(WindowInsets.Type.systemBars());
                    int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    controller.setSystemBarsAppearance(lightContent ? mask : 0, mask);
                }
            } catch (Exception ignored) {
                // applyAppSystemBars can run before the decor is fully attached;
                // the next onResume/inset pass will settle the bars.
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (lightContent) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }
    }

    public void applyReaderSystemBars(boolean night, boolean hide) {
        boolean lightContent = !night;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller == null) return;
            controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            if (hide) controller.hide(WindowInsets.Type.systemBars());
            else controller.show(WindowInsets.Type.systemBars());
            int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            controller.setSystemBarsAppearance(lightContent ? mask : 0, mask);
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (hide) {
                flags |= View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            }
            if (lightContent) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }
        if (hide) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
    }

    public static void hideKeyboard(View view) {
        if (view == null) return;
        Context context = view.getContext();
        InputMethodManager imm = (InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
    }

    public static void showKeyboard(View view) {
        if (view == null) return;
        view.requestFocus();
        InputMethodManager imm = (InputMethodManager) view.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
    }

    public void refreshCurrentTab() {
        if (current == null || reader != null) return;
        if (current instanceof HomeScreen) {
            replaceScreen(new HomeScreen(this), false);
            navSelect(NavBars.SHELF);
        }
    }
}
