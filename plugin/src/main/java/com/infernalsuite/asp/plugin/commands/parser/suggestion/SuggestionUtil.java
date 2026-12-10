package com.infernalsuite.asp.plugin.commands.parser.suggestion;

import java.util.regex.Pattern;

/**
 * Helpers for formatting command tab-completion suggestions.
 */
public final class SuggestionUtil {
    private static final Pattern UNQUOTED_WORD = Pattern.compile("[a-zA-Z0-9_.+-]+");

    private SuggestionUtil() {
    }

    /**
     * Wraps {@code value} in double quotes if it contains characters that Brigadier's
     * unquoted word parser would split or reject.
     */
    public static String quoteIfNeeded(String value) {
        if (UNQUOTED_WORD.matcher(value).matches()) {
            return value;
        }
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
