package io.github.claniel.stresstest.run;

import io.github.claniel.stresstest.bridge.BotBridge;
import io.github.claniel.stresstest.guard.BlockJournal;
import io.github.claniel.stresstest.guard.BotFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/**
 * Removes what the bots left behind. The part that touches the world runs on
 * the main thread; deleting files can run on another thread.
 */
public final class Cleanup {

    private final List<Bot> bots;
    private final int botsRemoved;
    private int filesDeleted;
    private int nameCacheEntries;
    private int scoreEntries;
    private int mobsRemoved;
    private int itemsRemoved;
    private int blocksRestored;
    private boolean journalOverflow;
    private int otherPluginFiles;
    private final List<String> left = new ArrayList<>();
    private final List<Path> known = new ArrayList<>();

    Cleanup(List<Bot> bots, int botsRemoved) {
        this.bots = bots;
        this.botsRemoved = botsRemoved;
    }

    List<UUID> ids() {
        List<UUID> ids = new ArrayList<>();
        for (Bot b : bots) {
            ids.add(b.id);
        }
        return ids;
    }

    /** Main thread: name cache, scoreboard, mobs, drops and blocks. */
    void onMainThread(BotBridge bridge, List<Entity> tracked, BlockJournal journal, boolean removeMobs, boolean removeDrops) {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        for (Bot b : bots) {
            if (b.player == null) {
                continue;
            }
            known.addAll(bridge.playerFiles(b.id));
            if (bridge.forget(b.id, b.name)) {
                nameCacheEntries++;
            }
            if (!board.getScores(b.name).isEmpty()) {
                board.resetScores(b.name);
                scoreEntries++;
            }
            for (Team team : board.getTeams()) {
                if (team.hasEntry(b.name)) {
                    team.removeEntry(b.name);
                    scoreEntries++;
                }
            }
        }
        for (Entity e : tracked) {
            if (!e.isValid()) {
                continue;
            }
            if (e instanceof Item) {
                if (removeDrops) {
                    e.remove();
                    itemsRemoved++;
                }
            } else if (removeMobs) {
                e.remove();
                mobsRemoved++;
            }
        }
        if (journal != null) {
            journalOverflow = journal.overflow();
            blocksRestored = journal.restore();
        }
    }

    /** Any thread: delete the bots' files and look for any that are left. */
    void files(List<Path> worldFolders, List<Path> pluginFolders, Logger logger) {
        for (Path p : known) {
            try {
                if (Files.deleteIfExists(p)) {
                    filesDeleted++;
                }
            } catch (IOException e) {
                logger.warning("Could not delete " + p.getFileName() + ": " + e.getMessage());
            }
        }
        List<UUID> ids = ids();
        try {
            for (Path p : BotFiles.find(worldFolders, ids)) {
                if (Files.deleteIfExists(p)) {
                    filesDeleted++;
                }
            }
            for (Path p : BotFiles.find(pluginFolders, ids)) {
                if (Files.deleteIfExists(p)) {
                    otherPluginFiles++;
                }
            }
            for (Path p : BotFiles.find(worldFolders, ids)) {
                left.add(p.getFileName().toString());
            }
            for (Path p : BotFiles.find(pluginFolders, ids)) {
                left.add(p.getFileName().toString());
            }
        } catch (IOException e) {
            logger.warning("Could not check the world folders for bot files: " + e.getMessage());
        }
    }

    public int filesLeft() {
        return left.size();
    }

    Map<String, Object> asMap() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("botsRemoved", botsRemoved);
        m.put("filesDeleted", filesDeleted);
        m.put("otherPluginFilesDeleted", otherPluginFiles);
        m.put("nameCacheEntries", nameCacheEntries);
        m.put("scoreboardEntries", scoreEntries);
        m.put("mobsRemoved", mobsRemoved);
        m.put("itemsRemoved", itemsRemoved);
        m.put("blocksRestored", blocksRestored);
        m.put("blockJournalFull", journalOverflow);
        m.put("filesLeft", left.size());
        m.put("filesLeftNames", left);
        return m;
    }
}
