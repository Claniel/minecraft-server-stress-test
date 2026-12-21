package io.github.claniel.stresstest.guard;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** The warning bar for staff while a test runs. */
public final class Notices {

    public static final String PERMISSION = "serverstresstest.notify";

    private final BossBar bar = BossBar.bossBar(Component.text("Stress test"), 0f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
    private final Set<UUID> showing = new HashSet<>();
    private final Predicate<UUID> isBot;

    public Notices(Predicate<UUID> isBot) {
        this.isBot = isBot;
    }

    public void update(String text, float progress) {
        bar.name(Component.text(text, NamedTextColor.WHITE));
        bar.progress(Math.max(0f, Math.min(1f, progress)));
        for (Player p : Bukkit.getOnlinePlayers()) {
            boolean show = !isBot.test(p.getUniqueId()) && p.hasPermission(PERMISSION);
            if (show && showing.add(p.getUniqueId())) {
                p.showBossBar(bar);
            } else if (!show && showing.remove(p.getUniqueId())) {
                p.hideBossBar(bar);
            }
        }
    }

    /** A chat line for everyone who may see test notices. */
    public void tell(Component message) {
        Bukkit.getConsoleSender().sendMessage(message);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!isBot.test(p.getUniqueId()) && p.hasPermission(PERMISSION)) {
                p.sendMessage(message);
            }
        }
    }

    public void hide() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (showing.contains(p.getUniqueId())) {
                p.hideBossBar(bar);
            }
        }
        showing.clear();
    }
}
