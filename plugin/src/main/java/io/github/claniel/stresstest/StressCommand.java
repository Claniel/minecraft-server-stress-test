package io.github.claniel.stresstest;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.claniel.stresstest.config.Durations;
import io.github.claniel.stresstest.config.Settings;
import io.github.claniel.stresstest.metrics.Sample;
import io.github.claniel.stresstest.report.Report;
import io.github.claniel.stresstest.run.Bot;
import io.github.claniel.stresstest.run.TestRun;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;

/** {@code /stresstest} (alias {@code /sst}). */
final class StressCommand {

    static final String PERMISSION = "serverstresstest.command";

    private static final List<String> OPTION_KEYS = List.of("radius=", "spacing=", "world=", "center=spawn", "ramp=", "baseline=");
    private static final List<String> DURATIONS = List.of("60s", "2m", "5m", "10m", "30m");

    private StressCommand() {
    }

    static LiteralCommandNode<CommandSourceStack> build(Engine engine) {
        return Commands.literal("stresstest")
                .requires(source -> source.getSender().hasPermission(PERMISSION))
                .executes(ctx -> help(ctx.getSource().getSender()))
                .then(Commands.literal("start")
                        .executes(ctx -> help(ctx.getSource().getSender()))
                        .then(Commands.argument("bots", IntegerArgumentType.integer(1, Settings.BOTS_CEILING))
                                .executes(ctx -> start(engine, ctx, ""))
                                .then(Commands.argument("options", StringArgumentType.greedyString())
                                        .suggests(StressCommand::suggest)
                                        .executes(ctx -> start(engine, ctx, StringArgumentType.getString(ctx, "options"))))))
                .then(Commands.literal("stop").executes(ctx -> stop(engine, ctx.getSource().getSender())))
                .then(Commands.literal("status").executes(ctx -> status(engine, ctx.getSource().getSender())))
                .then(Commands.literal("report").executes(ctx -> report(engine, ctx.getSource().getSender())))
                .then(Commands.literal("profiles").executes(ctx -> profiles(ctx.getSource().getSender())))
                .then(Commands.literal("reload").executes(ctx -> reload(engine, ctx.getSource().getSender())))
                .build();
    }

    private static void say(CommandSender to, String text) {
        to.sendMessage(Component.text(text, NamedTextColor.YELLOW));
    }

    private static void error(CommandSender to, String text) {
        to.sendMessage(Component.text(text, NamedTextColor.RED));
    }

    private static int help(CommandSender to) {
        say(to, "/stresstest start <bots> [profile] [duration] [radius=N] [spacing=N] [world=name] [center=x,z] [ramp=30s] [baseline=10s]");
        say(to, "/stresstest stop | status | report | profiles | reload");
        say(to, "Example: /stresstest start 50 mixed 5m");
        return Command.SINGLE_SUCCESS;
    }

    private static CompletableFuture<Suggestions> suggest(CommandContext<CommandSourceStack> ctx, SuggestionsBuilder builder) {
        String all = builder.getRemaining();
        int cut = all.lastIndexOf(' ') + 1;
        String last = all.substring(cut).toLowerCase(Locale.ROOT);
        SuggestionsBuilder b = builder.createOffset(builder.getStart() + cut);
        for (Profile p : Profile.values()) {
            if (p.id().startsWith(last)) {
                b.suggest(p.id());
            }
        }
        for (String d : DURATIONS) {
            if (d.startsWith(last)) {
                b.suggest(d);
            }
        }
        for (String k : OPTION_KEYS) {
            if (k.startsWith(last)) {
                b.suggest(k);
            }
        }
        if (last.startsWith("world=")) {
            for (World w : Bukkit.getWorlds()) {
                String s = "world=" + w.getName();
                if (s.toLowerCase(Locale.ROOT).startsWith(last)) {
                    b.suggest(s);
                }
            }
        }
        return b.buildFuture();
    }

    private static int start(Engine engine, CommandContext<CommandSourceStack> ctx, String rest) {
        CommandSender to = ctx.getSource().getSender();
        int count = IntegerArgumentType.getInteger(ctx, "bots");
        StartOptions.Result parsed = StartOptions.parse(count, rest, engine.settings());
        if (parsed.error() != null) {
            error(to, parsed.error());
            return 0;
        }
        String problem = engine.start(parsed.options(), to);
        if (problem != null) {
            error(to, problem);
            return 0;
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int stop(Engine engine, CommandSender to) {
        if (!engine.stop("stopped by command")) {
            error(to, "No test is running.");
            return 0;
        }
        say(to, "Stopping the test. The bots leave now, the report follows in a few seconds.");
        return Command.SINGLE_SUCCESS;
    }

    private static int status(Engine engine, CommandSender to) {
        TestRun r = engine.run();
        if (r == null) {
            say(to, "No test is running." + (engine.lastReportName() == null ? "" : " Last report: " + engine.lastReportName()));
            to.sendMessage(Component.text("status running=false", NamedTextColor.DARK_GRAY));
            return Command.SINGLE_SUCCESS;
        }
        int online = r.online();
        int moving = 0;
        for (Bot b : r.bots()) {
            if (b.moved > 2) {
                moving++;
            }
        }
        int chunks = 0;
        for (World w : Bukkit.getWorlds()) {
            chunks += w.getChunkCount();
        }
        String phase = r.phase().name().toLowerCase(Locale.ROOT);
        say(to, String.format(Locale.ROOT, "Test %s: %d of %d bots online, profile %s, %s left.", phase, online,
                r.options().count(), r.options().profile().id(), Durations.format(Duration.ofSeconds(r.secondsLeft()))));
        List<Sample> samples = r.samples();
        if (!samples.isEmpty()) {
            Sample s = samples.getLast();
            say(to, String.format(Locale.ROOT, "Last %ds: MSPT %.1f ms (p95 %.1f), TPS %.1f, %d chunks, %d entities, %d MB heap.",
                    Math.round(engine.settings().sampleEvery().toSeconds()), s.mspt(), s.msptP95(), s.tps(), s.chunks(),
                    s.entities(), s.memoryUsedMb()));
        }
        to.sendMessage(Component.text(String.format(Locale.ROOT,
                "status running=true phase=%s online=%d joined=%d pending=%d refused=%d failed=%d lost=%d moving=%d chunks=%d newChunks=%d",
                phase, online, r.joined(), r.pending(), r.refused(), r.failed(), r.lost(), moving, chunks, r.totalNewChunks()), NamedTextColor.DARK_GRAY));
        return Command.SINGLE_SUCCESS;
    }

    private static int report(Engine engine, CommandSender to) {
        Report report = engine.lastReport();
        if (report == null) {
            say(to, "No report yet. Run a test first.");
            return Command.SINGLE_SUCCESS;
        }
        say(to, report.analysis().headline());
        for (var hint : report.hints()) {
            to.sendMessage(Component.text("- " + hint.title() + ". ", NamedTextColor.GOLD)
                    .append(Component.text(hint.text(), NamedTextColor.GRAY)));
        }
        say(to, "Full report: plugins/ServerStressTest/" + engine.settings().reportFolder() + "/" + engine.lastReportName() + ".md");
        return Command.SINGLE_SUCCESS;
    }

    private static int profiles(CommandSender to) {
        for (Profile p : Profile.values()) {
            to.sendMessage(Component.text(p.id(), NamedTextColor.GOLD).append(Component.text(": " + p.description(), NamedTextColor.GRAY)));
        }
        return Command.SINGLE_SUCCESS;
    }

    private static int reload(Engine engine, CommandSender to) {
        if (engine.run() != null) {
            error(to, "Stop the running test before reloading the config.");
            return 0;
        }
        boolean clean = engine.loadSettings(to);
        say(to, clean ? "config.yml reloaded." : "config.yml reloaded with warnings, see above.");
        return Command.SINGLE_SUCCESS;
    }
}
