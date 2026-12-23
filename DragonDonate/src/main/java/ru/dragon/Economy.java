package ru.dragon;

import org.bukkit.configuration.file.YamlConfiguration;
import java.io.File;
import java.io.IOException;
import java.util.*;

public class Economy {
    private final DragonDonate pl;
    private final File file;
    private final Map<UUID, Long> bal = new HashMap<>();
    private boolean dirty;

    public Economy(DragonDonate pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "balances.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) {
            try { bal.put(UUID.fromString(k), y.getLong(k)); } catch (Exception ignored) {}
        }
    }

    public long get(UUID u) {
        return bal.computeIfAbsent(u, k -> { dirty = true; return pl.getConfig().getLong("start-balance", 1000); });
    }

    public boolean has(UUID u, long a) { return get(u) >= a; }

    public void add(UUID u, long a) { bal.put(u, get(u) + a); dirty = true; }

    public boolean take(UUID u, long a) {
        if (get(u) < a) return false;
        bal.put(u, get(u) - a);
        dirty = true;
        return true;
    }

    public void set(UUID u, long a) { bal.put(u, a); dirty = true; }

    public Map<UUID, Long> all() { return bal; }

    public void save() {
        if (!dirty) return;
        YamlConfiguration out = new YamlConfiguration();
        bal.forEach((k, v) -> out.set(k.toString(), v));
        try { out.save(file); dirty = false; } catch (IOException e) { e.printStackTrace(); }
    }
}
