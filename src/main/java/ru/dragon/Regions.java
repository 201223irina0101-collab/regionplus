package ru.dragon;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import java.io.File;
import java.io.IOException;
import java.util.*;

public class Regions implements CommandExecutor, Listener {
    public static class Region {
        String name, ownerName, world;
        UUID owner;
        int minX, maxX, minZ, maxZ;
        Set<UUID> members = new HashSet<>();

        boolean contains(Location l) {
            return l.getWorld() != null && l.getWorld().getName().equals(world)
                    && l.getBlockX() >= minX && l.getBlockX() <= maxX
                    && l.getBlockZ() >= minZ && l.getBlockZ() <= maxZ;
        }

        long area() { return (long) (maxX - minX + 1) * (maxZ - minZ + 1); }

        boolean overlaps(Region o) {
            return world.equals(o.world) && minX <= o.maxX && maxX >= o.minX && minZ <= o.maxZ && maxZ >= o.minZ;
        }
    }

    private final DragonDonate pl;
    private final File file;
    private final Map<String, Region> regions = new LinkedHashMap<>();
    private final Map<UUID, Location> p1 = new HashMap<>(), p2 = new HashMap<>();

    public Regions(DragonDonate pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "regions.yml");
        load();
    }

    private void load() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("regions");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(k);
            Region r = new Region();
            r.name = c.getString("name");
            r.owner = UUID.fromString(c.getString("owner"));
            r.ownerName = c.getString("ownerName");
            r.world = c.getString("world");
            r.minX = c.getInt("minX"); r.maxX = c.getInt("maxX");
            r.minZ = c.getInt("minZ"); r.maxZ = c.getInt("maxZ");
            for (String m : c.getStringList("members")) r.members.add(UUID.fromString(m));
            regions.put(k, r);
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<String, Region> en : regions.entrySet()) {
            String b = "regions." + en.getKey() + ".";
            Region r = en.getValue();
            y.set(b + "name", r.name);
            y.set(b + "owner", r.owner.toString());
            y.set(b + "ownerName", r.ownerName);
            y.set(b + "world", r.world);
            y.set(b + "minX", r.minX); y.set(b + "maxX", r.maxX);
            y.set(b + "minZ", r.minZ); y.set(b + "maxZ", r.maxZ);
            List<String> ms = new ArrayList<>();
            for (UUID u : r.members) ms.add(u.toString());
            y.set(b + "members", ms);
        }
        try { y.save(file); } catch (IOException e) { e.printStackTrace(); }
    }

    private Region at(Location l) {
        for (Region r : regions.values()) if (r.contains(l)) return r;
        return null;
    }

    private boolean deny(Player p, Location l, boolean silent) {
        Region r = at(l);
        if (r == null) return false;
        if (Util.isAdmin(p)) return false;
        if (r.owner.equals(p.getUniqueId()) || r.members.contains(p.getUniqueId())) return false;
        if (!silent) p.sendMessage("§cЭто приват игрока §e" + r.ownerName + " §c(" + r.name + ")");
        return true;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Только для игроков"); return true; }
        if (c.getName().equals("rgg")) {
            p.getInventory().addItem(Util.wand(Material.WOODEN_SHOVEL, "§aЛопата привата", "claim"));
            p.sendMessage("§aЛКМ по блоку - точка 1, ПКМ по блоку - точка 2.");
            p.sendMessage("§aПотом: §e/rg claim <название>");
            return true;
        }
        if (a.length == 0) { help(p); return true; }
        switch (a[0].toLowerCase()) {
            case "claim": claim(p, a); break;
            case "delete": delete(p, a); break;
            case "list": list(p); break;
            case "info": info(p); break;
            case "addmember": member(p, a, true); break;
            case "removemember": member(p, a, false); break;
            default: help(p);
        }
        return true;
    }

    private void help(Player p) {
        p.sendMessage("§6/rgg §7- выдать лопату");
        p.sendMessage("§6/rg claim <имя> §7- заприватить выделенное");
        p.sendMessage("§6/rg delete <имя>  /rg list  /rg info");
        p.sendMessage("§6/rg addmember <имя> <ник>  /rg removemember <имя> <ник>");
    }

    private void claim(Player p, String[] a) {
        if (a.length < 2) { p.sendMessage("§c/rg claim <название>"); return; }
        String name = a[1];
        if (!name.matches("[\\p{L}0-9_]{2,20}")) { p.sendMessage("§cНазвание: 2-20 символов, буквы/цифры/_"); return; }
        String key = name.toLowerCase();
        if (regions.containsKey(key)) { p.sendMessage("§cТакой регион уже есть"); return; }
        Location l1 = p1.get(p.getUniqueId()), l2 = p2.get(p.getUniqueId());
        if (l1 == null || l2 == null) { p.sendMessage("§cСначала выделите две точки лопатой (/rgg)"); return; }
        if (!l1.getWorld().equals(l2.getWorld())) { p.sendMessage("§cТочки в разных мирах"); return; }
        Region r = new Region();
        r.name = name; r.owner = p.getUniqueId(); r.ownerName = p.getName(); r.world = l1.getWorld().getName();
        r.minX = Math.min(l1.getBlockX(), l2.getBlockX()); r.maxX = Math.max(l1.getBlockX(), l2.getBlockX());
        r.minZ = Math.min(l1.getBlockZ(), l2.getBlockZ()); r.maxZ = Math.max(l1.getBlockZ(), l2.getBlockZ());
        if (!Util.isAdmin(p)) {
            long count = regions.values().stream().filter(x -> x.owner.equals(p.getUniqueId())).count();
            int lim = Ranks.regions(pl, p);
            if (count >= lim) { p.sendMessage("§cЛимит приватов для вашего ранга: " + lim); return; }
            long max = Ranks.maxArea(pl, p);
            if (r.area() > max) {
                p.sendMessage("§cСлишком большой: " + Util.fmt(r.area()) + " блоков. Ваш максимум: " + Util.fmt(max));
                return;
            }
        }
        for (Region o : regions.values()) {
            if (o.overlaps(r)) { p.sendMessage("§cПересекается с регионом §e" + o.name + " §c(" + o.ownerName + ")"); return; }
        }
        regions.put(key, r);
        save();
        p.sendMessage("§aРегион §e" + name + " §aсоздан (" + Util.fmt(r.area()) + " блоков)");
    }

    private void delete(Player p, String[] a) {
        if (a.length < 2) { p.sendMessage("§c/rg delete <имя>"); return; }
        Region r = regions.get(a[1].toLowerCase());
        if (r == null) { p.sendMessage("§cНет такого региона"); return; }
        if (!r.owner.equals(p.getUniqueId()) && !Util.isAdmin(p)) { p.sendMessage("§cЭто не ваш регион"); return; }
        regions.remove(a[1].toLowerCase());
        save();
        p.sendMessage("§aРегион удалён");
    }

    private void list(Player p) {
        p.sendMessage("§6Ваши регионы:");
        for (Region r : regions.values())
            if (r.owner.equals(p.getUniqueId()) || r.members.contains(p.getUniqueId()))
                p.sendMessage("§e" + r.name + " §7- " + Util.fmt(r.area()) + " блоков" + (r.owner.equals(p.getUniqueId()) ? "" : " §7(участник)"));
    }

    private void info(Player p) {
        Region r = at(p.getLocation());
        if (r == null) { p.sendMessage("§7Здесь нет привата"); return; }
        List<String> names = new ArrayList<>();
        for (UUID u : r.members) names.add(String.valueOf(Bukkit.getOfflinePlayer(u).getName()));
        p.sendMessage("§6Регион §e" + r.name + " §6владелец §e" + r.ownerName + " §6размер §e" + Util.fmt(r.area()));
        p.sendMessage("§6Участники: §f" + (names.isEmpty() ? "нет" : String.join(", ", names)));
    }

    private void member(Player p, String[] a, boolean add) {
        if (a.length < 3) { p.sendMessage("§c/rg " + a[0] + " <регион> <ник>"); return; }
        Region r = regions.get(a[1].toLowerCase());
        if (r == null) { p.sendMessage("§cНет такого региона"); return; }
        if (!r.owner.equals(p.getUniqueId()) && !Util.isAdmin(p)) { p.sendMessage("§cЭто не ваш регион"); return; }
        OfflinePlayer t = Bukkit.getOfflinePlayer(a[2]);
        if (!t.hasPlayedBefore() && !t.isOnline()) { p.sendMessage("§cИгрок не найден"); return; }
        if (add) r.members.add(t.getUniqueId()); else r.members.remove(t.getUniqueId());
        save();
        p.sendMessage("§aГотово");
    }

    // ---- выделение лопатой ----
    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (e.getHand() == EquipmentSlot.HAND && "claim".equals(Util.wandType(e.getItem()))) {
            if (e.getAction() == Action.LEFT_CLICK_BLOCK) {
                e.setCancelled(true);
                p1.put(p.getUniqueId(), e.getClickedBlock().getLocation());
                selMsg(p, 1, e.getClickedBlock().getLocation());
            } else if (e.getAction() == Action.RIGHT_CLICK_BLOCK) {
                e.setCancelled(true);
                p2.put(p.getUniqueId(), e.getClickedBlock().getLocation());
                selMsg(p, 2, e.getClickedBlock().getLocation());
            }
            return;
        }
        if (e.getClickedBlock() == null) return;
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK || e.getAction() == Action.PHYSICAL) {
            if (deny(p, e.getClickedBlock().getLocation(), e.getAction() == Action.PHYSICAL)) e.setCancelled(true);
        }
    }

    private void selMsg(Player p, int n, Location l) {
        String m = "§aТочка " + n + ": " + l.getBlockX() + ", " + l.getBlockZ();
        Location o = n == 1 ? p2.get(p.getUniqueId()) : p1.get(p.getUniqueId());
        if (o != null && o.getWorld().equals(l.getWorld())) {
            long area = (long) (Math.abs(l.getBlockX() - o.getBlockX()) + 1) * (Math.abs(l.getBlockZ() - o.getBlockZ()) + 1);
            m += " §7(площадь " + Util.fmt(area) + ", ваш максимум " + Util.fmt(Ranks.maxArea(pl, p)) + ")";
        }
        p.sendMessage(m);
    }

    // ---- защита ----
    @EventHandler
    public void onBreak(BlockBreakEvent e) { if (deny(e.getPlayer(), e.getBlock().getLocation(), false)) e.setCancelled(true); }

    @EventHandler
    public void onPlace(BlockPlaceEvent e) { if (deny(e.getPlayer(), e.getBlock().getLocation(), false)) e.setCancelled(true); }

    @EventHandler
    public void onBucket(PlayerBucketEmptyEvent e) { if (deny(e.getPlayer(), e.getBlock().getLocation(), false)) e.setCancelled(true); }

    @EventHandler
    public void onBucketFill(PlayerBucketFillEvent e) { if (deny(e.getPlayer(), e.getBlock().getLocation(), false)) e.setCancelled(true); }

    @EventHandler
    public void onExplode(EntityExplodeEvent e) { e.blockList().removeIf(b -> at(b.getLocation()) != null); }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent e) { e.blockList().removeIf(b -> at(b.getLocation()) != null); }

    @EventHandler
    public void onBurn(BlockBurnEvent e) { if (at(e.getBlock().getLocation()) != null) e.setCancelled(true); }

    @EventHandler
    public void onIgnite(BlockIgniteEvent e) {
        if (e.getPlayer() == null && at(e.getBlock().getLocation()) != null) e.setCancelled(true);
    }
}
