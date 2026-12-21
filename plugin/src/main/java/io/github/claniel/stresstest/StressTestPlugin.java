package io.github.claniel.stresstest;

import java.util.logging.Level;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Entry point. This class only uses the plain Bukkit API, so on a server that
 * is not Paper it can still load and explain why it turns itself off.
 */
public final class StressTestPlugin extends JavaPlugin {

    private Engine engine;

    @Override
    public void onEnable() {
        Platform.Check check = Platform.check(Platform.versionFrom(getServer().getBukkitVersion()));
        if (!check.ok()) {
            for (String line : check.message()) {
                getLogger().severe(line);
            }
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        for (String line : check.message()) {
            getLogger().warning(line);
        }
        try {
            engine = new Engine(this, check.bridgeClass());
            engine.enable();
        } catch (LinkageError | ReflectiveOperationException | RuntimeException e) {
            getLogger().log(Level.SEVERE, "Could not start: this server build is not supported (" + e + ")."
                    + " Supported: Paper or Purpur " + String.join(", ", Platform.SUPPORTED) + ".", e);
            engine = null;
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        if (engine != null) {
            engine.disable();
            engine = null;
        }
    }
}
