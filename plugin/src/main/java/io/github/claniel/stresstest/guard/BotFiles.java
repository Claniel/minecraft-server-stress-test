package io.github.claniel.stresstest.guard;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Bot files on disk. Bots are created with saving turned off, so normally
 * there are none. This is the safety net: it finds and deletes any file named
 * after a bot id, and keeps a list of bot ids on disk until the cleanup is
 * done, so even a crash in the middle of a test is cleaned up at the next start.
 */
public final class BotFiles {

    private static final Set<String> SKIP = Set.of("region", "entities", "poi", "datapacks");

    private BotFiles() {
    }

    /** Files in the world folders whose name starts with one of the ids (depth 3, region files skipped). */
    public static List<Path> find(Collection<Path> worldFolders, Collection<UUID> ids) throws IOException {
        List<String> names = ids.stream().map(UUID::toString).toList();
        List<Path> found = new ArrayList<>();
        for (Path folder : worldFolders) {
            if (!Files.isDirectory(folder)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(folder, 3)) {
                walk.filter(p -> !SKIP.contains(p.getParent() == null ? "" : String.valueOf(p.getParent().getFileName())))
                        .filter(Files::isRegularFile)
                        .filter(p -> {
                            String n = p.getFileName().toString();
                            for (String id : names) {
                                if (n.startsWith(id)) {
                                    return true;
                                }
                            }
                            return false;
                        })
                        .forEach(found::add);
            }
        }
        return found;
    }

    /** One line per bot: "id name". */
    public static void writePending(Path file, Collection<String> lines) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, lines, StandardCharsets.UTF_8);
    }

    public static List<String[]> readPending(Path file) throws IOException {
        List<String[]> out = new ArrayList<>();
        if (!Files.isRegularFile(file)) {
            return out;
        }
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String[] parts = line.trim().split(" ", 2);
            if (parts.length == 2) {
                try {
                    UUID.fromString(parts[0]);
                    out.add(parts);
                } catch (IllegalArgumentException ignored) {
                    // not a bot line
                }
            }
        }
        return out;
    }
}
