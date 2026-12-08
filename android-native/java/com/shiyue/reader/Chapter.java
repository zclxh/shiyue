package com.shiyue.reader;

/** One chapter. Local chapters carry their text; remote chapters carry a URL. */
public final class Chapter {
    public String title = "";
    public String content = "";
    public String url = "";
    public int index;

    public int minutes() {
        if (content == null || content.isEmpty()) return 4;
        return Math.max(1, Math.round(content.length() / 380f));
    }

    public String minuteLabel() {
        return "约 " + minutes() + " 分钟";
    }
}
