package ru.dragon;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import java.util.*;

public class Trade implements CommandExecutor, Listener {
    static class Session {
        Player a, b;
        Inventory inv;
        boolean ra, rb, done;
    }

    static class Holder implements InventoryHolder {
        final Session s;
        Holder(Session s) { this.s = s; }
        @Override public Inventory getInventory() { return s.inv; }
    }

    private record Req(UUID from, long time) {}

    private final DragonDonate pl;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<UUID, Req> requests = new HashMap<>();

    public Trade(DragonDonate pl) { this.pl = pl; }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Только для игроков"); return true; }
        if (a.length < 1) { p.sendMessage("§e/trade <ник> §7- предложить обмен, §e/trade accept §7/ §e/trade deny"); return true; }
        if (a[0].equalsIgnoreCase("accept")) {
            Req r = requests.remove(p.getUniqueId());
            if (r == null || System.currentTimeMillis() - r.time() > 60_000) { p.sendMessage("§cНет активных запросов"); return true; }
            Player from = Bukkit.getPlayer(r.from());
            if (from == null) { p.sendMessage("§cИгрок вышел"); return true; }
            if (sessions.containsKey(from.getUniqueId()) || sessions.containsKey(p.getUniqueId())) { p.sendMessage("§cОбмен уже идёт"); return true; }
            start(from, p);
            return true;
        }
        if (a[0].equalsIgnoreCase("deny")) {
            Req r = requests.remove(p.getUniqueId());
            if (r != null) {
                Player from = Bukkit.getPlayer(r.from());
                if (from != null) from.sendMessage("§c" + p.getName() + " отклонил обмен");
            }
            p.sendMessage("§7Отклонено");
            return true;
        }
        Player t = Bukkit.getPlayerExact(a[0]);
        if (t == null || t.equals(p)) { p.sendMessage("§cИгрок не найден"); return true; }
        requests.put(t.getUniqueId(), new Req(p.getUniqueId(), System.currentTimeMillis()));
        p.sendMessage("§aЗапрос на обмен отправлен игроку " + t.getName());
        t.sendMessage("§e" + p.getName() + " §aпредлагает обмен. §e/trade accept §aили §e/trade deny §7(60 сек)");
        return true;
    }

    private ItemStack named(Material m, String n) {
        ItemStack it = new ItemStack(m);
        ItemMeta mm = it.getItemMeta();
        mm.setDisplayName(n);
        it.setItemMeta(mm);
        return it;
    }

    private void start(Player a, Player b) {
        Session s = new Session();
        s.a = a; s.b = b;
        s.inv = Bukkit.createInventory(new Holder(s), 54, "§8Обмен");
        for (int r = 0; r < 6; r++) s.inv.setItem(r * 9 + 4, named(Material.GRAY_STAINED_GLASS_PANE, " "));
        for (int i = 45; i < 54; i++) s.inv.setItem(i, named(Material.GRAY_STAINED_GLASS_PANE, " "));
        refresh(s);
        sessions.put(a.getUniqueId(), s);
        sessions.put(b.getUniqueId(), s);
        a.openInventory(s.inv);
        b.openInventory(s.inv);
        a.sendMessage("§aОбмен с " + b.getName() + ": кладите предметы в левую половину, потом нажмите кнопку внизу");
        b.sendMessage("§aОбмен с " + a.getName() + ": кладите предметы в правую половину, потом нажмите кнопку внизу");
    }

    private void refresh(Session s) {
        s.inv.setItem(48, s.ra ? named(Material.LIME_WOOL, "§a" + s.a.getName() + ": ГОТОВ") : named(Material.RED_WOOL, "§c" + s.a.getName() + ": нажми, когда готов"));
        s.inv.setItem(50, s.rb ? named(Material.LIME_WOOL, "§a" + s.b.getName() + ": ГОТОВ") : named(Material.RED_WOOL, "§c" + s.b.getName() + ": нажми, когда готов"));
    }

    private boolean own(Session s, Player p, int slot) {
        if (slot < 0 || slot > 44) return false;
        int col = slot % 9;
        return p.equals(s.a) ? col <= 3 : col >= 5;
    }

    private void unreadyLater(Session s) {
        Bukkit.getScheduler().runTask(pl, () -> {
            if (s.done) return;
            s.ra = false; s.rb = false;
            refresh(s);
        });
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof Holder h)) return;
        Session s = h.s;
        Player p = (Player) e.getWhoClicked();
        if (e.getClickedInventory() == null) { e.setCancelled(true); return; }
        ClickType ct = e.getClick();
        if (e.getAction() == InventoryAction.COLLECT_TO_CURSOR || ct == ClickType.DOUBLE_CLICK) { e.setCancelled(true); return; }
        boolean isTop = e.getRawSlot() < 54;
        if (isTop) {
            int slot = e.getSlot();
            if (slot == (p.equals(s.a) ? 48 : 50)) {
                e.setCancelled(true);
                if (p.equals(s.a)) s.ra = !s.ra; else s.rb = !s.rb;
                refresh(s);
                if (s.ra && s.rb) complete(s);
                return;
            }
            if (!own(s, p, slot)) { e.setCancelled(true); return; }
            if (ct == ClickType.NUMBER_KEY || ct == ClickType.SWAP_OFFHAND || e.isShiftClick()) { e.setCancelled(true); return; }
            unreadyLater(s);
        } else {
            if (e.isShiftClick()) {
                e.setCancelled(true);
                ItemStack cur = e.getCurrentItem();
                if (cur == null || cur.getType().isAir()) return;
                for (int i = 0; i < 45; i++) {
                    if (own(s, p, i) && top.getItem(i) == null) {
                        top.setItem(i, cur.clone());
                        e.setCurrentItem(null);
                        unreadyLater(s);
                        break;
                    }
                }
                return;
            }
            if (ct == ClickType.NUMBER_KEY || ct == ClickType.SWAP_OFFHAND) e.setCancelled(true);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Holder h)) return;
        Player p = (Player) e.getWhoClicked();
        for (int raw : e.getRawSlots()) {
            if (raw < 54 && !own(h.s, p, raw)) { e.setCancelled(true); return; }
        }
        unreadyLater(h.s);
    }

    private void complete(Session s) {
        s.done = true;
        sessions.remove(s.a.getUniqueId());
        sessions.remove(s.b.getUniqueId());
        for (int i = 0; i < 45; i++) {
            ItemStack it = s.inv.getItem(i);
            if (it == null) continue;
            if (i % 9 <= 3) Util.give(s.b, it); else Util.give(s.a, it);
            s.inv.setItem(i, null);
        }
        s.a.sendMessage("§aОбмен завершён!");
        s.b.sendMessage("§aОбмен завершён!");
        Bukkit.getScheduler().runTask(pl, () -> { s.a.closeInventory(); s.b.closeInventory(); });
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        Session s = h.s;
        sessions.remove(s.a.getUniqueId());
        sessions.remove(s.b.getUniqueId());
        if (s.done) return;
        s.done = true;
        for (int i = 0; i < 45; i++) {
            ItemStack it = s.inv.getItem(i);
            if (it == null) continue;
            if (i % 9 <= 3) Util.give(s.a, it); else Util.give(s.b, it);
            s.inv.setItem(i, null);
        }
        Player closer = (Player) e.getPlayer();
        Player other = closer.equals(s.a) ? s.b : s.a;
        other.sendMessage("§cОбмен отменён");
        closer.sendMessage("§cОбмен отменён");
        Bukkit.getScheduler().runTask(pl, () -> other.closeInventory());
    }

    public void shutdown() {
        for (Session s : new HashSet<>(sessions.values())) {
            s.a.closeInventory();
            s.b.closeInventory();
        }
    }
}
