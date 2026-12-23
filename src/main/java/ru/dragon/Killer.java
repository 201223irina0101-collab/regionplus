package ru.dragon;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import java.io.File;
import java.io.IOException;
import java.util.*;

/** Заказы на игроков: /killer <сумма> <ник> */
public class Killer implements CommandExecutor, Listener {
    private final DragonDonate pl;
    private final File file;
    private final Map<UUID, Long> bounties = new HashMap<>();

    public Killer(DragonDonate pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "bounties.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        for (String k : y.getKeys(false)) {
            try { bounties.put(UUID.fromString(k), y.getLong(k)); } catch (Exception ignored) {}
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        bounties.forEach((k, v) -> y.set(k.toString(), v));
        try { y.save(file); } catch (IOException e) { e.printStackTrace(); }
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 0 || a[0].equalsIgnoreCase("list")) {
            s.sendMessage("§c=== Заказы на игроков ===");
            if (bounties.isEmpty()) s.sendMessage("§7Заказов нет. Заказать: §e/killer <сумма> <ник>");
            List<Map.Entry<UUID, Long>> list = new ArrayList<>(bounties.entrySet());
            list.sort((x, y) -> Long.compare(y.getValue(), x.getValue()));
            for (Map.Entry<UUID, Long> en : list)
                s.sendMessage("§e" + Bukkit.getOfflinePlayer(en.getKey()).getName() + " §7- §6" + Util.fmt(en.getValue()));
            return true;
        }
        if (!(s instanceof Player p)) { s.sendMessage("Только для игроков"); return true; }
        if (a.length < 2) { p.sendMessage("§c/killer <сумма> <ник>"); return true; }
        long amt = Util.parseAmount(a[0]);
        long min = pl.getConfig().getLong("killer-min", 100);
        if (amt < min) { p.sendMessage("§cМинимальная сумма заказа: " + Util.fmt(min)); return true; }
        OfflinePlayer t = Bukkit.getOfflinePlayer(a[1]);
        if (!t.hasPlayedBefore() && !t.isOnline()) { p.sendMessage("§cИгрок не найден"); return true; }
        if (t.getUniqueId().equals(p.getUniqueId())) { p.sendMessage("§cНа себя нельзя"); return true; }
        if (!pl.eco().take(p.getUniqueId(), amt)) { p.sendMessage("§cНе хватает денег"); return true; }
        long total = bounties.merge(t.getUniqueId(), amt, Long::sum);
        save();
        Bukkit.broadcastMessage("§c[Киллер] §fНа игрока §e" + t.getName() + " §fразмещён заказ: §6" + Util.fmt(total) + " §7(заказал " + p.getName() + ")");
        return true;
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player dead = e.getEntity();
        Player k = dead.getKiller();
        if (k == null || k.equals(dead)) return;
        Long b = bounties.remove(dead.getUniqueId());
        if (b == null || b <= 0) return;
        pl.eco().add(k.getUniqueId(), b);
        save();
        Bukkit.broadcastMessage("§c[Киллер] §e" + k.getName() + " §fвыполнил заказ на §e" + dead.getName() + " §fи получил §6" + Util.fmt(b));
    }
}
