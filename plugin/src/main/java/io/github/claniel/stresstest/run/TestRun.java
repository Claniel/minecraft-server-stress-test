package io.github.claniel.stresstest.run;

import io.github.claniel.stresstest.BotNames;
import io.github.claniel.stresstest.Profile;
import io.github.claniel.stresstest.Spread;
import io.github.claniel.stresstest.StartOptions;
import io.github.claniel.stresstest.behave.Behaviours;
import io.github.claniel.stresstest.behave.RunContext;
import io.github.claniel.stresstest.bridge.BotBridge;
import io.github.claniel.stresstest.bridge.ClientUpdate;
import io.github.claniel.stresstest.config.Durations;
import io.github.claniel.stresstest.config.Settings;
import io.github.claniel.stresstest.guard.BlockJournal;
import io.github.claniel.stresstest.guard.Notices;
import io.github.claniel.stresstest.metrics.MainThreadSampler;
import io.github.claniel.stresstest.metrics.Sample;
import io.github.claniel.stresstest.metrics.SparkStats;
import io.github.claniel.stresstest.metrics.Stats;
import io.github.claniel.stresstest.metrics.TickClock;
import io.github.claniel.stresstest.move.Motor;
import io.github.claniel.stresstest.report.Analysis;
import java.io.File;
import java.net.InetAddress;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;

/**
 * One stress test, from the baseline to the cleanup. Everything here runs on
 * the main server thread, except the pre login event, which runs async like
 * for a real login.
 */
public final class TestRun implements RunContext {

    public enum Phase { BASELINE, BOTS, CLEANUP, DONE }

    /** At most this many bots are logging in at the same time. */
    static final int MAX_PENDING = 8;

    private static final Set<Material> FARM_BLOCKS = Set.of(Material.HOPPER, Material.FURNACE, Material.BLAST_FURNACE,
            Material.SMOKER, Material.DISPENSER, Material.DROPPER, Material.SPAWNER, Material.CRAFTER, Material.BREWING_STAND,
            Material.OBSERVER, Material.COMPARATOR, Material.REPEATER, Material.PISTON, Material.STICKY_PISTON);

    private final Plugin plugin;
    private final Settings settings;
    private final BotBridge bridge;
    private final StartOptions options;
    private final TickClock clock;
    private final MainThreadSampler sampler;
    private final SparkStats spark;
    private final Notices notices;
    private final Consumer<TestRun> onDone;
    private final World world;
    private final int centerX;
    private final int centerZ;
    private final int radius;
    private final int botViewDistance;
    private final List<Bot> bots = new ArrayList<>();
    private final Map<UUID, Bot> byId = new ConcurrentHashMap<>();
    private final Set<String> names = ConcurrentHashMap.newKeySet();
    private final BlockJournal journal = new BlockJournal(200_000);
    private final List<Entity> tracked = new ArrayList<>();
    private final List<Sample> samples = new ArrayList<>();
    private final Map<String, Integer> kickReasons = new LinkedHashMap<>();
    private final Map<String, Integer> refusalReasons = new LinkedHashMap<>();
    private final Instant startedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private final long startNanos = System.nanoTime();

    private volatile Phase phase = Phase.BASELINE;
    private BukkitTask task;
    private long botsStartNanos;
    private long tick;
    private int nextIndex;
    private int pending;
    private int joined;
    private int refused;
    private int lost;
    private int failed;
    private String endReason;
    private Instant endedAt;
    private long lastConsoleWarning;
    private List<Location> farms;
    private int nextFarm;
    private Map<String, Object> cleanup = Map.of();
    private List<Bot> removed = List.of();

    // The current sample window.
    private long windowStart = System.nanoTime();
    private int windowNewChunks;
    private int windowBlockChanges;
    private double windowMoved;
    private long windowBotTicks;
    private long windowWaitTicks;
    private long windowLogicNanos;
    private long packetsBefore;
    private long totalNewChunks;

    public TestRun(Plugin plugin, Settings settings, BotBridge bridge, StartOptions options, TickClock clock,
                   MainThreadSampler sampler, SparkStats spark, Notices notices, Consumer<TestRun> onDone) {
        this.plugin = plugin;
        this.settings = settings;
        this.bridge = bridge;
        this.options = options;
        this.clock = clock;
        this.sampler = sampler;
        this.spark = spark;
        this.notices = notices;
        this.onDone = onDone;
        this.world = options.world() == null ? Bukkit.getWorlds().getFirst() : Bukkit.getWorld(options.world());
        if (world == null) {
            throw new IllegalArgumentException("There is no world named " + options.world() + ".");
        }
        Location spawn = world.getSpawnLocation();
        this.centerX = options.centerAtSpawn() || options.centerX() == null ? spawn.getBlockX() : options.centerX();
        this.centerZ = options.centerAtSpawn() || options.centerZ() == null ? spawn.getBlockZ() : options.centerZ();
        this.radius = options.effectiveRadius();
        this.botViewDistance = settings.viewDistance() == Settings.SERVER_VIEW_DISTANCE
                ? world.getViewDistance() : settings.viewDistance();

        String runId = startedAt.toString() + ":" + System.nanoTime();
        SplittableRandom random = new SplittableRandom(runId.hashCode());
        for (int i = 0; i < options.count(); i++) {
            String name = BotNames.name(settings.nameBase(), i + 1, options.count());
            UUID id = BotNames.uuid(runId, name);
            Profile profile = options.profile() == Profile.MIXED
                    ? Behaviours.pick(settings.mixWeights(), random) : options.profile();
            Bot bot = new Bot(i, name, id, profile, random.nextLong());
            bots.add(bot);
            byId.put(id, bot);
            names.add(name);
        }
    }

    // ---- What the rest of the plugin asks ----

    public boolean isBot(UUID id) {
        return byId.containsKey(id);
    }

    public boolean isBotName(String name) {
        return names.contains(name);
    }

    public List<Bot> bots() {
        return Collections.unmodifiableList(bots);
    }

    public Phase phase() {
        return phase;
    }

    public StartOptions options() {
        return options;
    }

    public List<Sample> samples() {
        return samples;
    }

    public int online() {
        int n = 0;
        for (Bot b : bots) {
            if (b.online) {
                n++;
            }
        }
        return n;
    }

    // ---- Life cycle ----

    public void begin() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::onTick, 1, 1);
        if (options.baseline().isZero()) {
            startBots();
        }
        String text = String.format("Stress test started: %d bots, profile %s, %s (plus %s without bots first). Stop it with /stresstest stop.",
                options.count(), options.profile().id(), Durations.format(options.duration()), Durations.format(options.baseline()));
        notices.tell(Component.text("[Stress test] ", NamedTextColor.RED).append(Component.text(text, NamedTextColor.YELLOW)));
        plugin.getLogger().warning("Bots will join as " + bots.getFirst().name + " to " + bots.getLast().name
                + " in world " + world.getName() + " around " + centerX + ", " + centerZ + " (radius " + radius + ").");
        lastConsoleWarning = System.nanoTime();
    }

    private void startBots() {
        phase = Phase.BOTS;
        cutSample(Analysis.BASELINE);
        botsStartNanos = System.nanoTime();
    }

    private void onTick() {
        long now = System.nanoTime();
        if (phase == Phase.BASELINE) {
            if (now - startNanos >= options.baseline().toNanos()) {
                startBots();
            }
        } else if (phase == Phase.BOTS) {
            tick++;
            spawnMore(now);
            drive();
            if (now - botsStartNanos >= options.duration().toNanos()) {
                finish("time is up", false);
                return;
            }
            if (nextIndex >= bots.size() && pending == 0 && joined > 0 && online() == 0) {
                finish("all bots left", false);
                return;
            }
        }
        if (now - startNanos > settings.maxDuration().plus(options.baseline()).plusMinutes(1).toNanos()) {
            finish("safety time limit (limits.max-duration)", false);
            return;
        }
        if (now - windowStart >= settings.sampleEvery().toNanos()) {
            cutSample(phase == Phase.BASELINE ? Analysis.BASELINE : Analysis.BOTS);
        }
        if (clock.ticks() % 20 == 0) {
            updateNotices(now);
        }
    }

    private void updateNotices(long now) {
        String text;
        float progress;
        if (phase == Phase.BASELINE) {
            long left = Math.max(0, options.baseline().toSeconds() - (now - startNanos) / 1_000_000_000L);
            text = String.format("Stress test: measuring without bots, %ds", left);
            progress = 1f;
        } else {
            long total = options.duration().toSeconds();
            long left = Math.max(0, total - (now - botsStartNanos) / 1_000_000_000L);
            text = String.format("Stress test: %d bots (%s), %s left. /stresstest stop", online(), options.profile().id(),
                    Durations.format(Duration.ofSeconds(left)));
            progress = total == 0 ? 0 : (float) left / total;
        }
        notices.update(text, progress);
        if (now - lastConsoleWarning >= 60_000_000_000L) {
            lastConsoleWarning = now;
            plugin.getLogger().warning(text.replace("Stress test: ", "A stress test is running: "));
        }
    }

    // ---- Bots joining ----

    private void spawnMore(long now) {
        long rampNanos = options.ramp().toNanos();
        int target = rampNanos <= 0 ? bots.size()
                : (int) Math.min(bots.size(), Math.ceil(bots.size() * (double) (now - botsStartNanos + 1) / rampNanos));
        target = Math.max(1, target);
        while (nextIndex < target && pending < MAX_PENDING) {
            Bot bot = bots.get(nextIndex++);
            pending++;
            if (settings.loginEvents()) {
                try {
                    Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> preLogin(bot));
                } catch (IllegalPluginAccessException e) {
                    pending--;
                }
            } else {
                pending--;
                locate(bot, null);
            }
        }
    }

    /** The same event a real login fires, so login plugins see the bots. Runs async. */
    private void preLogin(Bot bot) {
        String refusal = null;
        try {
            InetAddress loopback = InetAddress.getLoopbackAddress();
            AsyncPlayerPreLoginEvent event = new AsyncPlayerPreLoginEvent(bot.name, loopback, bot.id, false);
            Bukkit.getPluginManager().callEvent(event);
            if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
                refusal = event.getLoginResult() + ": " + PlainTextComponentSerializer.plainText().serialize(event.kickMessage());
            }
        } catch (RuntimeException e) {
            refusal = "error in a login listener: " + e.getClass().getSimpleName();
        }
        String result = refusal;
        try {
            Bukkit.getScheduler().runTask(plugin, () -> {
                pending--;
                locate(bot, result);
            });
        } catch (IllegalPluginAccessException ignored) {
            // The plugin is shutting down, the bot never joined.
        }
    }

    private void locate(Bot bot, String refusal) {
        if (phase != Phase.BOTS) {
            return;
        }
        if (refusal != null) {
            refused++;
            bot.left = true;
            bot.leftReason = "refused at login";
            refusalReasons.merge(trim(refusal), 1, Integer::sum);
            return;
        }
        double[] p = Spread.point(bot.index, bots.size(), radius);
        int x = centerX + (int) Math.floor(p[0]);
        int z = centerZ + (int) Math.floor(p[1]);
        pending++;
        world.getChunkAtAsync(x >> 4, z >> 4, true).orTimeout(30, TimeUnit.SECONDS).whenComplete((chunk, error) -> {
            Runnable join = () -> guarded(bot, () -> {
                pending--;
                if (phase != Phase.BOTS) {
                    return;
                }
                if (error != null || chunk == null) {
                    failed++;
                    bot.left = true;
                    bot.leftReason = error instanceof TimeoutException ? "spawn chunk did not load in 30s" : "spawn chunk did not load";
                    if (failed == 1) {
                        plugin.getLogger().warning("Bot " + bot.name + " could not join: " + bot.leftReason + ".");
                    }
                    return;
                }
                join(bot, x, z);
            });
            if (Bukkit.isPrimaryThread()) {
                join.run();
            } else {
                try {
                    Bukkit.getScheduler().runTask(plugin, join);
                } catch (IllegalPluginAccessException ignored) {
                    // shutting down
                }
            }
        });
    }

    /**
     * Runs a join step and reports what goes wrong. Without this an error in a
     * future callback would vanish without a trace.
     */
    private void guarded(Bot bot, Runnable step) {
        try {
            step.run();
        } catch (RuntimeException | LinkageError e) {
            failed++;
            bot.left = true;
            bot.leftReason = "could not join: " + e.getClass().getSimpleName();
            if (failed == 1) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "Bot " + bot.name + " could not join", e);
            }
            if (e instanceof LinkageError) {
                bridgeBroken(e);
            }
        }
    }

    /** The bot bridge does not fit this server build: end the test with a clear reason. */
    private void bridgeBroken(Throwable e) {
        if (phase != Phase.BOTS) {
            return;
        }
        plugin.getLogger().severe("The bot bridge does not work on this server build (" + e.getClass().getSimpleName()
                + "). This Minecraft version is not supported yet. Ending the test.");
        finish("this server version is not supported yet (" + e.getClass().getSimpleName() + ")", false);
    }

    static Location safeSpot(World world, int x, int z) {
        if (world.getEnvironment() == World.Environment.NETHER) {
            int top = Math.min(120, world.getMaxHeight() - 3);
            for (int y = top; y > world.getMinHeight() + 1; y--) {
                Block feet = world.getBlockAt(x, y, z);
                if (feet.isPassable() && !feet.isLiquid() && feet.getRelative(0, 1, 0).isPassable()
                        && feet.getRelative(0, -1, 0).isSolid()) {
                    return new Location(world, x + 0.5, y, z + 0.5);
                }
            }
        }
        int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        return new Location(world, x + 0.5, Math.max(y + 1, world.getMinHeight() + 1), z + 0.5);
    }

    private void join(Bot bot, int x, int z) {
        Location at = safeSpot(world, x, z);
        at.setYaw(Spread.bearing(bot.index));
        Player player;
        try {
            player = bridge.spawn(bot.name, bot.id, at, botViewDistance);
        } catch (RuntimeException e) {
            failed++;
            bot.left = true;
            bot.leftReason = "could not join: " + e.getClass().getSimpleName();
            plugin.getLogger().warning("Bot " + bot.name + " could not join: " + e);
            return;
        } catch (LinkageError e) {
            failed++;
            bot.left = true;
            bot.leftReason = "could not join: " + e.getClass().getSimpleName();
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Bot " + bot.name + " could not join", e);
            bridgeBroken(e);
            return;
        }
        bot.player = player;
        bot.online = true;
        joined++;
        if (!player.isOnline()) {
            // Kicked while joining. The next client tick finishes the quit.
            return;
        }
        player.setGameMode(GameMode.SURVIVAL);
        player.setSleepingIgnored(true);
        player.playerListName(Component.text(BotNames.tabName(bot.name), NamedTextColor.GRAY));
        AttributeInstance health = player.getAttribute(Attribute.MAX_HEALTH);
        player.setHealth(health == null ? 20 : health.getValue());
        player.setFoodLevel(20);
        player.setSaturation(5);
        bot.home = player.getLocation();
        bot.motor.reset(player.getX(), player.getY(), player.getZ());
        bot.yaw = player.getYaw();
        bot.lastX = player.getX();
        bot.lastY = player.getY();
        bot.lastZ = player.getZ();
        bot.nextChat = tick + bot.random.nextInt(600, 6000);
        bot.behaviour = Behaviours.create(bot.profile);
        bot.behaviour.start(bot, this);
    }

    // ---- Every tick, for every bot ----

    private void drive() {
        for (Bot bot : bots) {
            if (bot.online) {
                try {
                    drive(bot);
                } catch (RuntimeException e) {
                    plugin.getLogger().warning("Bot " + bot.name + " hit an error and leaves the test: " + e);
                    bot.leftReason = "error: " + e.getClass().getSimpleName();
                    leave(bot, true);
                }
            }
        }
    }

    private void drive(Bot bot) {
        Player p = bot.player;
        ClientUpdate update = bridge.clientTick(p);
        if (update.disconnected() || !p.isOnline()) {
            if (bot.leftReason == null) {
                bot.leftReason = "disconnected";
            }
            leave(bot, false);
            return;
        }
        if (p.isDead()) {
            if (++bot.deadTicks >= 20) {
                bot.deadTicks = 0;
                bot.deaths++;
                bridge.respawn(p);
                bot.sendHome = true;
            }
            bridge.endClientTick(p);
            bridge.serverTick(p);
            return;
        }
        if (update.teleported() || Math.abs(p.getX() - bot.motor.x) > 8 || Math.abs(p.getZ() - bot.motor.z) > 8) {
            bot.motor.reset(p.getX(), p.getY(), p.getZ());
            if (bot.sendHome && update.teleported()) {
                bot.sendHome = false;
                if (bot.home != null && farFromHome(p, bot.home)) {
                    p.teleportAsync(bot.home);
                }
            }
        }
        if (update.knockback()) {
            bot.motor.push(update.vx(), update.vy(), update.vz());
        }

        long started = System.nanoTime();
        bot.flying = false;
        bot.behaviour.tick(bot, this);
        if (options.profile() == Profile.MIXED && bot.profile != Profile.CHAT && tick >= bot.nextChat) {
            bot.nextChat = tick + bot.random.nextInt(3000, 9000);
            List<String> messages = settings.chatMessages();
            chat(bot, messages.get(bot.random.nextInt(messages.size())));
        }
        Motor.World view = worldView(p.getWorld());
        if (bot.flying) {
            bot.motor.fly(view, bot.yaw, bot.pitch, bot.flySpeed);
        } else {
            bot.motor.walk(view, bot.yaw, bot.forward, bot.strafe, bot.jump, bot.sprint, p.isInWater());
        }
        windowLogicNanos += System.nanoTime() - started;

        boolean sprinting = bot.sprint && bot.forward > 0 && !bot.flying;
        if (p.isSprinting() != sprinting) {
            p.setSprinting(sprinting);
        }
        Motor m = bot.motor;
        boolean moved = Math.abs(m.x - bot.lastX) > 1e-4 || Math.abs(m.y - bot.lastY) > 1e-4 || Math.abs(m.z - bot.lastZ) > 1e-4;
        boolean turned = Math.abs(bot.yaw - bot.lastYaw) > 0.01 || Math.abs(bot.pitch - bot.lastPitch) > 0.01;
        if (moved || turned || ++bot.ticksSinceMovePacket >= 20) {
            double beforeX = p.getX();
            double beforeY = p.getY();
            double beforeZ = p.getZ();
            bridge.move(p, m.x, m.y, m.z, bot.yaw, bot.pitch, m.onGround, m.horizontalCollision);
            bot.ticksSinceMovePacket = 0;
            bot.lastX = m.x;
            bot.lastY = m.y;
            bot.lastZ = m.z;
            bot.lastYaw = bot.yaw;
            bot.lastPitch = bot.pitch;
            double dx = p.getX() - beforeX;
            double dy = p.getY() - beforeY;
            double dz = p.getZ() - beforeZ;
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d < 20) {
                bot.moved += d;
                windowMoved += d;
            }
        }
        bridge.endClientTick(p);
        bridge.serverTick(p);
        bot.activeTicks++;
        windowBotTicks++;
        if (m.waitingForChunk) {
            bot.waitTicks++;
            windowWaitTicks++;
        }
    }

    private static boolean farFromHome(Player p, Location home) {
        return !home.getWorld().equals(p.getWorld()) || p.getLocation().distanceSquared(home) > 256;
    }

    private static Motor.World worldView(World world) {
        return new Motor.World() {
            @Override
            public boolean free(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
                return !world.hasCollisionsIn(new BoundingBox(minX, minY, minZ, maxX, maxY, maxZ));
            }

            @Override
            public boolean loaded(int chunkX, int chunkZ) {
                return world.isChunkLoaded(chunkX, chunkZ);
            }
        };
    }

    private void leave(Bot bot, boolean remove) {
        if (remove && bot.player != null && bot.player.isOnline()) {
            bridge.remove(bot.player, "Stress test bot error");
        }
        bot.online = false;
        bot.left = true;
        lost++;
    }

    // ---- RunContext ----

    @Override
    public long tick() {
        return tick;
    }

    @Override
    public Settings settings() {
        return settings;
    }

    @Override
    public BotBridge bridge() {
        return bridge;
    }

    @Override
    public void track(Entity entity) {
        // Not saved with the chunk, so even an unloaded one is gone after a restart.
        entity.setPersistent(false);
        tracked.add(entity);
    }

    @Override
    public Location farmFor(Bot bot) {
        if (farms == null) {
            farms = findFarms();
        }
        if (farms.isEmpty()) {
            return null;
        }
        return farms.get(nextFarm++ % farms.size()).clone();
    }

    private List<Location> findFarms() {
        record Spot(Location at, int score) {
        }
        List<Spot> spots = new ArrayList<>();
        int range = settings.farmSearchRadius() >> 4;
        int cx = centerX >> 4;
        int cz = centerZ >> 4;
        for (org.bukkit.Chunk chunk : world.getLoadedChunks()) {
            if (Math.abs(chunk.getX() - cx) > range || Math.abs(chunk.getZ() - cz) > range) {
                continue;
            }
            int score = 0;
            Location first = null;
            for (BlockState state : chunk.getTileEntities(b -> FARM_BLOCKS.contains(b.getType()), false)) {
                score++;
                if (first == null) {
                    first = state.getLocation();
                }
            }
            for (Entity e : chunk.getEntities()) {
                if (e instanceof Animals || e instanceof Villager) {
                    score++;
                    if (first == null) {
                        first = e.getLocation();
                    }
                }
            }
            if (score >= 4 && first != null) {
                int x = first.getBlockX();
                int z = first.getBlockZ();
                spots.add(new Spot(safeSpot(world, x, z), score));
            }
        }
        spots.sort((a, b) -> Integer.compare(b.score(), a.score()));
        List<Location> out = new ArrayList<>();
        for (Spot s : spots) {
            out.add(s.at());
            if (out.size() >= 64) {
                break;
            }
        }
        return out;
    }

    @Override
    public void chat(Bot bot, String message) {
        bot.player.chat(message);
    }

    @Override
    public void command(Bot bot, String command) {
        bot.player.chat("/" + command);
    }

    // ---- Events from the listener ----

    public void blockChanged(Block block, BlockData before, Material after) {
        windowBlockChanges++;
        if (settings.restoreBlocks()) {
            journal.record(block, before, after);
        }
    }

    public void newChunk() {
        windowNewChunks++;
        totalNewChunks++;
    }

    public void botKicked(Player player, String reason) {
        Bot bot = byId.get(player.getUniqueId());
        if (bot != null && bot.leftReason == null) {
            bot.leftReason = "kicked: " + trim(reason);
        }
        kickReasons.merge(trim(reason), 1, Integer::sum);
    }

    public void playerJoined(Player player) {
        if (player.hasPermission(Notices.PERMISSION)) {
            player.sendMessage(Component.text("[Stress test] ", NamedTextColor.RED).append(Component.text(
                    "A stress test with " + options.count() + " bots is running. /stresstest status", NamedTextColor.YELLOW)));
        }
    }

    private static String trim(String s) {
        String t = s == null ? "" : s.replaceAll("\\s+", " ").trim();
        return t.length() > 120 ? t.substring(0, 120) : t;
    }

    // ---- Samples ----

    private void cutSample(String phaseName) {
        long now = System.nanoTime();
        double seconds = (now - windowStart) / 1e9;
        double[] ticks = clock.drain();
        long packets = 0;
        int online = 0;
        for (Bot b : bots) {
            if (b.player != null) {
                long n = bridge.packetsSent(b.player);
                if (n > b.lastPackets) {
                    b.lastPackets = n;
                }
                packets += b.lastPackets;
            }
            if (b.online) {
                online++;
            }
        }
        if (ticks.length > 0 && seconds > 0.5) {
            int chunks = 0;
            int entities = 0;
            int blockEntities = 0;
            for (World w : Bukkit.getWorlds()) {
                chunks += w.getChunkCount();
                entities += w.getEntityCount();
                blockEntities += w.getTileEntityCount();
            }
            Runtime rt = Runtime.getRuntime();
            int players = Bukkit.getOnlinePlayers().size() - online;
            samples.add(new Sample(
                    Stats.round((now - startNanos) / 1e9, 1),
                    phaseName,
                    online,
                    Math.max(0, players),
                    ticks.length,
                    Stats.round(Stats.mean(ticks), 2),
                    Stats.round(Stats.percentile(ticks, 95), 2),
                    Stats.round(Stats.max(ticks), 2),
                    Stats.round(Math.min(20, ticks.length / seconds), 2),
                    chunks,
                    entities,
                    blockEntities,
                    (rt.totalMemory() - rt.freeMemory()) >> 20,
                    rt.maxMemory() >> 20,
                    windowNewChunks,
                    windowBlockChanges,
                    Stats.round(Math.max(0, packets - packetsBefore) / seconds, 1),
                    online == 0 ? 0 : Stats.round(windowMoved / Math.max(1, online) / seconds, 2),
                    windowBotTicks == 0 ? 0 : Stats.round((double) windowWaitTicks / windowBotTicks, 3),
                    Stats.round(windowLogicNanos / 1e6 / ticks.length, 3),
                    spark == null ? -1 : Stats.round(safe(spark::mspt), 2),
                    spark == null ? -1 : Stats.round(safe(spark::tps), 2),
                    spark == null ? -1 : Stats.round(safe(spark::cpu), 3)));
        }
        windowStart = now;
        windowNewChunks = 0;
        windowBlockChanges = 0;
        windowMoved = 0;
        windowBotTicks = 0;
        windowWaitTicks = 0;
        windowLogicNanos = 0;
        packetsBefore = packets;
    }

    private static double safe(java.util.function.DoubleSupplier s) {
        try {
            return s.getAsDouble();
        } catch (RuntimeException | LinkageError e) {
            return -1;
        }
    }

    // ---- The end ----

    /**
     * Ends the test: bots leave, then their files, mobs, drops and blocks are
     * cleaned up and the report is written. With {@code now} (the plugin is
     * disabled) everything happens in this call.
     */
    public void finish(String reason, boolean now) {
        if (phase == Phase.CLEANUP || phase == Phase.DONE) {
            return;
        }
        if (phase == Phase.BOTS || phase == Phase.BASELINE) {
            cutSample(phase == Phase.BASELINE ? Analysis.BASELINE : Analysis.BOTS);
        }
        phase = Phase.CLEANUP;
        endReason = reason;
        endedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        if (task != null) {
            task.cancel();
        }
        List<Bot> gone = new ArrayList<>();
        for (Bot bot : bots) {
            if (bot.online) {
                bridge.remove(bot.player, "Stress test ended");
                bot.online = false;
                gone.add(bot);
            }
        }
        removed = gone;
        notices.hide();
        plugin.getLogger().info("Stress test ended (" + reason + "), " + gone.size() + " bots removed. Cleaning up.");
        if (now) {
            cleanUp(true);
        } else {
            try {
                // Two seconds, so quit handlers of other plugins have run.
                Bukkit.getScheduler().runTaskLater(plugin, () -> cleanUp(false), 40);
            } catch (IllegalPluginAccessException e) {
                cleanUp(true);
            }
        }
    }

    private void cleanUp(boolean now) {
        Cleanup c = new Cleanup(bots, removed.size());
        c.onMainThread(bridge, tracked, settings.restoreBlocks() ? journal : null, settings.removeMobs(), settings.removeDrops());
        tracked.clear();
        List<Path> worlds = new ArrayList<>();
        for (World w : Bukkit.getWorlds()) {
            worlds.add(w.getWorldFolder().toPath());
        }
        List<Path> pluginFolders = new ArrayList<>();
        Path own = plugin.getDataFolder().toPath().toAbsolutePath().normalize();
        if (settings.removePluginFiles()) {
            File[] folders = plugin.getDataFolder().getAbsoluteFile().getParentFile().listFiles(File::isDirectory);
            if (folders != null) {
                for (File f : folders) {
                    if (!f.toPath().toAbsolutePath().normalize().equals(own)) {
                        pluginFolders.add(f.toPath());
                    }
                }
            }
        }
        Runnable done = () -> {
            cleanup = c.asMap();
            filesLeft = c.filesLeft();
            phase = Phase.DONE;
            onDone.accept(this);
        };
        Runnable files = () -> {
            c.files(worlds, pluginFolders, plugin.getLogger());
            if (now) {
                done.run();
            } else {
                try {
                    Bukkit.getScheduler().runTask(plugin, done);
                } catch (IllegalPluginAccessException e) {
                    done.run();
                }
            }
        };
        if (now) {
            files.run();
        } else {
            try {
                Bukkit.getScheduler().runTaskAsynchronously(plugin, files);
            } catch (IllegalPluginAccessException e) {
                c.files(worlds, pluginFolders, plugin.getLogger());
                done.run();
            }
        }
    }

    private int filesLeft = -1;

    /** Bot files still on disk after the cleanup, or -1 before it finished. */
    public int filesLeft() {
        return filesLeft;
    }

    // ---- For the report ----

    public Map<String, Object> testInfo() {
        Map<String, Object> t = new LinkedHashMap<>();
        Map<Profile, Integer> mix = new EnumMap<>(Profile.class);
        for (Bot b : bots) {
            mix.merge(b.profile, 1, Integer::sum);
        }
        Map<String, Integer> mixNames = new LinkedHashMap<>();
        mix.forEach((k, v) -> mixNames.put(k.id(), v));
        t.put("profile", options.profile().id());
        t.put("profileMix", mixNames);
        t.put("botsRequested", options.count());
        t.put("duration", Durations.format(options.duration()));
        t.put("durationSeconds", options.duration().toSeconds());
        t.put("ramp", Durations.format(options.ramp()));
        t.put("baseline", Durations.format(options.baseline()));
        t.put("world", world.getName());
        t.put("centerX", centerX);
        t.put("centerZ", centerZ);
        t.put("radius", radius);
        t.put("botViewDistance", botViewDistance);
        t.put("startedAt", startedAt.toString());
        t.put("endedAt", String.valueOf(endedAt));
        t.put("endReason", endReason);
        t.put("botsJoined", joined);
        t.put("botsRefused", refused);
        t.put("botsLost", lost);
        t.put("botsFailed", failed);
        t.put("refusalReasons", refusalReasons);
        t.put("kickReasons", kickReasons);
        t.put("totalNewChunks", totalNewChunks);
        List<Map<String, Object>> list = new ArrayList<>();
        for (Bot b : bots) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", b.name);
            m.put("id", b.id.toString());
            m.put("profile", b.profile.id());
            m.put("joined", b.player != null);
            m.put("movedBlocks", Stats.round(b.moved, 1));
            m.put("deaths", b.deaths);
            m.put("waitingShare", b.activeTicks == 0 ? 0 : Stats.round((double) b.waitTicks / b.activeTicks, 3));
            m.put("left", b.leftReason);
            list.add(m);
        }
        t.put("bots", list);
        return t;
    }

    public Map<String, Object> cleanupInfo() {
        return cleanup;
    }

    public long totalNewChunks() {
        return totalNewChunks;
    }

    public int joined() {
        return joined;
    }

    public int refused() {
        return refused;
    }

    public int lost() {
        return lost;
    }

    public int pending() {
        return pending;
    }

    public int failed() {
        return failed;
    }

    public String endReason() {
        return endReason;
    }

    public Instant startedAt() {
        return startedAt;
    }

    public MainThreadSampler sampler() {
        return sampler;
    }

    public SparkStats spark() {
        return spark;
    }

    /** Seconds left in the current phase. */
    public long secondsLeft() {
        long now = System.nanoTime();
        if (phase == Phase.BASELINE) {
            return Math.max(0, options.baseline().toSeconds() + options.duration().toSeconds() - (now - startNanos) / 1_000_000_000L);
        }
        if (phase == Phase.BOTS) {
            return Math.max(0, options.duration().toSeconds() - (now - botsStartNanos) / 1_000_000_000L);
        }
        return 0;
    }
}
