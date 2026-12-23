package ru.dragon;

import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import java.io.File;
import java.io.IOException;
import java.util.*;

/** Киты рангов: /kit <имя>. Содержимое кладёт админ через /kit edit <имя>. */
public class Kits implements CommandExecutor, Listener {
    static class EditHolder implements InventoryHolder {
        String name;
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    static class ViewHolder implements InventoryHolder {
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    private final DragonDonate pl;
    private final File kFile, cFile;
    private final YamlConfiguration kits, cd;

    public Kits(DragonDonate pl) {
        this.pl = pl;
        kFile = new File(pl.getDataFolder(), "kits.yml");
        cFile = new File(pl.getDataFolder(), "kit_cooldowns.yml");
        kits = YamlConfiguration.loadConfiguration(kFile);
        cd = YamlConfiguration.loadConfiguration(cFile);
    }

    private List<ItemStack> items(String name) {
        List<ItemStack> out = new ArrayList<>();
        List<?> l = kits.getList("kits." + name + ".items");
        if (l != null) for (Object o : l) if (o instanceof ItemStack it) out.add(it);
        return out;
    }

    private void saveKits() {
        try { kits.save(kFile); } catch (IOException e) { e.printStackTrace(); }
    }

    private void saveCd() {
        try { cd.save(cFile); } catch (IOException e) { e.printStackTrace(); }
    }

    private Set<String> names() {
        Set<String> n = new LinkedHashSet<>(Arrays.asList(Ranks.ORDER));
        ConfigurationSection s = kits.getConfigurationSection("kits");
        if (s != null) n.addAll(s.getKeys(false));
        return n;
    }

    private static String time(long ms) {
        long m = ms / 60000;
        long h = m / 60;
        return h > 0 ? h + " ч " + (m % 60) + " мин" : Math.max(1, m) + " мин";
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Только для игроков"); return true; }
        if (a.length == 0) { list(p); return true; }
        String sub = a[0].toLowerCase();
        if (sub.equals("edit")) {
            if (!Util.isAdmin(p)) { p.sendMessage("§cТолько админ"); return true; }
            if (a.length < 2 || !a[1].toLowerCase().matches("[a-z0-9_]{2,20}")) {
                p.sendMessage("§c/kit edit <имя> §7(латиница, например dragon)");
                return true;
            }
            openEdit(p, a[1].toLowerCase());
            return true;
        }
        if (sub.equals("preview")) {
            if (a.length < 2) { p.sendMessage("§c/kit preview <имя>"); return true; }
            openView(p, a[1].toLowerCase());
            return true;
        }
        claim(p, sub);
        return true;
    }

    private void list(Player p) {
        p.sendMessage("§6=== Киты ===");
        long now = System.currentTimeMillis();
        for (String n : names()) {
            if (!Ranks.canKit(p, n)) {
                p.sendMessage("§c" + n + " §7- нужен ранг выше");
                continue;
            }
            long next = cd.getLong(p.getUniqueId() + "." + n, 0);
            p.sendMessage("§a" + n + " §7- " + (next > now && !Util.isAdmin(p) ? "через " + time(next - now) : "§aготов"));
        }
        p.sendMessage("§7Получить: §e/kit <имя>§7, посмотреть: §e/kit preview <имя>");
    }

    private void claim(Player p, String name) {
        if (!Ranks.canKit(p, name)) { p.sendMessage("§cЭтот кит доступен с более высокого ранга"); return; }
        List<ItemStack> items = items(name);
        if (items.isEmpty()) { p.sendMessage("§cКит пока пуст"); return; }
        long now = System.currentTimeMillis();
        String key = p.getUniqueId() + "." + name;
        long next = cd.getLong(key, 0);
        if (next > now && !Util.isAdmin(p)) { p.sendMessage("§cКит будет доступен через §e" + time(next - now)); return; }
        for (ItemStack it : items) Util.give(p, it.clone());
        cd.set(key, now + pl.getConfig().getLong("kit-cooldown-seconds", 86400) * 1000L);
        saveCd();
        p.sendMessage("§aВы получили кит §e" + name);
    }

    private void openEdit(Player p, String name) {
        EditHolder h = new EditHolder();
        h.name = name;
        Inventory inv = Bukkit.createInventory(h, 54, "§8Кит: " + name + " (кладите предметы)");
        h.inv = inv;
        List<ItemStack> items = items(name);
        for (int i = 0; i < Math.min(54, items.size()); i++) inv.setItem(i, items.get(i));
        p.openInventory(inv);
        p.sendMessage("§eПоложите предметы в окно и закройте его - кит сохранится.");
    }

    private void openView(Player p, String name) {
        List<ItemStack> items = items(name);
        if (items.isEmpty()) { p.sendMessage("§cКит пока пуст или не существует"); return; }
        ViewHolder h = new ViewHolder();
        Inventory inv = Bukkit.createInventory(h, 54, "§8Кит: " + name);
        h.inv = inv;
        for (int i = 0; i < Math.min(54, items.size()); i++) inv.setItem(i, items.get(i));
        p.openInventory(inv);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof EditHolder h)) return;
        List<ItemStack> list = new ArrayList<>();
        for (ItemStack it : e.getInventory().getContents())
            if (it != null && !it.getType().isAir()) list.add(it);
        kits.set("kits." + h.name + ".items", list);
        saveKits();
        e.getPlayer().sendMessage("§aКит §e" + h.name + " §aсохранён (" + list.size() + " стаков)");
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof ViewHolder) e.setCancelled(true);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof ViewHolder) e.setCancelled(true);
    }
}
