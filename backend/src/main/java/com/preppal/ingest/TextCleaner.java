package com.preppal.ingest;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Tidies text read out of an upload, and strips contact details from a resume before it is stored. */
public final class TextCleaner {

    private TextCleaner() {
    }

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    /** Links with a scheme / www, plus the bare profile links resumes carry (linkedin.com/in/…, github.com/…). */
    private static final Pattern URL = Pattern.compile(
            "(?i)\\b(?:https?://|www\\.)\\S+|\\b(?:linkedin\\.com|github\\.com|gitlab\\.com|leetcode\\.com)/\\S+");
    /** A run that could be a phone number; it only counts if it holds 10+ digits (so "2019 - 2023" survives). */
    private static final Pattern PHONE_LIKE = Pattern.compile("(?<![\\w.])\\+?\\d[\\d\\s().-]{8,}\\d(?![\\w.])");

    /**
     * Normalise extracted text: unify line endings, drop control characters (Postgres rejects NUL),
     * re-join words hyphenated across a line break, trim line ends, and collapse runs of blank lines.
     */
    public static String normalize(String raw) {
        if (raw == null) return "";
        String s = raw.replace("\r\n", "\n").replace('\r', '\n')
                .replace(' ', ' ')                                   // non-breaking space
                .replaceAll("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F\\uFEFF\\u200B-\\u200D]", "")
                .replaceAll("(?<=\\p{L})-\\n(?=\\p{Ll})", "")             // "infor-\nmation" → "information"
                .replaceAll("[ \\t]+\\n", "\n")
                .replaceAll("[ \\t]{2,}", " ")
                .replaceAll("\\n{3,}", "\n\n");
        return s.strip();
    }

    /**
     * Remove what question generation never needs and we'd rather not hold or send to an AI provider:
     * email addresses, phone numbers and links.
     */
    public static String redactContactDetails(String text) {
        String s = EMAIL.matcher(text).replaceAll("[email]");
        s = URL.matcher(s).replaceAll("[link]");
        Matcher m = PHONE_LIKE.matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            long digits = m.group().chars().filter(Character::isDigit).count();
            m.appendReplacement(out, Matcher.quoteReplacement(digits >= 10 ? "[phone]" : m.group()));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** Neutralise our own delimiter tags inside user text, so an upload can't close its data block early. */
    public static String defuseTags(String text) {
        return text.replaceAll("(?i)</?\\s*(resume|reference|passage|job)\\b[^>]*>", " ");
    }

    /** One-line excerpt for the UI. */
    public static String excerpt(String text, int max) {
        if (text == null) return "";
        String s = text.replaceAll("\\s+", " ").strip();
        if (s.length() <= max) return s;
        int cut = s.lastIndexOf(' ', max);
        return s.substring(0, cut > max * 0.6 ? cut : max).strip() + "…";
    }
}
