package io.github.claniel.stresstest;

import io.github.claniel.stresstest.config.Durations;
import io.github.claniel.stresstest.config.Settings;
import java.time.Duration;
import java.util.Locale;

/**
 * The arguments of {@code /stresstest start <count> [profile] [duration] [key=value ...]}.
 *
 * <p>Keys: {@code radius=}, {@code spacing=}, {@code world=}, {@code center=x,z} (or
 * {@code center=spawn}), {@code ramp=} and {@code baseline=}.
 */
public record StartOptions(
        int count,
        Profile profile,
        Duration duration,
        Duration ramp,
        Duration baseline,
        Integer radius,
        int spacing,
        String world,
        Integer centerX,
        Integer centerZ,
        boolean centerAtSpawn) {

    public static final Duration SHORTEST = Duration.ofSeconds(10);

    /** Either options or an error message for the sender. */
    public record Result(StartOptions options, String error) {
        static Result error(String message) {
            return new Result(null, message);
        }
    }

    public static Result parse(int count, String rest, Settings s) {
        if (count < 1) {
            return Result.error("The bot count must be at least 1.");
        }
        if (count > s.maxBots()) {
            return Result.error("The limit is " + s.maxBots() + " bots (limits.max-bots in config.yml, never more than "
                    + Settings.BOTS_CEILING + ").");
        }
        Profile profile = s.defaultProfile();
        Duration duration = s.defaultDuration();
        Duration ramp = null;
        Duration baseline = s.baseline();
        Integer radius = null;
        int spacing = s.spacing();
        String world = null;
        Integer cx = null;
        Integer cz = null;
        boolean atSpawn = false;
        boolean seenProfile = false;
        boolean seenDuration = false;

        String[] words = rest == null || rest.isBlank() ? new String[0] : rest.trim().split("\\s+");
        for (String word : words) {
            int eq = word.indexOf('=');
            if (eq < 0) {
                Profile p = Profile.byName(word);
                Duration d = Durations.parse(word);
                if (p != null && !seenProfile) {
                    profile = p;
                    seenProfile = true;
                } else if (d != null && !seenDuration) {
                    duration = d;
                    seenDuration = true;
                } else {
                    return Result.error("Unknown word '" + word + "'. Expected a profile, a duration like 5m, or key=value.");
                }
                continue;
            }
            String key = word.substring(0, eq).toLowerCase(Locale.ROOT);
            String value = word.substring(eq + 1);
            switch (key) {
                case "radius" -> {
                    radius = intValue(value, 0, 10000);
                    if (radius == null) {
                        return Result.error("radius must be a number of blocks from 0 to 10000.");
                    }
                }
                case "spacing" -> {
                    Integer v = intValue(value, 0, 2000);
                    if (v == null) {
                        return Result.error("spacing must be a number of blocks from 0 to 2000.");
                    }
                    spacing = v;
                }
                case "world" -> {
                    if (!value.matches("[A-Za-z0-9_./-]{1,64}")) {
                        return Result.error("world must be a world name.");
                    }
                    world = value;
                }
                case "center" -> {
                    if (value.equalsIgnoreCase("spawn")) {
                        atSpawn = true;
                    } else {
                        String[] xz = value.split(",");
                        Integer x = xz.length == 2 ? intValue(xz[0], -30_000_000, 30_000_000) : null;
                        Integer z = xz.length == 2 ? intValue(xz[1], -30_000_000, 30_000_000) : null;
                        if (x == null || z == null) {
                            return Result.error("center must be x,z (for example center=100,-250) or spawn.");
                        }
                        cx = x;
                        cz = z;
                    }
                }
                case "ramp" -> {
                    ramp = Durations.parse(value);
                    if (ramp == null) {
                        return Result.error("ramp must be a duration like 30s.");
                    }
                }
                case "baseline" -> {
                    baseline = Durations.parse(value);
                    if (baseline == null || baseline.compareTo(Duration.ofMinutes(5)) > 0) {
                        return Result.error("baseline must be a duration up to 5m.");
                    }
                }
                default -> {
                    return Result.error("Unknown option '" + key + "'. Options: radius, spacing, world, center, ramp, baseline.");
                }
            }
        }

        if (duration.compareTo(SHORTEST) < 0) {
            return Result.error("A test runs for at least " + Durations.format(SHORTEST) + ".");
        }
        if (duration.compareTo(s.maxDuration()) > 0) {
            return Result.error("The longest test is " + Durations.format(s.maxDuration())
                    + " (limits.max-duration in config.yml).");
        }
        Duration halfway = duration.dividedBy(2);
        if (ramp == null) {
            ramp = s.ramp().compareTo(halfway) > 0 ? halfway : s.ramp();
        } else if (ramp.compareTo(halfway) > 0) {
            return Result.error("ramp can be at most half of the test (" + Durations.format(halfway) + ").");
        }
        return new Result(new StartOptions(count, profile, duration, ramp, baseline, radius, spacing, world, cx, cz, atSpawn), null);
    }

    /** The radius of the spawn area: given, or from the spacing between bots. */
    public int effectiveRadius() {
        if (radius != null) {
            return radius;
        }
        // Points on a disc of radius r with n bots are about r * sqrt(pi / n) apart.
        return (int) Math.ceil(spacing * Math.sqrt(count / Math.PI));
    }

    private static Integer intValue(String text, int lo, int hi) {
        try {
            int v = Integer.parseInt(text.trim());
            return v < lo || v > hi ? null : v;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
