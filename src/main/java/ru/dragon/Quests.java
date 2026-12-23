package ru.dragon;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Цепочка квестов в меню /quests. Квесты создаёт и меняет только админ.
 * Каждый следующий квест открывается после выполнения предыдущего.
 */
public class Quests implements CommandExecutor, Listener {
    static class Q {
        int id, amount;
        String type, target, name, reward;
        Material icon;
    }

    static class Holder implements InventoryHolder {
        Inventory inv;
        List<Q> list;
        @Override public Inventory getInventory() { return inv; }
    }

    private static final List<String> TYPES = Arrays.asList("BRING", "BREED", "CRAFT", "MINE", "KILL");
    private static final int MAX_QUESTS = 45;
    private static final int REWARD_SLOT = 49;

    private final DragonDonate pl;
    private final File qFile, pFile;
    private YamlConfiguration cfg, prog;
    private final List<Q> chain = new ArrayList<>();
    private int nextId = 1;
    private String finalReward = "";
    private boolean dirty;

    public Quests(DragonDonate pl) {
        this.pl = pl;
        qFile = new File(pl.getDataFolder(), "quest_chain.yml");
        pFile = new File(pl.getDataFolder(), "quest_progress.yml");
        cfg = YamlConfiguration.loadConfiguration(qFile);
        prog = YamlConfiguration.loadConfiguration(pFile);
        nextId = cfg.getInt("next", 1);
        finalReward = cfg.getString("final-reward", "");
        ConfigurationSection s = cfg.getConfigurationSection("quests");
        if (s != null) {
            for (String k : s.getKeys(false)) {
                Q q = new Q();
                q.id = Integer.parseInt(k);
                q.type = s.getString(k + ".type");
                q.target = s.getString(k + ".target");
                q.amount = s.getInt(k + ".amount");
                q.name = s.getString(k + ".name");
                q.reward = s.getString(k + ".reward", "");
                q.icon = iconFor(q);
                chain.add(q);
            }
            chain.sort(Comparator.comparingInt(x -> x.id));
        }
        Bukkit.getScheduler().runTaskTimer(pl, () -> flush(), 600L, 600L);
    }

    // ---------- хранение ----------
    private void saveCfg() {
        cfg.set("next", nextId);
        cfg.set("final-reward", finalReward);
        cfg.set("quests", null);
        for (Q q : chain) {
            String b = "quests." + q.id + ".";
            cfg.set(b + "type", q.type);
            cfg.set(b + "target", q.target);
            cfg.set(b + "amount", q.amount);
            cfg.set(b + "name", q.name);
            cfg.set(b + "reward", q.reward);
        }
        try { cfg.save(qFile); } catch (IOException e) { e.printStackTrace(); }
    }

    public void flush() {
        if (!dirty) return;
        try { prog.save(pFile); dirty = false; } catch (IOException e) { e.printStackTrace(); }
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent e) {
        if (e.getPlugin().equals(pl)) flush();
    }

    // ---------- вспомогательное ----------
    private Material iconFor(Q q) {
        Material m = null;
        if (q.type.equals("BREED") || q.type.equals("KILL")) m = Material.matchMaterial(q.target + "_SPAWN_EGG");
        else m = Material.matchMaterial(q.target);
        return (m == null || !m.isItem()) ? Material.PAPER : m;
    }

    private static String pretty(String t) {
        String s = t.toLowerCase().replace('_', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String verb(String type) {
        switch (type) {
            case "BRING": return "принести";
            case "BREED": return "развести";
            case "CRAFT": return "скрафтить";
            case "MINE": return "добыть";
            default: return "убить";
        }
    }

    private String shownName(Q q) {
        return q.name != null ? ChatColor.translateAlternateColorCodes('&', q.name) : pretty(q.target);
    }

    private int done(UUID u, Q q) { return prog.getInt(u + "." + q.id, 0); }

    private boolean complete(UUID u, Q q) { return done(u, q) >= q.amount; }

    private Q current(UUID u) {
        for (Q q : chain) if (!complete(u, q)) return q;
        return null;
    }

    private void run(Player p, String cmds) {
        if (cmds == null || cmds.isEmpty()) return;
        for (String c : cmds.split(";")) {
            c = c.trim();
            if (!c.isEmpty()) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c.replace("%player%", p.getName()));
        }
    }

    private void addProgress(Player p, Q q, int n) {
        UUID u = p.getUniqueId();
        int now = Math.min(q.amount, done(u, q) + n);
        prog.set(u + "." + q.id, now);
        dirty = true;
        if (now >= q.amount) finish(p, q);
    }

    private void finish(Player p, Q q) {
        p.sendMessage("§aКвест выполнен: §e" + shownName(q));
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        run(p, q.reward);
        if (current(p.getUniqueId()) == null) p.sendMessage("§6Все квесты пройдены! Заберите награду в меню §e/quests");
        flush();
    }

    private void track(Player p, String type, String target, int n) {
        Q q = current(p.getUniqueId());
        if (q == null || !q.type.equals(type) || !q.target.equals(target)) return;
        addProgress(p, q, n);
    }

    // ---------- меню ----------
    private ItemStack item(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta mm = it.getItemMeta();
        mm.setDisplayName(name);
        mm.setLore(lore);
        it.setItemMeta(mm);
        return it;
    }

    public void open(Player p) {
        UUID u = p.getUniqueId();
        Holder h = new Holder();
        h.list = new ArrayList<>(chain);
        Inventory inv = Bukkit.createInventory(h, 54, "§9§lКВЕСТЫ");
        h.inv = inv;
        Q cur = current(u);
        for (int i = 0; i < Math.min(MAX_QUESTS, chain.size()); i++) inv.setItem(i, questItem(p, chain.get(i), cur));
        for (int i = 45; i < 54; i++) inv.setItem(i, item(Material.GRAY_STAINED_GLASS_PANE, " ", new ArrayList<>()));
        inv.setItem(REWARD_SLOT, rewardItem(u, cur));
        p.openInventory(inv);
    }

    private ItemStack questItem(Player p, Q q, Q cur) {
        UUID u = p.getUniqueId();
        boolean isDone = complete(u, q);
        boolean isCurrent = cur != null && cur.id == q.id;
        if (!isDone && !isCurrent) {
            return item(Material.BARRIER, "§c§lНЕДОСТУПНО",
                    Arrays.asList("§cДля начала выполните", "§cпредыдущие задания"));
        }
        List<String> lore = new ArrayList<>();
        lore.add(" ");
        lore.add("§7Для выполнения данного квеста");
        lore.add("§7Вам нужно " + verb(q.type) + ":");
        lore.add("§6" + pretty(q.target));
        lore.add(" ");
        lore.add("§7Прогресс: §a" + done(u, q) + "/" + q.amount);
        lore.add("§7Статус: " + (isDone ? "§aВыполнено" : "§eВ процессе"));
        lore.add(" ");
        if (isDone) {
            lore.add("§aВы уже прошли квест");
        } else {
            if (q.type.equals("BRING")) lore.add("§eЛКМ §7- сдать предметы");
            lore.add("§7Пропустить квест: §6" + pl.getConfig().getString("quest-skip-rank", "MAGISTER") + "+ §7(ПКМ)");
        }
        return item(q.icon, "§6§l" + shownName(q), lore);
    }

    private ItemStack rewardItem(UUID u, Q cur) {
        if (chain.isEmpty() || cur != null) {
            return item(Material.CHEST, "§bНаграда:", Arrays.asList("§cПройдите этап, чтобы забрать"));
        }
        if (prog.getBoolean(u + ".final")) {
            return item(Material.CHEST, "§bНаграда:", Arrays.asList("§7Награда уже получена"));
        }
        return item(Material.ENDER_CHEST, "§a§lЗАБРАТЬ НАГРАДУ", Arrays.asList("§eНажмите, чтобы получить"));
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= 54) return;
        Player p = (Player) e.getWhoClicked();
        UUID u = p.getUniqueId();
        if (slot == REWARD_SLOT) { claimFinal(p); reopen(p); return; }
        if (slot >= 45 || slot >= h.list.size()) return;
        Q q = h.list.get(slot);
        Q cur = current(u);
        if (cur == null || cur.id != q.id) return;
        if (e.isRightClick()) {
            if (Ranks.has(p, "magister")) {
                prog.set(u + "." + q.id, q.amount);
                dirty = true;
                finish(p, q);
            } else {
                p.sendMessage("§cПропуск квестов доступен с ранга §6" + pl.getConfig().getString("quest-skip-rank", "MAGISTER") + "+");
            }
        } else if (q.type.equals("BRING")) {
            bring(p, q);
        }
        reopen(p);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    private void reopen(Player p) {
        Bukkit.getScheduler().runTask(pl, () -> open(p));
    }

    private void bring(Player p, Q q) {
        Material m = Material.matchMaterial(q.target);
        if (m == null) return;
        int need = q.amount - done(p.getUniqueId(), q);
        int taken = 0;
        ItemStack[] cont = p.getInventory().getStorageContents();
        for (int i = 0; i < cont.length && need > 0; i++) {
            ItemStack it = cont[i];
            if (it == null || it.getType() != m || it.hasItemMeta()) continue;
            int t = Math.min(need, it.getAmount());
            need -= t;
            taken += t;
            if (t == it.getAmount()) cont[i] = null; else it.setAmount(it.getAmount() - t);
        }
        if (taken == 0) { p.sendMessage("§cУ вас нет нужных предметов: " + pretty(q.target)); return; }
        p.getInventory().setStorageContents(cont);
        p.sendMessage("§aСдано: §e" + taken + " §7(" + pretty(q.target) + ")");
        addProgress(p, q, taken);
    }

    private void claimFinal(Player p) {
        UUID u = p.getUniqueId();
        if (chain.isEmpty() || current(u) != null) { p.sendMessage("§cПройдите этап, чтобы забрать награду"); return; }
        if (prog.getBoolean(u + ".final")) { p.sendMessage("§7Награда уже получена"); return; }
        if (finalReward.isEmpty()) { p.sendMessage("§cНаграда пока не настроена админом"); return; }
        prog.set(u + ".final", true);
        dirty = true;
        run(p, finalReward);
        p.sendMessage("§6Вы получили награду за квесты!");
        flush();
    }

    // ---------- события ----------
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) { track(e.getPlayer(), "MINE", e.getBlock().getType().name(), 1); }

    @EventHandler
    public void onKill(EntityDeathEvent e) {
        if (e.getEntity().getKiller() != null) track(e.getEntity().getKiller(), "KILL", e.getEntityType().name(), 1);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreed(EntityBreedEvent e) {
        if (e.getBreeder() instanceof Player p) track(p, "BREED", e.getEntityType().name(), 1);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;
        ItemStack res = e.getRecipe().getResult();
        int crafts = 1;
        if (e.isShiftClick()) {
            int min = Integer.MAX_VALUE;
            for (ItemStack it : e.getInventory().getMatrix())
                if (it != null && !it.getType().isAir()) min = Math.min(min, it.getAmount());
            if (min != Integer.MAX_VALUE) crafts = min;
        }
        track(p, "CRAFT", res.getType().name(), crafts * res.getAmount());
    }

    // ---------- команды ----------
    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (c.getName().equals("quests")) {
            if (s instanceof Player p) open(p); else list(s);
            return true;
        }
        if (!s.hasPermission("dragon.quest.admin")) { s.sendMessage("§cТолько админ"); return true; }
        if (a.length == 0) { help(s); return true; }
        switch (a[0].toLowerCase()) {
            case "add": {
                if (a.length < 4) { help(s); return true; }
                String type = a[1].toUpperCase();
                if (!TYPES.contains(type)) { s.sendMessage("§cТип: " + TYPES); return true; }
                String target = a[2].toUpperCase();
                if (type.equals("BREED") || type.equals("KILL")) {
                    try { EntityType.valueOf(target); } catch (Exception ex) { s.sendMessage("§cНет такого моба: " + target); return true; }
                } else if (Material.matchMaterial(target) == null) {
                    s.sendMessage("§cНет такого предмета/блока: " + target);
                    return true;
                }
                int amount;
                try { amount = Integer.parseInt(a[3]); } catch (Exception ex) { s.sendMessage("§cКоличество - число"); return true; }
                if (amount < 1) { s.sendMessage("§cКоличество должно быть больше 0"); return true; }
                if (chain.size() >= MAX_QUESTS) { s.sendMessage("§cМаксимум квестов: " + MAX_QUESTS); return true; }
                Q q = new Q();
                q.id = nextId++;
                q.type = type; q.target = target; q.amount = amount; q.reward = "";
                q.name = a.length > 4 ? String.join(" ", Arrays.copyOfRange(a, 4, a.length)) : null;
                q.icon = iconFor(q);
                chain.add(q);
                saveCfg();
                s.sendMessage("§aКвест #" + chain.size() + " добавлен в конец цепочки");
                return true;
            }
            case "remove": {
                Q q = byNumber(s, a, 1);
                if (q == null) return true;
                chain.remove(q);
                saveCfg();
                s.sendMessage("§aУдалён. Номера сдвинулись, смотрите /quest list");
                return true;
            }
            case "name": {
                Q q = byNumber(s, a, 1);
                if (q == null) return true;
                if (a.length < 3) { s.sendMessage("§c/quest name <номер> <название>"); return true; }
                q.name = String.join(" ", Arrays.copyOfRange(a, 2, a.length));
                saveCfg();
                s.sendMessage("§aНазвание изменено");
                return true;
            }
            case "setreward": {
                Q q = byNumber(s, a, 1);
                if (q == null) return true;
                if (a.length < 3) { s.sendMessage("§c/quest setreward <номер> <команда | - >"); return true; }
                String cmd = String.join(" ", Arrays.copyOfRange(a, 2, a.length));
                q.reward = cmd.equals("-") ? "" : cmd;
                saveCfg();
                s.sendMessage("§aНаграда за квест сохранена");
                return true;
            }
            case "finalreward": {
                if (a.length < 2) { s.sendMessage("§c/quest finalreward <команда; команда2 | - >"); return true; }
                String cmd = String.join(" ", Arrays.copyOfRange(a, 1, a.length));
                finalReward = cmd.equals("-") ? "" : cmd;
                saveCfg();
                s.sendMessage("§aИтоговая награда сохранена");
                return true;
            }
            case "list": list(s); return true;
            case "reset": {
                if (a.length < 2) { s.sendMessage("§c/quest reset <ник>"); return true; }
                OfflinePlayer t = Bukkit.getOfflinePlayer(a[1]);
                prog.set(t.getUniqueId().toString(), null);
                dirty = true;
                flush();
                s.sendMessage("§aПрогресс игрока " + a[1] + " сброшен");
                return true;
            }
            default: help(s); return true;
        }
    }

    private Q byNumber(CommandSender s, String[] a, int idx) {
        if (a.length <= idx) { help(s); return null; }
        try {
            int n = Integer.parseInt(a[idx]);
            if (n >= 1 && n <= chain.size()) return chain.get(n - 1);
        } catch (Exception ignored) {}
        s.sendMessage("§cНет квеста с таким номером. /quest list");
        return null;
    }

    private void list(CommandSender s) {
        s.sendMessage("§6=== Цепочка квестов ===");
        if (chain.isEmpty()) s.sendMessage("§7Квестов нет");
        int i = 1;
        for (Q q : chain) {
            s.sendMessage("§e#" + i++ + " §f" + q.type + " " + q.target + " x" + q.amount
                    + (q.name != null ? " §7\"" + q.name + "\"" : "")
                    + (q.reward != null && !q.reward.isEmpty() ? " §8награда: " + q.reward : ""));
        }
        s.sendMessage("§7Итоговая награда: §f" + (finalReward.isEmpty() ? "не задана" : finalReward));
    }

    private void help(CommandSender s) {
        s.sendMessage("§6=== /quest (админ) ===");
        s.sendMessage("§e/quest add <BRING|BREED|CRAFT|MINE|KILL> <цель> <кол-во> [название] §7- в конец цепочки");
        s.sendMessage("§e/quest remove <номер>  /quest list  /quest name <номер> <название>");
        s.sendMessage("§e/quest setreward <номер> <команда>  §7(%player% - ник, \"-\" убрать)");
        s.sendMessage("§e/quest finalreward <команда; команда2>  §7- награда в сундуке");
        s.sendMessage("§e/quest reset <ник>");
    }
}
