package io.github.claniel.stresstest;

import java.util.List;
import java.util.Locale;

/** What the bots do during a test. */
public enum Profile {
    IDLE("idle", "Stand around and look about, like AFK players.", List.of("afk")),
    EXPLORE("explore", "Walk and sprint outwards, so new chunks are loaded and generated.", List.of("walk", "walking", "exploring")),
    ELYTRA("elytra", "Fly fast in straight lines, the worst case for chunk loading.", List.of("fly", "travel", "fast")),
    BUILD("build", "Dig tunnels and place blocks: block changes, drops and lighting.", List.of("mine", "mining", "building")),
    FIGHT("fight", "Hunt hostile mobs and fight them.", List.of("mobs", "pvm", "combat")),
    FARM("farm", "Stand near hoppers, furnaces, spawners and animals, like players at their farms.", List.of("redstone", "farms", "visitor")),
    CHAT("chat", "Chat and run commands, so chat and command plugins get work.", List.of("commands", "talk")),
    MIXED("mixed", "A realistic mix of all of the above.", List.of("realistic", "mix"));

    private final String id;
    private final String description;
    private final List<String> aliases;

    Profile(String id, String description, List<String> aliases) {
        this.id = id;
        this.description = description;
        this.aliases = aliases;
    }

    public String id() {
        return id;
    }

    public String description() {
        return description;
    }

    /** Find a profile by id or alias, ignoring case. Returns null if there is none. */
    public static Profile byName(String name) {
        if (name == null) {
            return null;
        }
        String n = name.trim().toLowerCase(Locale.ROOT);
        for (Profile p : values()) {
            if (p.id.equals(n) || p.aliases.contains(n)) {
                return p;
            }
        }
        return null;
    }
}
