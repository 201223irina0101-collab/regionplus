package ru.dragon;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import java.io.File;
import java.io.IOException;
import java.util.*;

public class PvpZones implements CommandExecutor, Listener {
    static class Zone {
        String name, world;
        int minX, maxX, minZ, maxZ;

        boolean contains(Location l) {
            return l.getWorld() != null && l.getWorld().getName().equals(world)
                    && l.getBlockX() >= minX && l.getBlockX() <= maxX
                    && l.getBlockZ() >= minZ && l.getBlockZ() <= maxZ;
        }
    }

    private final DragonDonate pl;
    private final File file;
    private final Map<String, Zone> zones = new LinkedHashMap<>();
    private final Map<UUID, Location> p1 = new HashMap<>(), p2 = new HashMap<>();

    public PvpZones(DragonDonate pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "zones.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("zones");
        if (s != null) {
            for (String k : s.getKeys(false)) {
                ConfigurationSection c = s.getConfigurationSection(k);
                Zone z = new Zone();
                z.name = c.getString("name"); z.world = c.getString("world");
                z.minX = c.getInt("minX"); z.maxX = c.getInt("maxX");
                z.minZ = c.getInt("minZ"); z.maxZ = c.getInt("maxZ");
                zones.put(k, z);
            }
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<String, Zone> en : zones.entrySet()) {
            String b = "zones." + en.getKey() + ".";
            Zone z = en.getValue();
            y.set(b + "name", z.name); y.set(b + "world", z.world);
            y.set(b + "minX", z.minX); y.set(b + "maxX", z.maxX);
            y.set(b + "minZ", z.minZ); y.set(b + "maxZ", z.maxZ);
        }
        try { y.save(file); } catch (IOException e) { e.printStackTrace(); }
    }

    private boolean inZone(Location l) {
        for (Zone z : zones.values()) if (z.contains(l)) return true;
        return false;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!Util.isAdmin(s)) { s.sendMessage("§cНет прав"); return true; }
        if (!(s instanceof Player p)) { s.sendMessage("Только для игроков"); return true; }
        if (c.getName().equals("pvpwand")) {
            p.getInventory().addItem(Util.wand(Material.STICK, "§cПалка PvP-зон", "pvp"));
            p.sendMessage("§aЛКМ - точка 1, ПКМ - точка 2, потом §e/pvpzone create <имя>");
            return true;
        }
        if (a.length == 0) { p.sendMessage("§e/pvpzone create <имя> | delete <имя> | list"); return true; }
        switch (a[0].toLowerCase()) {
            case "create": {
                if (a.length < 2) { p.sendMessage("§c/pvpzone create <имя>"); return true; }
                Location l1 = p1.get(p.getUniqueId()), l2 = p2.get(p.getUniqueId());
                if (l1 == null || l2 == null || !l1.getWorld().equals(l2.getWorld())) {
                    p.sendMessage("§cВыделите две точки палкой (/pvpwand)"); return true;
                }
                Zone z = new Zone();
                z.name = a[1]; z.world = l1.getWorld().getName();
                z.minX = Math.min(l1.getBlockX(), l2.getBlockX()); z.maxX = Math.max(l1.getBlockX(), l2.getBlockX());
                z.minZ = Math.min(l1.getBlockZ(), l2.getBlockZ()); z.maxZ = Math.max(l1.getBlockZ(), l2.getBlockZ());
                zones.put(a[1].toLowerCase(), z);
                save();
                p.sendMessage("§aЗона без PvP создана: " + a[1]);
                break;
            }
            case "delete":
                if (a.length < 2) return true;
                if (zones.remove(a[1].toLowerCase()) != null) { save(); p.sendMessage("§aУдалена"); }
                else p.sendMessage("§cНет такой зоны");
                break;
            case "list":
                p.sendMessage("§6Зоны: §f" + String.join(", ", zones.keySet()));
                break;
            default: p.sendMessage("§cНеизвестная подкоманда");
        }
        return true;
    }

    @EventHandler
    public void onWand(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (!"pvp".equals(Util.wandType(e.getItem()))) return;
        Player p = e.getPlayer();
        if (!Util.isAdmin(p)) return;
        if (e.getAction() == Action.LEFT_CLICK_BLOCK) {
            e.setCancelled(true);
            p1.put(p.getUniqueId(), e.getClickedBlock().getLocation());
            p.sendMessage("§aТочка 1 задана");
        } else if (e.getAction() == Action.RIGHT_CLICK_BLOCK) {
            e.setCancelled(true);
            p2.put(p.getUniqueId(), e.getClickedBlock().getLocation());
            p.sendMessage("§aТочка 2 задана");
        }
    }

    @EventHandler
    public void onDamage(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Entity d = e.getDamager();
        Player attacker = null;
        if (d instanceof Player pp) attacker = pp;
        else if (d instanceof Projectile pr && pr.getShooter() instanceof Player ps) attacker = ps;
        if (attacker == null) return;
        if (inZone(victim.getLocation()) || inZone(attacker.getLocation())) {
            e.setCancelled(true);
            attacker.sendMessage("§cЗдесь нельзя драться");
        }
    }

    @EventHandler
    public void onBreak(BlockBreakEvent e) {
        if (pl.getConfig().getBoolean("zones-protect-build", true) && !Util.isAdmin(e.getPlayer()) && inZone(e.getBlock().getLocation()))
            e.setCancelled(true);
    }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) {
        if (pl.getConfig().getBoolean("zones-protect-build", true) && !Util.isAdmin(e.getPlayer()) && inZone(e.getBlock().getLocation()))
            e.setCancelled(true);
    }
}
