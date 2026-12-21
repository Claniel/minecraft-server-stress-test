package io.github.claniel.stresstest.config;

import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses and prints short durations like 90s, 5m or 1h30m. */
public final class Durations {

    private static final Pattern WHOLE = Pattern.compile("(\\d{1,7}[hms])+");
    private static final Pattern PART = Pattern.compile("(\\d{1,7})([hms])");

    private Durations() {
    }

    /** A plain number means seconds. Returns null when the text is not a duration. */
    public static Duration parse(String text) {
        if (text == null) {
            return null;
        }
        String s = text.trim().toLowerCase(Locale.ROOT);
        if (s.matches("\\d{1,7}")) {
            return Duration.ofSeconds(Long.parseLong(s));
        }
        if (!WHOLE.matcher(s).matches()) {
            return null;
        }
        long seconds = 0;
        Matcher m = PART.matcher(s);
        while (m.find()) {
            long value = Long.parseLong(m.group(1));
            seconds += switch (m.group(2)) {
                case "h" -> value * 3600;
                case "m" -> value * 60;
                default -> value;
            };
        }
        return Duration.ofSeconds(seconds);
    }

    public static String format(Duration d) {
        long s = Math.max(0, d.toSeconds());
        if (s == 0) {
            return "0s";
        }
        StringBuilder out = new StringBuilder();
        if (s >= 3600) {
            out.append(s / 3600).append('h');
            s %= 3600;
        }
        if (s >= 60) {
            out.append(s / 60).append('m');
            s %= 60;
        }
        if (s > 0) {
            out.append(s).append('s');
        }
        return out.toString();
    }
}
