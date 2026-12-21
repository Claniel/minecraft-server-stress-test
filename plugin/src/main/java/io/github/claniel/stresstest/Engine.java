package io.github.claniel.stresstest;

import io.github.claniel.stresstest.bridge.BotBridge;
import io.github.claniel.stresstest.config.Settings;
import io.github.claniel.stresstest.guard.BotFiles;
import io.github.claniel.stresstest.guard.BotListener;
import io.github.claniel.stresstest.guard.Notices;
import io.github.claniel.stresstest.guard.PingGuard;
import io.github.claniel.stresstest.metrics.MainThreadSampler;
import io.github.claniel.stresstest.metrics.SparkStats;
import io.github.claniel.stresstest.metrics.TickClock;
import io.github.claniel.stresstest.report.Analysis;
import io.github.claniel.stresstest.report.Hints;
import io.github.claniel.stresstest.report.Report;
import io.github.claniel.stresstest.report.ReportWriter;
import io.github.claniel.stresstest.run.Bot;
import io.github.claniel.stresstest.run.TestRun;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/** Holds the running test and everything that lives as long as the plugin. */
public final class Engine {

    static final String PENDING_FILE = "pending-cleanup.txt";
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private final JavaPlugin plugin;
    private final String bridgeClass;
    private Settings settings;
    private BotBridge bridge;
    private final TickClock clock = new TickClock();
    private Notices notices;
    private volatile TestRun run;
    /**
     * Bots of earlier tests. The server caches its status (with the player sample)
     * for a few seconds, so bots that just left can still be in it.
     */
    private final java.util.Set<UUID> pastBots = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final java.util.Set<String> pastNames = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile long pastNamesUntil;
    private Report lastReport;
    private String lastReportName;

    Engine(JavaPlugin plugin, String bridgeClass) {
        this.plugin = plugin;
        this.bridgeClass = bridgeClass;
    }

    void enable() throws ReflectiveOperationException {
        loadSettings(Bukkit.getConsoleSender());
        bridge = (BotBridge) Class.forName(bridgeClass, true, getClass().getClassLoader()).getConstructor().newInstance();
        notices = new Notices(this::isBot);
        var pm = Bukkit.getPluginManager();
        pm.registerEvents(clock, plugin);
        pm.registerEvents(new PingGuard(this::isBot, this::isBotName), plugin);
        pm.registerEvents(new BotListener(this::isBot, () -> run, settings.quietMessages(), settings.chatVisibleToPlayers()), plugin);
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> event.registrar().register(StressCommand.build(this), "Stress test the server with bots", List.of("sst")));
        cleanLeftovers();
        plugin.getLogger().info("Ready. Bot bridge for Minecraft " + bridge.target() + ". Limit: " + settings.maxBots()
                + " bots, " + io.github.claniel.stresstest.config.Durations.format(settings.maxDuration()) + ".");
    }

    void disable() {
        TestRun r = run;
        if (r != null) {
            r.finish("plugin disabled", true);
        }
        if (notices != null) {
            notices.hide();
        }
    }

    boolean loadSettings(CommandSender sender) {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        List<String> warnings = new ArrayList<>();
        settings = Settings.from(plugin.getConfig(), warnings);
        for (String w : warnings) {
            plugin.getLogger().warning("config.yml: " + w);
            if (!(sender instanceof org.bukkit.command.ConsoleCommandSender)) {
                sender.sendMessage(Component.text("config.yml: " + w, NamedTextColor.GOLD));
            }
        }
        return warnings.isEmpty();
    }

    Settings settings() {
        return settings;
    }

    TestRun run() {
        return run;
    }

    Report lastReport() {
        return lastReport;
    }

    String lastReportName() {
        return lastReportName;
    }

    boolean isBot(UUID id) {
        TestRun r = run;
        return r != null && r.isBot(id) || pastBots.contains(id);
    }

    boolean isBotName(String name) {
        TestRun r = run;
        return r != null && r.isBotName(name) || System.currentTimeMillis() < pastNamesUntil && pastNames.contains(name);
    }

    /** Starts a test, or returns why it cannot start. */
    String start(StartOptions options, CommandSender sender) {
        if (run != null) {
            return "A test is already running. Stop it first with /stresstest stop.";
        }
        if (options.world() != null && Bukkit.getWorld(options.world()) == null) {
            return "There is no world named " + options.world() + ".";
        }
        MainThreadSampler sampler = null;
        if (settings.samplerEnabled()) {
            sampler = new MainThreadSampler(Thread.currentThread(), clock, settings.samplerIntervalMs(),
                    Bukkit.getPluginManager().getPlugins(), plugin);
        }
        SparkStats spark = Bukkit.getPluginManager().getPlugin("spark") != null || classExists("me.lucko.spark.api.SparkProvider")
                ? connectSpark() : null;
        TestRun r = new TestRun(plugin, settings, bridge, options, clock, sampler, spark, notices, this::finished);
        writePending(r);
        run = r;
        plugin.getLogger().warning("Stress test started by " + sender.getName() + ".");
        if (sampler != null) {
            sampler.start();
        }
        r.begin();
        return null;
    }

    private static SparkStats connectSpark() {
        try {
            return SparkStats.connect();
        } catch (LinkageError e) {
            return null;
        }
    }

    private static boolean classExists(String name) {
        try {
            Class.forName(name, false, Engine.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    boolean stop(String reason) {
        TestRun r = run;
        if (r == null || r.phase() == TestRun.Phase.CLEANUP || r.phase() == TestRun.Phase.DONE) {
            return false;
        }
        r.finish(reason, false);
        return true;
    }

    // ---- After a test ----

    private void finished(TestRun r) {
        // Bot ids are random and never used by players, so they can be kept for good.
        if (pastBots.size() < 100_000) {
            for (Bot b : r.bots()) {
                pastBots.add(b.id);
            }
        }
        pastNames.clear();
        for (Bot b : r.bots()) {
            pastNames.add(b.name);
        }
        pastNamesUntil = System.currentTimeMillis() + 60_000;
        MainThreadSampler sampler = r.sampler();
        if (sampler != null) {
            sampler.stop();
        }
        try {
            Report report = buildReport(r);
            String name = FILE_TIME.format(r.startedAt()) + "-" + r.options().profile().id() + "-" + r.options().count();
            Path folder = plugin.getDataFolder().toPath().resolve(settings.reportFolder());
            ReportWriter.write(folder, name, report);
            lastReport = report;
            lastReportName = name;
            String where = "plugins/" + plugin.getName() + "/" + settings.reportFolder() + "/" + name;
            notices.tell(Component.text("[Stress test] ", NamedTextColor.RED)
                    .append(Component.text("Done. " + report.analysis().headline(), NamedTextColor.YELLOW)));
            notices.tell(Component.text("[Stress test] ", NamedTextColor.RED)
                    .append(Component.text("Report: " + where + ".md and .json", NamedTextColor.GRAY)));
            plugin.getLogger().info("report written: " + where + ".json");
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Could not write the report", e);
        }
        if (r.filesLeft() == 0) {
            try {
                Files.deleteIfExists(pendingFile());
            } catch (IOException e) {
                plugin.getLogger().warning("Could not delete " + PENDING_FILE + ": " + e.getMessage());
            }
        } else {
            plugin.getLogger().warning(r.filesLeft() + " bot files are still on disk. They are deleted at the next start.");
        }
        run = null;
    }

    private Report buildReport(TestRun r) {
        Analysis a = Analysis.of(r.samples());
        MainThreadSampler sampler = r.sampler();
        Map<String, Integer> plugins = sampler == null ? Map.of() : sampler.plugins();
        Map<String, Integer> parts = sampler == null ? Map.of() : sampler.parts();
        int samples = sampler == null ? 0 : sampler.samples();
        Map<String, Object> server = new LinkedHashMap<>();
        server.put("name", Bukkit.getName() + " " + Bukkit.getMinecraftVersion());
        server.put("software", Bukkit.getName());
        server.put("minecraftVersion", Bukkit.getMinecraftVersion());
        server.put("version", Bukkit.getVersion());
        server.put("bridge", bridge.target());
        server.put("viewDistance", Bukkit.getViewDistance());
        server.put("simulationDistance", Bukkit.getSimulationDistance());
        server.put("onlineMode", Bukkit.getOnlineMode());
        server.put("javaVersion", Runtime.version().feature());
        server.put("cpuThreads", Runtime.getRuntime().availableProcessors());
        server.put("plugins", Bukkit.getPluginManager().getPlugins().length);
        server.put("spark", r.spark() != null);
        Hints.Facts facts = new Hints.Facts(Bukkit.getViewDistance(), Bukkit.getSimulationDistance(), r.spark() != null);
        return new Report(plugin.getPluginMeta().getVersion(), server, r.testInfo(), r.samples(), a, samples,
                settings.samplerIntervalMs(), plugins, parts, r.cleanupInfo(), Hints.of(a, facts, plugins, parts, samples),
                settings.guideUrl());
    }

    // ---- Leftovers from a crash ----

    private Path pendingFile() {
        return plugin.getDataFolder().toPath().resolve(PENDING_FILE);
    }

    private void writePending(TestRun r) {
        List<String> lines = new ArrayList<>();
        lines.add("# Bots of the running stress test. Deleted after the cleanup. If the server stopped");
        lines.add("# during a test, their files are removed at the next start.");
        for (Bot b : r.bots()) {
            lines.add(b.id + " " + b.name);
        }
        try {
            BotFiles.writePending(pendingFile(), lines);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not write " + PENDING_FILE + ": " + e.getMessage());
        }
    }

    private void cleanLeftovers() {
        List<String[]> pending;
        try {
            pending = BotFiles.readPending(pendingFile());
        } catch (IOException e) {
            plugin.getLogger().warning("Could not read " + PENDING_FILE + ": " + e.getMessage());
            return;
        }
        if (pending.isEmpty()) {
            return;
        }
        List<UUID> ids = new ArrayList<>();
        int cache = 0;
        for (String[] line : pending) {
            UUID id = UUID.fromString(line[0]);
            ids.add(id);
            if (bridge.forget(id, line[1])) {
                cache++;
            }
        }
        List<Path> folders = new ArrayList<>();
        for (World w : Bukkit.getWorlds()) {
            folders.add(w.getWorldFolder().toPath());
        }
        File[] pluginFolders = plugin.getDataFolder().getAbsoluteFile().getParentFile().listFiles(File::isDirectory);
        if (settings.removePluginFiles() && pluginFolders != null) {
            for (File f : pluginFolders) {
                if (!f.getAbsoluteFile().equals(plugin.getDataFolder().getAbsoluteFile())) {
                    folders.add(f.toPath());
                }
            }
        }
        int deleted = 0;
        try {
            for (Path p : BotFiles.find(folders, ids)) {
                if (Files.deleteIfExists(p)) {
                    deleted++;
                }
            }
            Files.deleteIfExists(pendingFile());
        } catch (IOException e) {
            plugin.getLogger().warning("Could not clean up after the last test: " + e.getMessage());
            return;
        }
        plugin.getLogger().warning("The last stress test did not finish its cleanup. Removed " + deleted + " bot files and "
                + cache + " name cache entries now.");
    }
}
