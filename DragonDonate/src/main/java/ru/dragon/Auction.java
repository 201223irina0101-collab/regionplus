package ru.dragon;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import java.io.File;
import java.io.IOException;
import java.util.*;

public class Auction implements CommandExecutor, Listener {
    static class Listing {
        long id; UUID seller; String sellerName; long price; ItemStack item;
    }

    static class Holder implements InventoryHolder {
        int page;
        List<Long> ids = new ArrayList<>();
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    private static final long MAX_PRICE = 1_000_000_000L;

    private final DragonDonate pl;
    private final File file;
    private final Map<Long, Listing> listings = new LinkedHashMap<>();
    private long nextId = 1;

    public Auction(DragonDonate pl) {
        this.pl = pl;
        this.file = new File(pl.getDataFolder(), "auction.yml");
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = y.getConfigurationSection("listings");
        if (s != null) {
            for (String k : s.getKeys(false)) {
                Listing l = new Listing();
                l.id = Long.parseLong(k);
                l.seller = UUID.fromString(s.getString(k + ".seller"));
                l.sellerName = s.getString(k + ".sellerName");
                l.price = s.getLong(k + ".price");
                l.item = s.getItemStack(k + ".item");
                if (l.item == null) continue;
                listings.put(l.id, l);
                nextId = Math.max(nextId, l.id + 1);
            }
        }
    }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Listing l : listings.values()) {
            String b = "listings." + l.id + ".";
            y.set(b + "seller", l.seller.toString());
            y.set(b + "sellerName", l.sellerName);
            y.set(b + "price", l.price);
            y.set(b + "item", l.item);
        }
        try { y.save(file); } catch (IOException e) { e.printStackTrace(); }
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Только для игроков"); return true; }
        if (a.length == 0) { open(p, 0); return true; }
        if (a[0].equalsIgnoreCase("sell")) {
            if (a.length < 2) { p.sendMessage("§c/ah sell <цена> §7(предмет в руке)"); return true; }
            long price = Util.parseAmount(a[1]);
            if (price < 1 || price > MAX_PRICE) { p.sendMessage("§cЦена от 1 до " + Util.fmt(MAX_PRICE)); return true; }
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (hand.getType().isAir()) { p.sendMessage("§cВозьмите предмет в руку"); return true; }
            long mine = listings.values().stream().filter(x -> x.seller.equals(p.getUniqueId())).count();
            int lim = Ranks.slots(pl, p);
            if (mine >= lim) { p.sendMessage("§cВсе слоты аукциона заняты (" + lim + ")"); return true; }
            Listing li = new Listing();
            li.id = nextId++;
            li.seller = p.getUniqueId();
            li.sellerName = p.getName();
            li.price = price;
            li.item = hand.clone();
            p.getInventory().setItemInMainHand(null);
            listings.put(li.id, li);
            save();
            p.sendMessage("§aВыставлено на аукцион за §6" + Util.fmt(price) + " §7(слотов: " + (mine + 1) + "/" + lim + ")");
            return true;
        }
        open(p, 0);
        return true;
    }

    public void open(Player p, int page) {
        List<Listing> all = new ArrayList<>(listings.values());
        Collections.reverse(all);
        int pages = Math.max(1, (all.size() + 44) / 45);
        page = Math.max(0, Math.min(page, pages - 1));
        Holder h = new Holder();
        h.page = page;
        Inventory inv = Bukkit.createInventory(h, 54, "§6Аукцион §7(" + (page + 1) + "/" + pages + ")");
        h.inv = inv;
        for (int i = 0; i < 45; i++) {
            int idx = page * 45 + i;
            if (idx >= all.size()) break;
            Listing li = all.get(idx);
            h.ids.add(li.id);
            ItemStack it = li.item.clone();
            ItemMeta m = it.getItemMeta();
            List<String> lore = m.hasLore() ? new ArrayList<>(m.getLore()) : new ArrayList<>();
            lore.add(" ");
            lore.add("§7Продавец: §f" + li.sellerName);
            lore.add("§7Цена: §6" + Util.fmt(li.price));
            lore.add(li.seller.equals(p.getUniqueId()) ? "§cПКМ - снять с продажи" : "§aЛКМ - купить");
            m.setLore(lore);
            it.setItemMeta(m);
            inv.setItem(i, it);
        }
        for (int i = 45; i < 54; i++) inv.setItem(i, named(Material.GRAY_STAINED_GLASS_PANE, " "));
        if (page > 0) inv.setItem(45, named(Material.ARROW, "§e← Назад"));
        if (page < pages - 1) inv.setItem(53, named(Material.ARROW, "§eВперёд →"));
        inv.setItem(49, named(Material.GOLD_INGOT, "§6Баланс: " + Util.fmt(pl.eco().get(p.getUniqueId()))));
        p.openInventory(inv);
    }

    private ItemStack named(Material m, String n) {
        ItemStack it = new ItemStack(m);
        ItemMeta mm = it.getItemMeta();
        mm.setDisplayName(n);
        it.setItemMeta(mm);
        return it;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= 54) return;
        Player p = (Player) e.getWhoClicked();
        if (slot == 45 && h.page > 0) { later(p, h.page - 1); return; }
        if (slot == 53) { later(p, h.page + 1); return; }
        if (slot < 45 && slot < h.ids.size()) {
            Listing li = listings.get(h.ids.get(slot));
            if (li == null) { later(p, h.page); return; }
            if (li.seller.equals(p.getUniqueId())) {
                if (e.isRightClick()) {
                    listings.remove(li.id);
                    save();
                    Util.give(p, li.item.clone());
                    p.sendMessage("§aПредмет снят с продажи");
                }
            } else if (e.isLeftClick()) {
                buy(p, li);
            }
            later(p, h.page);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    private void later(Player p, int page) {
        Bukkit.getScheduler().runTask(pl, () -> open(p, page));
    }

    private void buy(Player p, Listing li) {
        if (!listings.containsKey(li.id)) { p.sendMessage("§cУже продано"); return; }
        if (!pl.eco().take(p.getUniqueId(), li.price)) {
            p.sendMessage("§cНе хватает денег (нужно " + Util.fmt(li.price) + ")");
            return;
        }
        pl.eco().add(li.seller, li.price);
        listings.remove(li.id);
        save();
        Util.give(p, li.item.clone());
        p.sendMessage("§aКуплено за §6" + Util.fmt(li.price));
        Player seller = Bukkit.getPlayer(li.seller);
        if (seller != null) seller.sendMessage("§a" + p.getName() + " купил ваш предмет за §6" + Util.fmt(li.price));
    }
}
