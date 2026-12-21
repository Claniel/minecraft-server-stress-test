package io.github.claniel.stresstest.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BotFilesTest {

    @Test
    void findsOnlyFilesOfTheseBots(@TempDir Path world) throws Exception {
        UUID bot = UUID.randomUUID();
        UUID player = UUID.randomUUID();
        Files.createDirectories(world.resolve("playerdata"));
        Files.createDirectories(world.resolve("stats"));
        Files.createDirectories(world.resolve("region"));
        Files.writeString(world.resolve("playerdata/" + bot + ".dat"), "x");
        Files.writeString(world.resolve("playerdata/" + bot + ".dat_old"), "x");
        Files.writeString(world.resolve("stats/" + bot + ".json"), "{}");
        Files.writeString(world.resolve("playerdata/" + player + ".dat"), "x");
        Files.writeString(world.resolve("region/r.0.0.mca"), "x");
        List<Path> found = BotFiles.find(List.of(world, world.resolve("missing")), List.of(bot));
        assertEquals(3, found.size());
        assertTrue(found.stream().allMatch(p -> p.getFileName().toString().startsWith(bot.toString())));
    }

    @Test
    void pendingListSurvivesARestart(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("sub/pending.txt");
        UUID id = UUID.randomUUID();
        BotFiles.writePending(file, List.of("# comment", id + " Bot_Test01", "garbage"));
        List<String[]> lines = BotFiles.readPending(file);
        assertEquals(1, lines.size());
        assertEquals(id.toString(), lines.getFirst()[0]);
        assertEquals("Bot_Test01", lines.getFirst()[1]);
        assertEquals(0, BotFiles.readPending(dir.resolve("none.txt")).size());
    }
}
