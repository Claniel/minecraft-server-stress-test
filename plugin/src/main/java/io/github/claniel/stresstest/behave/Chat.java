package io.github.claniel.stresstest.behave;

import io.github.claniel.stresstest.run.Bot;
import java.util.List;

/** Chats and runs commands now and then, and otherwise idles near home. */
final class Chat implements Behaviour {

    private final Idle idle = new Idle();
    private long nextChat;
    private long nextCommand;

    @Override
    public void start(Bot bot, RunContext run) {
        nextChat = run.tick() + jitter(bot, run.settings().chatEvery().toSeconds() * 20);
        nextCommand = run.tick() + jitter(bot, run.settings().commandEvery().toSeconds() * 20);
    }

    static long jitter(Bot bot, long ticks) {
        return Math.max(20, (long) (ticks * bot.random.nextDouble(0.5, 1.5)));
    }

    @Override
    public void tick(Bot bot, RunContext run) {
        idle.tick(bot, run);
        long now = run.tick();
        if (now >= nextChat) {
            List<String> messages = run.settings().chatMessages();
            run.chat(bot, messages.get(bot.random.nextInt(messages.size())));
            nextChat = now + jitter(bot, run.settings().chatEvery().toSeconds() * 20);
        }
        List<String> commands = run.settings().commands();
        if (now >= nextCommand && !commands.isEmpty()) {
            run.command(bot, commands.get(bot.random.nextInt(commands.size())));
            nextCommand = now + jitter(bot, run.settings().commandEvery().toSeconds() * 20);
        }
    }
}
