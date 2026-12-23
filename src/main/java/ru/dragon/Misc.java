package ru.dragon;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.*;
import java.io.File;
import java.io.IOException;
import java.util.*;

public class Misc implements CommandExecutor, Listener {
    private record Req(UUID from, long time) {}

    private final DragonDonate pl;
    private final File file;
    private final YamlConfiguration y;
    private final Set<UUID> vanished = new HashSet<>();
    private final Map<UUID, Req> tpa = new HashMap<>();

    public Misc(DragonDonate pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "data.yml");
        this.y = YamlConfiguration.loadConfiguration(file);
    }

    private void save() {
        try { y.save(file); } catch (IOException e) { e.printStackTrace(); }
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        String n = c.getName();
        if (n.equals("grant")) return grant(s, a);
        if (n.equals("bc")) {
            if (!Util.isAdmin(s)) { s.sendMessage("§cНет прав"); return true; }
            Bukkit.broadcastMessage("§6[Объявление] §f" + ChatColor.translateAlternateColorCodes('&', String.join(" ", a)));
            return true;
        }
        if (n.equals("warps")) { warpList(s); return true; }
        if (!(s instanceof Player p)) { s.sendMessage("Только для игроков"); return true; }
        switch (n) {
            case "warp": {
                if (a.length < 1) { warpList(p); return true; }
                Location loc = y.getLocation("warps." + a[0].toLowerCase());
                if (loc == null) { p.sendMessage("§cТакого варпа нет. /warps"); return true; }
                p.teleport(loc);
                p.sendMessage("§aТелепорт на варп §e" + a[0]);
                return true;
            }
            case "setwarp": {
                if (!Ranks.has(p, "imperator")) { p.sendMessage("§cВарпы могут ставить IMPERATOR и выше"); return true; }
                if (a.length < 1 || !a[0].matches("[\\p{L}0-9_]{2,20}")) { p.sendMessage("§c/setwarp <название>"); return true; }
                y.set("warps." + a[0].toLowerCase(), p.getLocation());
                save();
                p.sendMessage("§aВарп §e" + a[0] + " §aсоздан");
                return true;
            }
            case "delwarp": {
                if (!Util.isAdmin(p)) { p.sendMessage("§cНет прав"); return true; }
                if (a.length < 1) { p.sendMessage("§c/delwarp <название>"); return true; }
                y.set("warps." + a[0].toLowerCase(), null);
                save();
                p.sendMessage("§aУдалён");
                return true;
            }
            case "spawn": {
                Location sp = y.getLocation("spawn");
                p.teleport(sp != null ? sp : p.getWorld().getSpawnLocation());
                return true;
            }
            case "setspawn": {
                if (!Util.isAdmin(p)) { p.sendMessage("§cТолько админ"); return true; }
                y.set("spawn", p.getLocation());
                p.getWorld().setSpawnLocation(p.getLocation());
                save();
                p.sendMessage("§aСпавн установлен");
                return true;
            }
            case "tpa": {
                if (a.length < 1) { p.sendMessage("§c/tpa <ник>"); return true; }
                Player t = Bukkit.getPlayerExact(a[0]);
                if (t == null || t.equals(p) || (vanished.contains(t.getUniqueId()) && !Util.isAdmin(p))) { p.sendMessage("§cИгрок не найден"); return true; }
                if (Perks.tpOff.contains(t.getUniqueId()) && !Util.isAdmin(p)) { p.sendMessage("§cУ игрока отключены телепортации"); return true; }
                tpa.put(t.getUniqueId(), new Req(p.getUniqueId(), System.currentTimeMillis()));
                p.sendMessage("§aЗапрос отправлен игроку " + t.getName());
                t.sendMessage("§e" + p.getName() + " §aхочет телепортироваться к вам. §e/tpaccept §aили §e/tpdeny §7(60 сек)");
                return true;
            }
            case "tpaccept": {
                Req r = tpa.remove(p.getUniqueId());
                if (r == null || System.currentTimeMillis() - r.time() > 60_000) { p.sendMessage("§cНет активных запросов"); return true; }
                Player from = Bukkit.getPlayer(r.from());
                if (from == null) { p.sendMessage("§cИгрок вышел"); return true; }
                from.teleport(p);
                from.sendMessage("§aТелепорт к " + p.getName());
                p.sendMessage("§aПринято");
                return true;
            }
            case "tpdeny": {
                Req r = tpa.remove(p.getUniqueId());
                if (r != null) {
                    Player from = Bukkit.getPlayer(r.from());
                    if (from != null) from.sendMessage("§c" + p.getName() + " отклонил запрос");
                }
                p.sendMessage("§7Отклонено");
                return true;
            }
            case "vanish": {
                if (!Util.isAdmin(p)) { p.sendMessage("§cНет прав"); return true; }
                if (vanished.remove(p.getUniqueId())) {
                    for (Player o : Bukkit.getOnlinePlayers()) o.showPlayer(pl, p);
                    p.sendMessage("§aВаниш выключен");
                } else {
                    vanished.add(p.getUniqueId());
                    for (Player o : Bukkit.getOnlinePlayers()) if (!Util.isAdmin(o)) o.hidePlayer(pl, p);
                    p.sendMessage("§aВаниш включён - вас не видят игроки");
                }
                return true;
            }
            case "gm": {
                if (!Util.isAdmin(p)) { p.sendMessage("§cНет прав"); return true; }
                if (a.length < 1) { p.sendMessage("§c/gm <0|1|2|3> [ник]"); return true; }
                GameMode gm = parseGm(a[0]);
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : p;
                if (gm == null || t == null) { p.sendMessage("§cОшибка в аргументах"); return true; }
                t.setGameMode(gm);
                p.sendMessage("§aРежим " + gm.name() + " для " + t.getName());
                return true;
            }
            case "invsee": {
                if (!Util.isAdmin(p)) { p.sendMessage("§cНет прав"); return true; }
                Player t = a.length > 0 ? Bukkit.getPlayerExact(a[0]) : null;
                if (t == null) { p.sendMessage("§c/invsee <ник>"); return true; }
                p.openInventory(t.getInventory());
                return true;
            }
        }
        return true;
    }

    private GameMode parseGm(String s) {
        switch (s.toLowerCase()) {
            case "0": case "s": case "survival": return GameMode.SURVIVAL;
            case "1": case "c": case "creative": return GameMode.CREATIVE;
            case "2": case "a": case "adventure": return GameMode.ADVENTURE;
            case "3": case "sp": case "spectator": return GameMode.SPECTATOR;
        }
        return null;
    }

    private void warpList(CommandSender s) {
        ConfigurationSection w = y.getConfigurationSection("warps");
        s.sendMessage("§6Варпы: §f" + (w == null || w.getKeys(false).isEmpty() ? "нет" : String.join(", ", w.getKeys(false))));
    }

    private boolean grant(CommandSender s, String[] a) {
        if (s instanceof Player pl0 && !Ranks.has(pl0, "dragon")) { s.sendMessage("§c/grant доступен с ранга DRAGON"); return true; }
        if (a.length != 2) { s.sendMessage("§cИспользование: /grant <игрок> <ранг|player>"); return true; }
        String rank = a[1].toLowerCase();
        boolean clear = rank.equals("player") || rank.equals("none");
        if (!clear && Ranks.index(rank) < 0) {
            s.sendMessage("§cТакого ранга нет. Доступно: " + String.join(", ", Ranks.ORDER) + ", player (снять ранг)");
            return true;
        }
        OfflinePlayer t = Bukkit.getOfflinePlayer(a[0]);
        Ranks.set(t.getUniqueId(), clear ? null : rank);
        Player on = t.getPlayer();
        if (on != null) {
            Ranks.applyTab(on);
            on.sendMessage(clear ? "§7Ваш ранг снят" : "§aВам выдан ранг §e" + rank.toUpperCase() + "§a! Проверьте /rank и /kit");
        }
        s.sendMessage("§aИгроку " + a[0] + (clear ? ": ранг снят" : " выдан ранг §e" + rank.toUpperCase()));
        return true;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (!Util.isAdmin(p)) {
            for (UUID u : vanished) {
                Player v = Bukkit.getPlayer(u);
                if (v != null) p.hidePlayer(pl, v);
            }
        }
        if (!p.hasPlayedBefore()) {
            Location sp = y.getLocation("spawn");
            if (sp != null) p.teleport(sp);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { vanished.remove(e.getPlayer().getUniqueId()); }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        if (!e.isBedSpawn() && !e.isAnchorSpawn()) {
            Location sp = y.getLocation("spawn");
            if (sp != null) e.setRespawnLocation(sp);
        }
    }
}
