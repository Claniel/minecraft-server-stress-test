package io.github.claniel.stresstest.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.destroystokyo.paper.event.server.GS4QueryEvent;
import com.destroystokyo.paper.event.server.PaperServerListPingEvent;
import com.destroystokyo.paper.network.StatusClient;
import java.lang.reflect.Proxy;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Bots must never be counted or listed in the server list ping or the query protocol. */
class PingGuardTest {

    private final List<Player> online = new ArrayList<>();
    private final Set<UUID> bots = new HashSet<>();
    private final Set<String> botNames = new HashSet<>();
    private PingGuard guard;

    private static Player player(String name, UUID id) {
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[] {Player.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getUniqueId" -> id;
            case "getName" -> name;
            case "hashCode" -> id.hashCode();
            case "equals" -> proxy == args[0];
            default -> null;
        });
    }

    private static StatusClient client() {
        InetSocketAddress address = new InetSocketAddress(InetAddress.getLoopbackAddress(), 50000);
        return (StatusClient) Proxy.newProxyInstance(StatusClient.class.getClassLoader(), new Class<?>[] {StatusClient.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getAddress", "getVirtualHost" -> address;
            case "getProtocolVersion" -> 774;
            case "isLegacy" -> false;
            default -> null;
        });
    }

    @BeforeEach
    void setUp() {
        for (int i = 1; i <= 3; i++) {
            online.add(player("Player" + i, UUID.randomUUID()));
        }
        for (int i = 1; i <= 20; i++) {
            UUID id = UUID.randomUUID();
            String name = String.format("Bot_Test%02d", i);
            bots.add(id);
            botNames.add(name);
            online.add(player(name, id));
        }
        guard = new PingGuard(bots::contains, botNames::contains, () -> online);
    }

    private PaperServerListPingEvent ping() {
        PaperServerListPingEvent event = new PaperServerListPingEvent(client(), Component.text("A server"), online.size(), 100, "Paper", 774, null);
        // The server lists up to 12 players, bots included.
        for (Player p : online.subList(0, 12)) {
            event.getListedPlayers().add(new PaperServerListPingEvent.ListedPlayerInfo(p.getName(), p.getUniqueId()));
        }
        return event;
    }

    private void assertNoBots(PaperServerListPingEvent event) {
        assertEquals(3, event.getNumPlayers());
        for (PaperServerListPingEvent.ListedPlayerInfo info : event.getListedPlayers()) {
            assertFalse(bots.contains(info.id()), info.name());
            assertFalse(info.name().startsWith("Bot_"), info.name());
        }
        assertEquals(3, event.getListedPlayers().size());
    }

    @Test
    void pingShowsOnlyRealPlayers() {
        PaperServerListPingEvent event = ping();
        guard.pingFirst(event);
        assertNoBots(event);
        guard.pingLast(event);
        assertNoBots(event);
    }

    @Test
    void anotherPluginCannotPutTheBotsBack() {
        PaperServerListPingEvent event = ping();
        guard.pingFirst(event);
        // A plugin in between sets the count to everyone online and lists a bot again.
        event.setNumPlayers(online.size());
        Player bot = online.get(5);
        event.getListedPlayers().add(new PaperServerListPingEvent.ListedPlayerInfo(bot.getName(), bot.getUniqueId()));
        guard.pingLast(event);
        assertNoBots(event);
    }

    @Test
    void aBotLeavingDuringThePingIsNotCounted() {
        PaperServerListPingEvent event = ping();
        // The count was taken with 23 online, then a bot left before the event ran.
        online.remove(online.size() - 1);
        guard.pingFirst(event);
        assertEquals(3, event.getNumPlayers());
    }

    @Test
    void otherPluginsCountsAreKept() {
        PaperServerListPingEvent event = ping();
        guard.pingFirst(event);
        event.setNumPlayers(1);
        guard.pingLast(event);
        assertEquals(1, event.getNumPlayers());
    }

    @Test
    void withoutBotsNothingChanges() {
        online.removeIf(p -> bots.contains(p.getUniqueId()));
        PaperServerListPingEvent event = new PaperServerListPingEvent(client(), Component.text("A server"), 3, 100, "Paper", 774, null);
        guard.pingFirst(event);
        guard.pingLast(event);
        assertEquals(3, event.getNumPlayers());
    }

    @Test
    void queryShowsOnlyRealPlayers() {
        List<String> names = new ArrayList<>();
        for (Player p : online) {
            names.add(p.getName());
        }
        GS4QueryEvent.QueryResponse response = GS4QueryEvent.QueryResponse.builder()
                .motd("A server").gameVersion("26.3").map("world").currentPlayers(online.size()).maxPlayers(100)
                .hostname("127.0.0.1").port(25565).players(names).serverVersion("Paper").build();
        GS4QueryEvent event = new GS4QueryEvent(GS4QueryEvent.QueryType.FULL, InetAddress.getLoopbackAddress(), response);
        guard.queryFirst(event);
        guard.queryLast(event);
        assertEquals(3, event.getResponse().getCurrentPlayers());
        assertEquals(3, event.getResponse().getPlayers().size());
        assertTrue(event.getResponse().getPlayers().stream().noneMatch(n -> n.startsWith("Bot_")));
        assertEquals("A server", event.getResponse().getMotd());
    }

    @Test
    void fixCountRules() {
        PingGuard.Counts c = new PingGuard.Counts(23, 3);
        assertEquals(3, PingGuard.fixCount(23, c, true));
        assertEquals(2, PingGuard.fixCount(2, c, true));
        assertEquals(3, PingGuard.fixCount(23, c, false));
        assertEquals(500, PingGuard.fixCount(500, c, false));
        assertEquals(7, PingGuard.fixCount(7, new PingGuard.Counts(7, 7), true));
    }
}
