package ru.dragon;

import org.bukkit.ChatColor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Ранги хранятся в самом плагине (ranks.yml). Админ (OP) считается DRAGON. */
public class Ranks {
    public static final String[] ORDER = {"villager", "titan", "knight", "killer", "magister", "imperator", "dragon"};

    private static DragonDonate plugin;
    private static File file;
    private static final Map<UUID, String> cache = new ConcurrentHashMap<>();

    public static void init(DragonDonate pl) {
        plugin = pl;
        file = new File(pl.getDataFolder(), "ranks.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) {
            try { cache.put(UUID.fromString(k), y.getString(k)); } catch (Exception ignored) {}
        }
    }

    public static int index(String rank) {
        for (int i = 0; i < ORDER.length; i++) if (ORDER[i].equalsIgnoreCase(rank)) return i;
        return -1;
    }

    /** Название ранга игрока; "player" - без доната */
    public static String of(Player p) {
        if (Util.isAdmin(p)) return "dragon";
        return cache.getOrDefault(p.getUniqueId(), "player");
    }

    public static int idx(Player p) { return index(of(p)); }

    /** Ранг игрока не ниже указанного (админ - всегда да) */
    public static boolean has(Player p, String minRank) { return idx(p) >= index(minRank); }

    public static boolean canKit(Player p, String name) {
        if (Util.isAdmin(p)) return true;
        int k = index(name);
        return k >= 0 && idx(p) >= k;
    }

    public static void set(UUID u, String rank) {
        if (rank == null) cache.remove(u); else cache.put(u, rank);
        YamlConfiguration y = new YamlConfiguration();
        cache.forEach((k, v) -> y.set(k.toString(), v));
        try { y.save(file); } catch (IOException e) { e.printStackTrace(); }
    }

    public static long maxArea(DragonDonate pl, Player p) { return pl.getConfig().getLong("ranks." + of(p) + ".max-area", 30000); }

    public static int regions(DragonDonate pl, Player p) { return pl.getConfig().getInt("ranks." + of(p) + ".regions", 1); }

    public static int slots(DragonDonate pl, Player p) { return pl.getConfig().getInt("ranks." + of(p) + ".auction-slots", 3); }

    public static int homes(DragonDonate pl, Player p) { return pl.getConfig().getInt("ranks." + of(p) + ".homes", 1); }

    public static String prefix(Player p) {
        return ChatColor.translateAlternateColorCodes('&', plugin.getConfig().getString("ranks." + of(p) + ".prefix", ""));
    }

    /** Префикс в табе */
    public static void applyTab(Player p) {
        p.setPlayerListName(prefix(p) + p.getDisplayName());
    }
}
