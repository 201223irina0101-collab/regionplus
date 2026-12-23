package ru.dragon;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Возможности рангов: fly, feed, heal, repair, near, time, nick, tptoggle, ignore, clear, lightning, дома, чат с префиксом. */
public class Perks implements CommandExecutor, Listener {
    public static final Set<UUID> tpOff = new HashSet<>();

    private final DragonDonate pl;
    private final File hFile, nFile, iFile;
    private final YamlConfiguration homes, nicks;
    private final Map<UUID, Set<UUID>> ignores = new ConcurrentHashMap<>();

    public Perks(DragonDonate pl) {
        this.pl = pl;
        hFile = new File(pl.getDataFolder(), "homes.yml");
        nFile = new File(pl.getDataFolder(), "nicks.yml");
        iFile = new File(pl.getDataFolder(), "ignores.yml");
        homes = YamlConfiguration.loadConfiguration(hFile);
        nicks = YamlConfiguration.loadConfiguration(nFile);
        YamlConfiguration iy = YamlConfiguration.loadConfiguration(iFile);
        for (String k : iy.getKeys(false)) {
            try {
                Set<UUID> set = ConcurrentHashMap.newKeySet();
                for (String s : iy.getStringList(k)) set.add(UUID.fromString(s));
                ignores.put(UUID.fromString(k), set);
            } catch (Exception ignored) {}
        }
    }

    private void saveHomes() { try { homes.save(hFile); } catch (IOException e) { e.printStackTrace(); } }

    private void saveNicks() { try { nicks.save(nFile); } catch (IOException e) { e.printStackTrace(); } }

    private void saveIgnores() {
        YamlConfiguration y = new YamlConfiguration();
        ignores.forEach((k, v) -> {
            List<String> l = new ArrayList<>();
            for (UUID u : v) l.add(u.toString());
            y.set(k.toString(), l);
        });
        try { y.save(iFile); } catch (IOException e) { e.printStackTrace(); }
    }

    private boolean need(Player p, String rank) {
        if (Ranks.has(p, rank)) return true;
        p.sendMessage("§cЭта команда доступна с ранга §6" + rank.toUpperCase() + "+");
        return false;
    }

    private boolean fix(ItemStack it) {
        if (it == null || !(it.getItemMeta() instanceof Damageable d) || d.getDamage() == 0) return false;
        d.setDamage(0);
        it.setItemMeta(d);
        return true;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Только для игроков"); return true; }
        String uid = p.getUniqueId().toString();
        switch (c.getName()) {
            case "fly": {
                if (!need(p, "dragon")) return true;
                boolean on = !p.getAllowFlight();
                p.setAllowFlight(on);
                if (on) p.setFlying(true);
                p.sendMessage(on ? "§aПолёт включён" : "§7Полёт выключен");
                return true;
            }
            case "feed": {
                if (!need(p, "titan")) return true;
                p.setFoodLevel(20);
                p.setSaturation(20f);
                p.sendMessage("§aГолод восполнен");
                return true;
            }
            case "heal": {
                if (!need(p, "magister")) return true;
                p.setHealth(p.getMaxHealth());
                p.setFoodLevel(20);
                p.setFireTicks(0);
                p.sendMessage("§aЗдоровье восполнено");
                return true;
            }
            case "repair": {
                boolean all = a.length > 0 && a[0].equalsIgnoreCase("all");
                if (!need(p, all ? "magister" : "killer")) return true;
                if (all) {
                    int n = 0;
                    for (ItemStack it : p.getInventory().getContents()) if (fix(it)) n++;
                    p.sendMessage("§aПочинено предметов: " + n);
                } else {
                    p.sendMessage(fix(p.getInventory().getItemInMainHand()) ? "§aПредмет починен" : "§cЭтот предмет не нужно чинить");
                }
                return true;
            }
            case "near": {
                if (!need(p, "killer")) return true;
                int r = pl.getConfig().getInt("near-radius", 200);
                p.sendMessage("§6Игроки рядом (до " + r + " блоков):");
                int n = 0;
                for (Player o : p.getWorld().getPlayers()) {
                    if (o.equals(p) || !p.canSee(o)) continue;
                    double d = o.getLocation().distance(p.getLocation());
                    if (d <= r) { p.sendMessage("§e" + o.getName() + " §7- " + Math.round(d) + " м"); n++; }
                }
                if (n == 0) p.sendMessage("§7Никого нет");
                return true;
            }
            case "time": {
                if (!need(p, "killer")) return true;
                if (a.length < 1) { p.sendMessage("§c/time <day|noon|night|midnight|число>"); return true; }
                String v = a[a.length - 1].toLowerCase();
                long t;
                switch (v) {
                    case "day": t = 1000; break;
                    case "noon": t = 6000; break;
                    case "night": t = 13000; break;
                    case "midnight": t = 18000; break;
                    default:
                        try { t = Long.parseLong(v); } catch (Exception ex) { p.sendMessage("§c/time <day|noon|night|midnight|число>"); return true; }
                }
                p.getWorld().setTime(t);
                p.sendMessage("§aВремя установлено");
                return true;
            }
            case "nick": {
                if (!need(p, "magister")) return true;
                if (a.length < 1) { p.sendMessage("§c/nick <ник|off>"); return true; }
                if (a[0].equalsIgnoreCase("off")) {
                    nicks.set(uid, null);
                    p.setDisplayName(p.getName());
                    p.sendMessage("§aНик сброшен");
                } else {
                    if (!a[0].matches("[\\p{L}0-9_&]{3,16}")) { p.sendMessage("§cНик: 3-16 символов, буквы/цифры/_ (можно & цвета)"); return true; }
                    nicks.set(uid, a[0]);
                    p.setDisplayName(ChatColor.translateAlternateColorCodes('&', a[0]));
                    p.sendMessage("§aНовый ник: §f" + p.getDisplayName());
                }
                saveNicks();
                Ranks.applyTab(p);
                return true;
            }
            case "tptoggle": {
                if (!need(p, "magister")) return true;
                if (tpOff.remove(p.getUniqueId())) p.sendMessage("§aТелепортации к вам включены");
                else { tpOff.add(p.getUniqueId()); p.sendMessage("§7Телепортации к вам отключены"); }
                return true;
            }
            case "ignore": {
                if (!need(p, "knight")) return true;
                if (a.length < 1) { p.sendMessage("§c/ignore <ник>"); return true; }
                OfflinePlayer t = Bukkit.getOfflinePlayer(a[0]);
                if ((!t.hasPlayedBefore() && !t.isOnline()) || t.getUniqueId().equals(p.getUniqueId())) { p.sendMessage("§cИгрок не найден"); return true; }
                Set<UUID> set = ignores.computeIfAbsent(p.getUniqueId(), k -> ConcurrentHashMap.newKeySet());
                if (set.remove(t.getUniqueId())) p.sendMessage("§aВы больше не игнорируете " + t.getName());
                else { set.add(t.getUniqueId()); p.sendMessage("§aВы игнорируете " + t.getName() + " (его чат вы не видите)"); }
                saveIgnores();
                return true;
            }
            case "clear": {
                if (!need(p, "knight")) return true;
                p.getInventory().clear();
                p.sendMessage("§aИнвентарь очищен");
                return true;
            }
            case "lightning": {
                if (!need(p, "imperator")) return true;
                Location loc;
                if (a.length > 0) {
                    Player t = Bukkit.getPlayerExact(a[0]);
                    if (t == null) { p.sendMessage("§cИгрок не найден"); return true; }
                    loc = t.getLocation();
                } else {
                    org.bukkit.block.Block b = p.getTargetBlockExact(100);
                    loc = b != null ? b.getLocation() : p.getLocation();
                }
                p.getWorld().strikeLightning(loc);
                return true;
            }
            case "sethome": {
                String name = a.length > 0 ? a[0].toLowerCase() : "home";
                if (!name.matches("[\\p{L}0-9_]{1,16}")) { p.sendMessage("§cНазвание: до 16 символов, буквы/цифры/_"); return true; }
                ConfigurationSection sec = homes.getConfigurationSection(uid);
                int count = sec == null ? 0 : sec.getKeys(false).size();
                boolean exists = sec != null && sec.contains(name);
                int lim = Ranks.homes(pl, p);
                if (!exists && count >= lim) { p.sendMessage("§cЛимит домов для вашего ранга: " + lim); return true; }
                homes.set(uid + "." + name, p.getLocation());
                saveHomes();
                p.sendMessage("§aДом §e" + name + " §aустановлен §7(" + (exists ? count : count + 1) + "/" + lim + ")");
                return true;
            }
            case "home": {
                String name = a.length > 0 ? a[0].toLowerCase() : "home";
                Location loc = homes.getLocation(uid + "." + name);
                if (loc == null) { p.sendMessage("§cТакого дома нет. Список: /homes"); return true; }
                p.teleport(loc);
                p.sendMessage("§aТелепорт домой: §e" + name);
                return true;
            }
            case "delhome": {
                if (a.length < 1) { p.sendMessage("§c/delhome <название>"); return true; }
                String name = a[0].toLowerCase();
                if (homes.getLocation(uid + "." + name) == null) { p.sendMessage("§cТакого дома нет"); return true; }
                homes.set(uid + "." + name, null);
                saveHomes();
                p.sendMessage("§aДом удалён");
                return true;
            }
            case "homes": {
                ConfigurationSection sec = homes.getConfigurationSection(uid);
                int count = sec == null ? 0 : sec.getKeys(false).size();
                p.sendMessage("§6Ваши дома §7(" + count + "/" + Ranks.homes(pl, p) + "): §f"
                        + (sec == null || count == 0 ? "нет" : String.join(", ", sec.getKeys(false))));
                return true;
            }
            case "rank": {
                String r = Ranks.of(p);
                p.sendMessage("§6Ваш ранг: §e" + (r.equals("player") ? "обычный игрок" : r.toUpperCase()));
                p.sendMessage("§7Приватов: §f" + Ranks.regions(pl, p) + " §7| макс. площадь: §f" + Util.fmt(Ranks.maxArea(pl, p))
                        + " §7| слотов на аукционе: §f" + Ranks.slots(pl, p) + " §7| домов: §f" + Ranks.homes(pl, p));
                return true;
            }
        }
        return true;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        String nick = nicks.getString(p.getUniqueId().toString());
        if (nick != null) p.setDisplayName(ChatColor.translateAlternateColorCodes('&', nick));
        Ranks.applyTab(p);
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent e) {
        Player p = e.getPlayer();
        e.setFormat(Ranks.prefix(p) + "%1$s§7: §f%2$s");
        e.getRecipients().removeIf(r -> {
            Set<UUID> set = ignores.get(r.getUniqueId());
            return set != null && set.contains(p.getUniqueId());
        });
    }
}
