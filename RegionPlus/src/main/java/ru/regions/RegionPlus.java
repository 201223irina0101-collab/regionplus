package ru.regions;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;

public class RegionPlus extends JavaPlugin implements Listener, TabExecutor {

    private static final String PREFIX = ChatColor.GOLD + "[Приват] " + ChatColor.RESET;

    private final Map<String, Region> regions = new LinkedHashMap<>();
    private final Map<Material, Integer> tiers = new LinkedHashMap<>();
    private NamespacedKey key;
    private File file;
    private int maxRegions;

    static final class Region {
        final String id;
        final UUID owner;
        final Set<UUID> members = new HashSet<>();
        final String world;
        final int x, y, z, radius;

        Region(String id, UUID owner, String world, int x, int y, int z, int radius) {
            this.id = id; this.owner = owner; this.world = world;
            this.x = x; this.y = y; this.z = z; this.radius = radius;
        }

        boolean contains(String w, int bx, int bz) {
            return world.equals(w) && Math.abs(bx - x) <= radius && Math.abs(bz - z) <= radius;
        }

        boolean overlaps(String w, int cx, int cz, int r) {
            return world.equals(w) && Math.abs(cx - x) <= radius + r && Math.abs(cz - z) <= radius + r;
        }

        boolean isCenter(Block b) {
            return b.getWorld().getName().equals(world) && b.getX() == x && b.getY() == y && b.getZ() == z;
        }
    }

    // ---------- Жизненный цикл ----------

    @Override
    public void onEnable() {
        saveDefaultConfig();
        key = new NamespacedKey(this, "radius");
        file = new File(getDataFolder(), "regions.yml");
        maxRegions = getConfig().getInt("max-regions", 5);
        loadTiers();
        loadRegions();
        getServer().getPluginManager().registerEvents(this, this);
        PluginCommand cmd = getCommand("rg");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
    }

    private void loadTiers() {
        ConfigurationSection sec = getConfig().getConfigurationSection("blocks");
        if (sec == null) return;
        for (String k : sec.getKeys(false)) {
            Material m = Material.matchMaterial(k);
            if (m != null && m.isBlock()) tiers.put(m, sec.getInt(k));
            else getLogger().warning("Неизвестный блок в config.yml: " + k);
        }
    }

    private void loadRegions() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = y.getConfigurationSection("regions");
        if (sec == null) return;
        for (String id : sec.getKeys(false)) {
            ConfigurationSection s = sec.getConfigurationSection(id);
            if (s == null) continue;
            Region r = new Region(id, UUID.fromString(s.getString("owner")), s.getString("world"),
                    s.getInt("x"), s.getInt("y"), s.getInt("z"), s.getInt("radius"));
            for (String m : s.getStringList("members")) r.members.add(UUID.fromString(m));
            regions.put(id, r);
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Region r : regions.values()) {
            String p = "regions." + r.id + ".";
            y.set(p + "owner", r.owner.toString());
            y.set(p + "members", r.members.stream().map(UUID::toString).collect(Collectors.toList()));
            y.set(p + "world", r.world);
            y.set(p + "x", r.x);
            y.set(p + "y", r.y);
            y.set(p + "z", r.z);
            y.set(p + "radius", r.radius);
        }
        try {
            y.save(file);
        } catch (IOException ex) {
            getLogger().severe("Не удалось сохранить regions.yml: " + ex.getMessage());
        }
    }

    // ---------- Вспомогательное ----------

    private Region regionAt(Block b) {
        String w = b.getWorld().getName();
        for (Region r : regions.values()) if (r.contains(w, b.getX(), b.getZ())) return r;
        return null;
    }

    private Region regionAt(Location l) {
        return l.getWorld() == null ? null : regionAt(l.getBlock());
    }

    private boolean canBuild(Player p, Region r) {
        return p.hasPermission("regions.bypass") || r.owner.equals(p.getUniqueId()) || r.members.contains(p.getUniqueId());
    }

    private boolean isOwnerOrAdmin(Player p, Region r) {
        return r.owner.equals(p.getUniqueId()) || p.hasPermission("regions.admin");
    }

    private void msg(CommandSender s, String text) {
        s.sendMessage(PREFIX + text);
    }

    private void deny(Player p) {
        msg(p, ChatColor.RED + "Это чужая территория!");
    }

    private String nameOf(UUID id) {
        String n = Bukkit.getOfflinePlayer(id).getName();
        return n == null ? id.toString().substring(0, 8) : n;
    }

    private ItemStack makeItem(Material m, int radius) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        int side = radius * 2 + 1;
        meta.setDisplayName(ChatColor.GOLD + "Приват " + side + "x" + side);
        meta.setLore(List.of(ChatColor.GRAY + "Поставьте блок, чтобы", ChatColor.GRAY + "защитить территорию"));
        meta.getPersistentDataContainer().set(key, PersistentDataType.INTEGER, radius);
        it.setItemMeta(meta);
        return it;
    }

    private Integer radiusOf(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
    }

    // ---------- События ----------

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        Region at = regionAt(b);
        if (at != null && !canBuild(p, at)) {
            e.setCancelled(true);
            deny(p);
            return;
        }
        Integer radius = radiusOf(e.getItemInHand());
        if (radius == null) return;

        if (!p.hasPermission("regions.admin")) {
            long owned = regions.values().stream().filter(r -> r.owner.equals(p.getUniqueId())).count();
            if (owned >= maxRegions) {
                e.setCancelled(true);
                msg(p, ChatColor.RED + "Лимит приватов: " + maxRegions);
                return;
            }
        }
        String w = b.getWorld().getName();
        for (Region r : regions.values()) {
            if (r.overlaps(w, b.getX(), b.getZ(), radius)) {
                e.setCancelled(true);
                msg(p, ChatColor.RED + "Здесь приват пересекается с чужим или вашим другим приватом.");
                return;
            }
        }
        String id = UUID.randomUUID().toString().substring(0, 6);
        regions.put(id, new Region(id, p.getUniqueId(), w, b.getX(), b.getY(), b.getZ(), radius));
        save();
        int side = radius * 2 + 1;
        msg(p, ChatColor.GREEN + "Приват создан: " + side + "x" + side + ". Добавить друга: /rg add <ник>");
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        Region r = regionAt(b);
        if (r == null) return;

        if (r.isCenter(b)) {
            if (isOwnerOrAdmin(p, r)) {
                e.setDropItems(false);
                regions.remove(r.id);
                save();
                b.getWorld().dropItemNaturally(b.getLocation(), makeItem(b.getType(), r.radius));
                msg(p, ChatColor.YELLOW + "Приват удалён.");
            } else {
                e.setCancelled(true);
                deny(p);
            }
            return;
        }
        if (!canBuild(p, r)) {
            e.setCancelled(true);
            deny(p);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        Block b = e.getClickedBlock();
        Region r = regionAt(b);
        if (r == null || canBuild(e.getPlayer(), r)) return;
        Material t = b.getType();
        boolean protectedBlock = Tag.DOORS.isTagged(t) || Tag.TRAPDOORS.isTagged(t)
                || Tag.FENCE_GATES.isTagged(t) || Tag.BUTTONS.isTagged(t)
                || t == Material.LEVER || b.getState() instanceof InventoryHolder;
        if (protectedBlock) {
            e.setCancelled(true);
            deny(e.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        Region r = regionAt(e.getBlock());
        if (r != null && !canBuild(e.getPlayer(), r)) {
            e.setCancelled(true);
            deny(e.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        Region r = regionAt(e.getBlock());
        if (r != null && !canBuild(e.getPlayer(), r)) {
            e.setCancelled(true);
            deny(e.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> regionAt(b) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> regionAt(b) != null);
    }

    // ---------- Команды ----------

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (a.length == 0) {
            help(s);
            return true;
        }
        String sub = a[0].toLowerCase();

        if (sub.equals("give")) {
            if (!s.hasPermission("regions.admin")) { msg(s, ChatColor.RED + "Нет прав."); return true; }
            if (a.length < 3) { msg(s, "/rg give <игрок> <блок>"); return true; }
            Player t = Bukkit.getPlayerExact(a[1]);
            Material m = Material.matchMaterial(a[2]);
            if (t == null) { msg(s, ChatColor.RED + "Игрок не в сети."); return true; }
            if (m == null || !tiers.containsKey(m)) { msg(s, ChatColor.RED + "Такого блока нет в config.yml."); return true; }
            Map<Integer, ItemStack> left = t.getInventory().addItem(makeItem(m, tiers.get(m)));
            left.values().forEach(i -> t.getWorld().dropItemNaturally(t.getLocation(), i));
            msg(s, ChatColor.GREEN + "Выдано игроку " + t.getName() + ".");
            return true;
        }

        if (!(s instanceof Player)) { msg(s, "Только для игроков."); return true; }
        Player p = (Player) s;

        switch (sub) {
            case "list": {
                List<Region> mine = regions.values().stream()
                        .filter(r -> r.owner.equals(p.getUniqueId())).collect(Collectors.toList());
                if (mine.isEmpty()) { msg(p, "У вас нет приватов."); return true; }
                for (Region r : mine) {
                    msg(p, "#" + r.id + " — " + r.world + " " + r.x + " " + r.y + " " + r.z
                            + " (" + (r.radius * 2 + 1) + "x" + (r.radius * 2 + 1) + ")");
                }
                return true;
            }
            case "info": {
                Region r = regionAt(p.getLocation());
                if (r == null) { msg(p, "Здесь нет привата."); return true; }
                String members = r.members.isEmpty() ? "—"
                        : r.members.stream().map(this::nameOf).collect(Collectors.joining(", "));
                msg(p, "Владелец: " + nameOf(r.owner));
                msg(p, "Участники: " + members);
                msg(p, "Размер: " + (r.radius * 2 + 1) + "x" + (r.radius * 2 + 1) + ", id: " + r.id);
                return true;
            }
            case "add":
            case "remove": {
                if (a.length < 2) { msg(p, "/rg " + sub + " <ник>"); return true; }
                Region r = regionAt(p.getLocation());
                if (r == null || !isOwnerOrAdmin(p, r)) {
                    msg(p, ChatColor.RED + "Встаньте в свой приват.");
                    return true;
                }
                OfflinePlayer t = Bukkit.getOfflinePlayer(a[1]);
                if (!t.isOnline() && !t.hasPlayedBefore()) { msg(p, ChatColor.RED + "Игрок не найден."); return true; }
                if (sub.equals("add")) {
                    r.members.add(t.getUniqueId());
                    msg(p, ChatColor.GREEN + a[1] + " добавлен в приват.");
                } else {
                    r.members.remove(t.getUniqueId());
                    msg(p, ChatColor.YELLOW + a[1] + " удалён из привата.");
                }
                save();
                return true;
            }
            case "delete": {
                Region r = regionAt(p.getLocation());
                if (r == null || !isOwnerOrAdmin(p, r)) {
                    msg(p, ChatColor.RED + "Встаньте в свой приват.");
                    return true;
                }
                World w = Bukkit.getWorld(r.world);
                if (w != null) {
                    Block center = w.getBlockAt(r.x, r.y, r.z);
                    Material m = center.getType();
                    center.setType(Material.AIR);
                    w.dropItemNaturally(center.getLocation(), makeItem(m, r.radius));
                }
                regions.remove(r.id);
                save();
                msg(p, ChatColor.YELLOW + "Приват удалён.");
                return true;
            }
            default:
                help(s);
                return true;
        }
    }

    private void help(CommandSender s) {
        msg(s, "/rg info — информация о привате, где вы стоите");
        msg(s, "/rg list — ваши приваты");
        msg(s, "/rg add <ник> — добавить участника");
        msg(s, "/rg remove <ник> — убрать участника");
        msg(s, "/rg delete — удалить приват");
        if (s.hasPermission("regions.admin")) msg(s, "/rg give <игрок> <блок> — выдать блок привата");
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String label, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length == 1) {
            out.addAll(List.of("info", "list", "add", "remove", "delete"));
            if (s.hasPermission("regions.admin")) out.add("give");
        } else if (a.length == 2 && List.of("add", "remove", "give").contains(a[0].toLowerCase())) {
            Bukkit.getOnlinePlayers().forEach(pl -> out.add(pl.getName()));
        } else if (a.length == 3 && a[0].equalsIgnoreCase("give")) {
            tiers.keySet().forEach(m -> out.add(m.name()));
        }
        String last = a[a.length - 1].toLowerCase();
        return out.stream().filter(x -> x.toLowerCase().startsWith(last)).collect(Collectors.toList());
    }
}
