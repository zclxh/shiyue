package com.shiyue.reader;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** A small, tolerant HTML tree and CSS-subset selector engine for book sources.
 * It exists so the app can parse public pages without shipping a browser engine.
 */
public final class Html {
    private static final Set<String> VOID = new HashSet<>();
    private static final Set<String> BLOCK = new HashSet<>();

    static {
        Collections.addAll(VOID, "area", "base", "br", "col", "embed", "hr", "img", "input",
                "link", "meta", "param", "source", "track", "wbr");
        Collections.addAll(BLOCK, "address", "article", "aside", "blockquote", "div", "dl", "dd",
                "dt", "fieldset", "figcaption", "figure", "footer", "form", "h1", "h2", "h3", "h4",
                "h5", "h6", "header", "hr", "li", "main", "nav", "ol", "p", "pre", "section",
                "table", "tbody", "td", "tfoot", "th", "thead", "tr", "ul");
    }

    private Html() {}

    public static final class Node {
        public final String tag;
        public final Map<String, String> attrs;
        public final List<Node> children = new ArrayList<>();
        public final String text;
        public final boolean textNode;

        Node(String tag, Map<String, String> attrs) {
            this.tag = tag;
            this.attrs = attrs;
            this.text = "";
            this.textNode = false;
        }

        Node(String text) {
            this.tag = "#text";
            this.attrs = Collections.emptyMap();
            this.text = text;
            this.textNode = true;
        }

        public String attr(String name) {
            if (name == null) return "";
            String value = attrs.get(name.toLowerCase(Locale.ROOT));
            return value == null ? "" : value;
        }

        public boolean hasClass(String className) {
            String classes = attrs.get("class");
            if (classes == null) return false;
            for (String part : classes.split("\\s+")) {
                if (part.equals(className)) return true;
            }
            return false;
        }

        public String id() {
            String value = attrs.get("id");
            return value == null ? "" : value;
        }
    }

    public static Node parse(String html) {
        Node root = new Node("#document", new HashMap<>());
        Deque<Node> stack = new ArrayDeque<>();
        stack.push(root);
        String input = html == null ? "" : html;
        int index = 0;
        int length = input.length();
        while (index < length) {
            int lt = input.indexOf('<', index);
            if (lt < 0) {
                appendText(stack.peek(), input.substring(index));
                break;
            }
            if (lt > index) appendText(stack.peek(), input.substring(index, lt));
            if (input.startsWith("<!--", lt)) {
                int end = input.indexOf("-->", lt + 4);
                index = end < 0 ? length : end + 3;
                continue;
            }
            if (input.startsWith("<!", lt) || input.startsWith("<?", lt)) {
                int end = input.indexOf('>', lt + 2);
                index = end < 0 ? length : end + 1;
                continue;
            }
            int gt = findTagEnd(input, lt + 1);
            if (gt < 0) {
                appendText(stack.peek(), input.substring(lt));
                break;
            }
            String inside = input.substring(lt + 1, gt).trim();
            index = gt + 1;
            if (inside.isEmpty()) continue;
            if (inside.startsWith("/")) {
                String close = readTagName(inside.substring(1));
                popTo(stack, close);
                continue;
            }
            boolean selfClosing = inside.endsWith("/");
            if (selfClosing) inside = inside.substring(0, inside.length() - 1).trim();
            String tag = readTagName(inside);
            if (tag.isEmpty()) continue;
            Map<String, String> attrs = readAttrs(inside.substring(tag.length()));
            Node node = new Node(tag, attrs);
            stack.peek().children.add(node);
            if (!selfClosing && !VOID.contains(tag)) {
                if ("script".equals(tag) || "style".equals(tag) || "noscript".equals(tag)
                        || "template".equals(tag) || "svg".equals(tag)) {
                    int closeStart = findClosing(input, tag, index);
                    int closeEnd = closeStart < 0 ? length : input.indexOf('>', closeStart + 2);
                    index = closeStart < 0 ? length : (closeEnd < 0 ? length : closeEnd + 1);
                    continue;
                }
                stack.push(node);
            }
        }
        return root;
    }

    private static int findTagEnd(String input, int from) {
        boolean single = false;
        boolean doubleQuote = false;
        for (int i = from; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == '\'' && !doubleQuote) single = !single;
            else if (c == '"' && !single) doubleQuote = !doubleQuote;
            else if (c == '>' && !single && !doubleQuote) return i;
        }
        return -1;
    }

    private static int findClosing(String input, String tag, int from) {
        String needle = "</" + tag;
        int index = input.toLowerCase(Locale.ROOT).indexOf(needle, from);
        return index;
    }

    private static String readTagName(String value) {
        int i = 0;
        while (i < value.length()) {
            char c = value.charAt(i);
            if (Character.isLetterOrDigit(c) || c == '-' || c == ':' || c == '_') i++;
            else break;
        }
        return value.substring(0, i).toLowerCase(Locale.ROOT);
    }

    private static Map<String, String> readAttrs(String raw) {
        Map<String, String> attrs = new HashMap<>();
        int i = 0;
        while (i < raw.length()) {
            while (i < raw.length() && Character.isWhitespace(raw.charAt(i))) i++;
            int start = i;
            while (i < raw.length()) {
                char c = raw.charAt(i);
                if (Character.isWhitespace(c) || c == '=' || c == '/' || c == '>') break;
                i++;
            }
            if (start == i) {
                i++;
                continue;
            }
            String name = raw.substring(start, i).toLowerCase(Locale.ROOT);
            while (i < raw.length() && Character.isWhitespace(raw.charAt(i))) i++;
            String value = "";
            if (i < raw.length() && raw.charAt(i) == '=') {
                i++;
                while (i < raw.length() && Character.isWhitespace(raw.charAt(i))) i++;
                if (i < raw.length() && (raw.charAt(i) == '"' || raw.charAt(i) == '\'')) {
                    char quote = raw.charAt(i++);
                    int end = raw.indexOf(quote, i);
                    if (end < 0) end = raw.length();
                    value = raw.substring(i, end);
                    i = Math.min(raw.length(), end + 1);
                } else {
                    int end = i;
                    while (end < raw.length() && !Character.isWhitespace(raw.charAt(end))
                            && raw.charAt(end) != '/' && raw.charAt(end) != '>') end++;
                    value = raw.substring(i, end);
                    i = end;
                }
            }
            attrs.put(name, decodeEntities(value));
        }
        return attrs;
    }

    private static void appendText(Node parent, String raw) {
        if (raw.isEmpty()) return;
        parent.children.add(new Node(decodeEntities(raw)));
    }

    private static void popTo(Deque<Node> stack, String tag) {
        while (stack.size() > 1) {
            Node node = stack.pop();
            if (node.tag.equals(tag)) return;
        }
    }

    public static List<Node> select(Node root, String selector) {
        List<Node> result = new ArrayList<>();
        if (root == null || selector == null) return result;
        String cleaned = selector.trim();
        if (cleaned.startsWith("@css:")) cleaned = cleaned.substring(5).trim();
        if (cleaned.isEmpty()) return result;
        // Multiple comma-separated alternatives are evaluated and deduplicated.
        String[] alternatives = cleaned.split(",");
        Set<Node> seen = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (String alternative : alternatives) {
            String[] tokens = alternative.trim().split("\\s*>\\s*|\\s+");
            List<Node> current = new ArrayList<>();
            current.add(root);
            for (String token : tokens) {
                if (token.isEmpty()) continue;
                Compound compound = Compound.parse(token);
                List<Node> next = new ArrayList<>();
                for (Node parent : current) {
                    collectMatches(parent, compound, next, new HashSet<>());
                }
                current = next;
                if (current.isEmpty()) break;
            }
            for (Node node : current) {
                if (seen.add(node)) result.add(node);
            }
        }
        return result;
    }

    public static Node selectFirst(Node root, String selector) {
        List<Node> nodes = select(root, selector);
        return nodes.isEmpty() ? null : nodes.get(0);
    }

    private static void collectMatches(Node parent, Compound compound, List<Node> out, Set<Node> seen) {
        for (Node child : parent.children) {
            if (child.textNode) continue;
            if (compound.matches(child)) {
                if (seen.add(child)) out.add(child);
            }
            // Descendant axis.
            collectMatches(child, compound, out, seen);
        }
    }

    public static String text(Node node) {
        StringBuilder builder = new StringBuilder();
        appendText(node, builder);
        return cleanText(builder.toString());
    }

    public static String textPreserveBlocks(Node node) {
        StringBuilder builder = new StringBuilder();
        appendBlockText(node, builder);
        String raw = builder.toString().replace('\u00A0', ' ');
        raw = raw.replace("\r", "");
        raw = raw.replaceAll("[ \\t]+\\n", "\n");
        raw = raw.replaceAll("\\n[ \\t]+", "\n");
        raw = raw.replaceAll("\\n{3,}", "\n\n");
        return raw.trim();
    }

    public static String innerText(Node node) {
        StringBuilder builder = new StringBuilder();
        for (Node child : node.children) {
            appendBlockText(child, builder);
        }
        String raw = builder.toString().replace('\u00A0', ' ');
        raw = raw.replace("\r", "");
        raw = raw.replaceAll("[ \\t]+\\n", "\n");
        raw = raw.replaceAll("\\n{3,}", "\n\n");
        return raw.trim();
    }

    private static void appendText(Node node, StringBuilder builder) {
        if (node == null) return;
        if (node.textNode) {
            builder.append(node.text);
            return;
        }
        for (Node child : node.children) appendText(child, builder);
    }

    private static void appendBlockText(Node node, StringBuilder builder) {
        if (node == null) return;
        if (node.textNode) {
            builder.append(node.text);
            return;
        }
        if ("br".equals(node.tag)) {
            builder.append('\n');
            return;
        }
        boolean block = BLOCK.contains(node.tag);
        if (block) builder.append('\n');
        for (Node child : node.children) appendBlockText(child, builder);
        if (block) builder.append('\n');
    }

    private static String cleanText(String raw) {
        return raw.replace('\u00A0', ' ')
                .replaceAll("[ \\t\\n\\r]+", " ")
                .trim();
    }

    public static String decodeEntities(String value) {
        if (value == null || value.indexOf('&') < 0) return value == null ? "" : value;
        StringBuilder builder = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c != '&') {
                builder.append(c);
                continue;
            }
            int semicolon = value.indexOf(';', i + 1);
            if (semicolon < 0 || semicolon - i > 10) {
                builder.append(c);
                continue;
            }
            String entity = value.substring(i + 1, semicolon);
            String decoded = decodeEntity(entity);
            if (decoded == null) {
                builder.append(c);
            } else {
                builder.append(decoded);
                i = semicolon;
            }
        }
        return builder.toString();
    }

    private static String decodeEntity(String entity) {
        switch (entity) {
            case "amp": return "&";
            case "lt": return "<";
            case "gt": return ">";
            case "quot": return "\"";
            case "apos": return "'";
            case "nbsp": return " ";
            case "mdash": return "—";
            case "ndash": return "–";
            case "hellip": return "…";
            case "middot": return "·";
            case "bull": return "•";
            case "times": return "×";
            case "laquo": return "«";
            case "raquo": return "»";
            case "copy": return "©";
            case "reg": return "®";
            case "ldquo": return "“";
            case "rdquo": return "”";
            case "lsquo": return "‘";
            case "rsquo": return "’";
            default:
                break;
        }
        try {
            if (entity.startsWith("#x") || entity.startsWith("#X")) {
                int code = Integer.parseInt(entity.substring(2), 16);
                return new String(Character.toChars(code));
            }
            if (entity.startsWith("#")) {
                int code = Integer.parseInt(entity.substring(1));
                return new String(Character.toChars(code));
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static final class Compound {
        String tag = "";
        String id = "";
        final List<String> classes = new ArrayList<>();
        final List<String[]> attrs = new ArrayList<>();
        int nthChild = -1;
        boolean firstChild;
        boolean lastChild;

        static Compound parse(String token) {
            Compound compound = new Compound();
            int i = 0;
            if (i < token.length() && token.charAt(i) != '.' && token.charAt(i) != '#'
                    && token.charAt(i) != '[' && token.charAt(i) != ':') {
                int start = i;
                while (i < token.length() && token.charAt(i) != '.' && token.charAt(i) != '#'
                        && token.charAt(i) != '[' && token.charAt(i) != ':') i++;
                compound.tag = token.substring(start, i).toLowerCase(Locale.ROOT);
            }
            while (i < token.length()) {
                char c = token.charAt(i);
                if (c == '.') {
                    int start = ++i;
                    while (i < token.length() && (Character.isLetterOrDigit(token.charAt(i))
                            || token.charAt(i) == '-' || token.charAt(i) == '_')) i++;
                    compound.classes.add(token.substring(start, i));
                } else if (c == '#') {
                    int start = ++i;
                    while (i < token.length() && (Character.isLetterOrDigit(token.charAt(i))
                            || token.charAt(i) == '-' || token.charAt(i) == '_')) i++;
                    compound.id = token.substring(start, i);
                } else if (c == '[') {
                    int end = token.indexOf(']', i);
                    if (end < 0) break;
                    String inside = token.substring(i + 1, end).trim();
                    String[] pair;
                    if (inside.contains("=")) {
                        int eq = inside.indexOf('=');
                        String name = inside.substring(0, eq).trim();
                        String value = inside.substring(eq + 1).trim();
                        if ((value.startsWith("\"") && value.endsWith("\""))
                                || (value.startsWith("'") && value.endsWith("'"))) {
                            value = value.substring(1, value.length() - 1);
                        }
                        pair = new String[]{name, value};
                    } else {
                        pair = new String[]{inside, null};
                    }
                    compound.attrs.add(pair);
                    i = end + 1;
                } else if (c == ':') {
                    int start = ++i;
                    while (i < token.length() && (Character.isLetterOrDigit(token.charAt(i))
                            || token.charAt(i) == '-' || token.charAt(i) == '(' || token.charAt(i) == ')')) i++;
                    String pseudo = token.substring(start, i);
                    if (pseudo.equals("first-child")) compound.firstChild = true;
                    else if (pseudo.equals("last-child")) compound.lastChild = true;
                    else if (pseudo.startsWith("nth-child(")) {
                        try {
                            compound.nthChild = Integer.parseInt(pseudo.substring(10, pseudo.length() - 1));
                        } catch (Exception ignored) {
                        }
                    }
                } else {
                    i++;
                }
            }
            return compound;
        }

        boolean matches(Node node) {
            if (node == null || node.textNode) return false;
            if (!tag.isEmpty() && !tag.equals(node.tag)) return false;
            if (!id.isEmpty() && !id.equals(node.id())) return false;
            for (String className : classes) if (!node.hasClass(className)) return false;
            for (String[] attr : attrs) {
                String value = node.attr(attr[0]);
                if (attr[1] != null && !attr[1].equals(value)) return false;
                if (attr[1] == null && value.isEmpty()) return false;
            }
            return true;
        }
    }
}
