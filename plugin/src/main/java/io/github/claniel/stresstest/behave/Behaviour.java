package io.github.claniel.stresstest.behave;

import io.github.claniel.stresstest.run.Bot;

/**
 * What a bot does. {@link #tick} runs once per server tick and sets the
 * bot's input (where to look, walk or fly). Actions like mining, placing,
 * attacking and chatting go through the normal server code for players.
 */
public interface Behaviour {

    /** Called once, right after the bot joined. */
    default void start(Bot bot, RunContext run) {
    }

    void tick(Bot bot, RunContext run);
}
