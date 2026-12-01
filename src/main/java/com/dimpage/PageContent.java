package com.dimpage;

import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class PageContent {
    private static final Set<String> BLOCKS = Set.of("paragraph", "heading", "bulletList", "orderedList",
        "taskList", "blockquote", "codeBlock", "horizontalRule", "table");
    private static final Set<String> NODES = Set.of("doc", "paragraph", "text", "heading", "bulletList", "orderedList",
        "listItem", "taskList", "taskItem", "blockquote", "codeBlock", "hardBreak", "horizontalRule",
        "table", "tableRow", "tableCell", "tableHeader");
    private static final Set<String> MARKS = Set.of("bold", "italic", "strike", "code", "underline", "link");
    private PageContent() {}

    static void validate(Object value) {
        if (value == null) return;
        if (!(value instanceof Map<?, ?> root) || !"doc".equals(root.get("type"))) bad();
        TaskLinks.items(value);
        var pending = new ArrayDeque<Object>();
        pending.push(value);
        while (!pending.isEmpty()) {
            Object next = pending.pop();
            if (!(next instanceof Map<?, ?>)) bad();
            Map<?, ?> node = (Map<?, ?>) next;
            String type = Objects.toString(node.get("type"), "");
            if (!NODES.contains(type)) bad();
            for (Object key : node.keySet()) if (!Set.of("type", "attrs", "text", "marks", "content").contains(key)) bad();
            if ("text".equals(type)) {
                if (!(node.get("text") instanceof String text) || text.isEmpty()) bad();
            } else if (node.containsKey("text")) bad();
            attributes(node.get("attrs"));
            marks(node.get("marks"));
            if (node.get("content") instanceof List<?> children) {
                for (Object child : children) {
                    if (!(child instanceof Map<?, ?> map) || !childAllowed(type, Objects.toString(map.get("type"), ""))) bad();
                    pending.push(child);
                }
            } else if (node.get("content") != null) bad();
        }
    }

    private static boolean childAllowed(String type, String child) {
        return switch (type) {
            case "doc", "blockquote", "listItem", "taskItem", "tableCell", "tableHeader" -> BLOCKS.contains(child);
            case "paragraph", "heading" -> Set.of("text", "hardBreak").contains(child);
            case "codeBlock" -> "text".equals(child);
            case "bulletList", "orderedList" -> "listItem".equals(child);
            case "taskList" -> "taskItem".equals(child);
            case "table" -> "tableRow".equals(child);
            case "tableRow" -> Set.of("tableCell", "tableHeader").contains(child);
            default -> false;
        };
    }

    private static boolean integer(Object value, int min, int max) {
        return value instanceof Number n && n.doubleValue() == n.intValue() && n.intValue() >= min && n.intValue() <= max;
    }

    private static void attributes(Object value) {
        if (value == null) return;
        if (!(value instanceof Map<?, ?>)) bad();
        for (var entry : ((Map<?, ?>) value).entrySet()) {
            String key = entry.getKey().toString();
            if (!Set.of("level", "start", "type", "checked", "language", "colspan", "rowspan", "colwidth", "textAlign", "align", "itemId").contains(key)) bad();
            Object attr = entry.getValue();
            if("itemId".equals(key)&&attr!=null)id(attr);
            if (attr == null) continue;
            if (Set.of("align", "textAlign").contains(key) && !Set.of("left", "center", "right", "justify").contains(attr)) bad();
            if ("type".equals(key) && !Set.of("1", "a", "A", "i", "I").contains(attr)) bad();
            if ("level".equals(key) && !integer(attr, 1, 6)) bad();
            if ("start".equals(key) && !integer(attr, 0, 1_000_000)) bad();
            if (Set.of("colspan", "rowspan").contains(key) && !integer(attr, 1, 10000)) bad();
            if ("checked".equals(key) && !(attr instanceof Boolean)) bad();
            if ("language".equals(key) && (!(attr instanceof String text) || text.length() > 80)) bad();
            if ("colwidth".equals(key)) {
                if (!(attr instanceof List<?>)) bad();
                for (Object width : (List<?>) attr) if (!integer(width, 1, 10000)) bad();
            }
        }
    }

    private static void marks(Object value) {
        if (value == null) return;
        if (!(value instanceof List<?>)) bad();
        for (Object raw : (List<?>) value) {
            if (!(raw instanceof Map<?, ?> mark) || !MARKS.contains(mark.get("type"))) bad();
            Map<?, ?> mark = (Map<?, ?>) raw;
            for (Object key : mark.keySet()) if (!Set.of("type", "attrs").contains(key)) bad();
            if (mark.get("attrs") instanceof Map<?, ?> attrs) {
                for (var entry : attrs.entrySet()) {
                    if (!"link".equals(mark.get("type")) || !Set.of("href", "target", "rel", "class", "title").contains(entry.getKey())) bad();
                    if (entry.getValue() != null && (!(entry.getValue() instanceof String text) || text.length() > 3000)) bad();
                }
                if ("link".equals(mark.get("type"))) {
                    String href = Objects.toString(attrs.get("href"), "");
                    if (!href.matches("(?is)^(https?://|mailto:|/\\?page=)[^\\u0000-\\u0020]*$")) bad();
                    Object target = attrs.get("target");
                    if (target != null && !Set.of("_blank", "_self").contains(target)) bad();
                    if ("_blank".equals(target) && !Objects.toString(attrs.get("rel"), "").contains("noopener")) bad();
                }
            } else if (mark.get("attrs") != null || "link".equals(mark.get("type"))) bad();
        }
    }

    static String id(Object value) {
        if (!(value instanceof String text) || !text.matches("[A-Za-z0-9_-]{1,100}")) bad();
        return (String) value;
    }

    static long revision(Object value) {
        if (!(value instanceof Number number) || number.longValue() < 1 || number.doubleValue() != number.longValue()) bad();
        return ((Number) value).longValue();
    }

    static void bad() {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "페이지 입력 형식을 확인하세요.");
    }
}
