package com.echogallery.thinking;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class ThinkingText {
    public static final int INFO_LIMIT = 50_000;
    public static final int LATEST_LIMIT = 10_000;
    public static final int HISTORY_LIMIT = 2_000_000;
    public static final long MAX_COUNT = 9_007_199_254_740_991L;

    private ThinkingText() {}

    public static String text(String value, int limit, boolean required) {
        String result = value == null ? "" : value;
        boolean blank = result.codePoints().allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c));
        if (required && blank) throw bad("請填寫內容");
        if (result.codePointCount(0, result.length()) > limit) throw bad("內容超過 " + limit + " 字");
        return result;
    }

    public static String preview(String value, int limit) {
        if (value == null) return "";
        int length = value.codePointCount(0, value.length());
        return length <= limit ? value : value.substring(0, value.offsetByCodePoints(0, limit)) + "…";
    }

    public static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
