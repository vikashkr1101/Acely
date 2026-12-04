package com.preppal.study;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Splits notes into passages ("chunks") of roughly one idea each — the unit we embed, retrieve,
 * ask one question about, and score an answer against.
 *
 * Structure-aware, not fixed-width: a chunk prefers to start at a heading and end at a sentence or
 * paragraph break. No overlap between chunks — overlap makes neighbouring chunks produce the same
 * question twice; the heading each chunk carries is what keeps it understandable on its own.
 */
public final class TextChunker {
    private static final String CONTINUED = " (cont.)";

    private TextChunker() {
    }

    /** ~400 tokens: enough for one idea, small enough that one question can cover it. */
    static final int TARGET = 1600;
    /** Never let a chunk grow past this, even with no sentence break in sight. */
    static final int HARD_MAX = 2200;
    /** Don't break at a heading until the current chunk has at least this much in it. */
    static final int MIN_BEFORE_HEADING = 500;
    /** A trailing fragment shorter than this is folded into the chunk before it. */
    static final int MIN_TAIL = 350;

    public record Chunk(int ordinal, String heading, String content) {
    }

    private static final Pattern NUMBERED = Pattern.compile("^(\\d{1,2}(\\.\\d{1,2}){0,3}[.)]?|[IVX]{1,4}[.)])\\s+\\p{Lu}.*");
    private static final Pattern KEYWORD = Pattern.compile("(?i)^(chapter|unit|module|section|part|lecture|topic)\\s+[\\divxlc]+\\b.*");
    private static final Pattern MARKDOWN = Pattern.compile("^#{1,6}\\s+\\S.*");

    public static List<Chunk> chunk(String text) {
        List<Chunk> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        String heading = null;          // heading in force for the chunk being built
        String lastHeading = null;      // most recent heading seen anywhere
        boolean continues = false;      // the chunk being built continues a section started earlier

        for (String line : text.split("\n", -1)) {
            String t = line.strip();
            if (isHeading(t)) {
                if (cur.length() >= MIN_BEFORE_HEADING) {
                    add(out, heading, continues, cur);
                    cur.setLength(0);
                }
                lastHeading = cleanHeading(t);
                // A heading right at the top of a chunk names it; one arriving mid-chunk (short section) doesn't rename it.
                if (cur.length() == 0 || heading == null) { heading = lastHeading; continues = false; }
                cur.append(t).append('\n');
                continue;
            }
            cur.append(line).append('\n');
            boolean breakable = t.isEmpty() || t.endsWith(".") || t.endsWith("?") || t.endsWith("!") || t.endsWith(":");
            if ((cur.length() >= TARGET && breakable) || cur.length() >= HARD_MAX) {
                add(out, heading, continues, cur);
                cur.setLength(0);
                heading = lastHeading;
                continues = lastHeading != null;
            }
        }
        if (cur.toString().isBlank()) return out;
        // Fold a short tail into the previous chunk rather than leaving a fragment nobody can be asked about.
        if (cur.toString().strip().length() < MIN_TAIL && !out.isEmpty()) {
            Chunk prev = out.remove(out.size() - 1);
            out.add(new Chunk(prev.ordinal(), prev.heading(), prev.content() + "\n" + cur.toString().strip()));
        } else {
            add(out, heading, continues, cur);
        }
        return out;
    }

    private static void add(List<Chunk> out, String heading, boolean continues, StringBuilder cur) {
        String content = cur.toString().strip();
        if (content.isEmpty()) return;
        String label = heading == null ? null : (continues ? heading + CONTINUED : heading);
        label = visibleHeading(label, out);
        if (label != null && label.length() > 200) label = label.substring(0, 200);
        out.add(new Chunk(out.size() + 1, label, content));
    }

    static List<Chunk> usefulChunks(String text) {
        List<Chunk> kept = new ArrayList<>();
        for (Chunk chunk : chunk(text)) {
            if (!isLowValue(chunk.content())) {
                kept.add(new Chunk(kept.size() + 1, visibleHeading(chunk.heading(), kept), chunk.content()));
            }
        }
        return kept;
    }

    private static String visibleHeading(String label, List<Chunk> earlier) {
        if (label == null || !label.endsWith(CONTINUED)) return label;
        String heading = label.substring(0, label.length() - CONTINUED.length());
        String previous = earlier.isEmpty() ? null : earlier.getLast().heading();
        return heading.equals(previous) || label.equals(previous) ? label : heading;
    }

    /**
     * A conservative heading test for text that came out of a PDF: a short line that doesn't read as
     * a sentence and is numbered, a "Chapter 3"-style line, a markdown heading, ALL CAPS, or Title Case.
     */
    static boolean isHeading(String t) {
        if (t.length() < 3 || t.length() > 70) return false;
        if (MARKDOWN.matcher(t).matches()) return true;
        char last = t.charAt(t.length() - 1);
        if (last == '.' || last == ',' || last == ';' || last == '?' || last == '!') return false;
        String[] words = t.split("\\s+");
        if (words.length > 10) return false;
        if (KEYWORD.matcher(t).matches() || NUMBERED.matcher(t).matches()) return true;

        long letters = t.chars().filter(Character::isLetter).count();
        if (letters < 3 || letters < t.length() * 0.6) return false;      // mostly digits/symbols → table row, not a heading
        long upper = t.chars().filter(Character::isUpperCase).count();
        if (upper == letters) return true;                                 // ALL CAPS
        // Title Case: most words (ignoring short joiners) start with a capital.
        int significant = 0, capitalised = 0;
        for (String w : words) {
            if (w.length() <= 3) continue;
            significant++;
            if (Character.isUpperCase(w.charAt(0))) capitalised++;
        }
        return words.length >= 2 && words.length <= 8 && significant >= 2 && capitalised == significant;
    }

    private static String cleanHeading(String t) {
        return t.replaceFirst("^#{1,6}\\s+", "").replaceAll("\\s+", " ").strip();
    }

    /**
     * True for a passage with nothing to ask about — a table of contents, an index, a reference list:
     * few real words, or mostly digits and dot leaders.
     */
    public static boolean isLowValue(String content) {
        String s = content.strip();
        if (s.length() < 200) return true;
        long letters = s.chars().filter(Character::isLetter).count();
        if (letters < s.length() * 0.55) return true;
        return s.split("\\.{4,}").length > 4;      // "Introduction ........ 3" style lines
    }
}
