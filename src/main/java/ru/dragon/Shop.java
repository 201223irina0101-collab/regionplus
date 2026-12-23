package ru.dragon;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import java.util.*;

public class Shop implements CommandExecutor {
    private final DragonDonate pl;

    public Shop(DragonDonate pl) { this.pl = pl; }

    private OfflinePlayer find(String name) {
        OfflinePlayer t = Bukkit.getOfflinePlayer(name);
        return (t.hasPlayedBefore() || t.isOnline()) ? t : null;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        switch (c.getName()) {
            case "balance": {
                if (a.length > 0) {
                    OfflinePlayer t = find(a[0]);
                    if (t == null) { s.sendMessage("§cИгрок не найден"); return true; }
                    s.sendMessage("§6Баланс " + t.getName() + ": §e" + Util.fmt(pl.eco().get(t.getUniqueId())));
                } else if (s instanceof Player p) {
                    p.sendMessage("§6Ваш баланс: §e" + Util.fmt(pl.eco().get(p.getUniqueId())));
                }
                return true;
            }
            case "pay": {
                if (!(s instanceof Player p)) return true;
                if (a.length < 2) { p.sendMessage("§c/pay <ник> <сумма>"); return true; }
                OfflinePlayer t = find(a[0]);
                long amt = Util.parseAmount(a[1]);
                if (t == null || t.getUniqueId().equals(p.getUniqueId())) { p.sendMessage("§cИгрок не найден"); return true; }
                if (amt < 1) { p.sendMessage("§cСумма должна быть больше 0"); return true; }
                if (!pl.eco().take(p.getUniqueId(), amt)) { p.sendMessage("§cНе хватает денег"); return true; }
                pl.eco().add(t.getUniqueId(), amt);
                p.sendMessage("§aПереведено §6" + Util.fmt(amt) + " §aигроку " + t.getName());
                if (t.isOnline()) t.getPlayer().sendMessage("§a" + p.getName() + " перевёл вам §6" + Util.fmt(amt));
                return true;
            }
            case "baltop": {
                List<Map.Entry<UUID, Long>> list = new ArrayList<>(pl.eco().all().entrySet());
                list.sort((x, y) -> Long.compare(y.getValue(), x.getValue()));
                s.sendMessage("§6=== Топ по балансу ===");
                for (int i = 0; i < Math.min(10, list.size()); i++) {
                    String n = Bukkit.getOfflinePlayer(list.get(i).getKey()).getName();
                    s.sendMessage("§e" + (i + 1) + ". §f" + n + " §7- §6" + Util.fmt(list.get(i).getValue()));
                }
                return true;
            }
            case "eco": {
                if (!Util.isAdmin(s)) { s.sendMessage("§cНет прав"); return true; }
                if (a.length < 3) { s.sendMessage("§c/eco <give|take|set> <ник> <сумма>"); return true; }
                OfflinePlayer t = find(a[1]);
                long amt = Util.parseAmount(a[2]);
                if (t == null || amt < 0) { s.sendMessage("§cОшибка в аргументах"); return true; }
                UUID u = t.getUniqueId();
                switch (a[0].toLowerCase()) {
                    case "give": pl.eco().add(u, amt); break;
                    case "take": pl.eco().set(u, Math.max(0, pl.eco().get(u) - amt)); break;
                    case "set": pl.eco().set(u, amt); break;
                    default: s.sendMessage("§cgive/take/set"); return true;
                }
                s.sendMessage("§aГотово. Баланс " + t.getName() + ": §6" + Util.fmt(pl.eco().get(u)));
                return true;
            }
            case "sell": return sell(s, a);
            case "setprice": {
                if (!Util.isAdmin(s) || !(s instanceof Player p)) { s.sendMessage("§cНет прав"); return true; }
                if (a.length < 1) { p.sendMessage("§c/setprice <цена за 1 шт> §7(предмет в руке; 0 - убрать)"); return true; }
                Material m = p.getInventory().getItemInMainHand().getType();
                long price = Util.parseAmount(a[0]);
                if (m.isAir() || price < 0) { p.sendMessage("§cВозьмите предмет в руку и укажите цену"); return true; }
                pl.getConfig().set("prices." + m.name(), price == 0 ? null : price);
                pl.saveConfig();
                p.sendMessage("§aЦена скупщика для " + m.name() + ": §6" + price);
                return true;
            }
            case "prices": {
                s.sendMessage("§6=== Скупщик (цена за 1 шт) ===");
                if (pl.getConfig().getConfigurationSection("prices") != null)
                    for (String k : pl.getConfig().getConfigurationSection("prices").getKeys(false))
                        s.sendMessage("§e" + k + " §7- §6" + Util.fmt(pl.getConfig().getLong("prices." + k)));
                return true;
            }
        }
        return true;
    }

    private boolean sell(CommandSender s, String[] a) {
        if (!(s instanceof Player p)) return true;
        if (a.length < 1) { p.sendMessage("§e/sell hand §7- продать предмет в руке, §e/sell all §7- продать всё"); return true; }
        long total = 0;
        if (a[0].equalsIgnoreCase("hand")) {
            ItemStack it = p.getInventory().getItemInMainHand();
            long price = it.getType().isAir() ? 0 : pl.getConfig().getLong("prices." + it.getType().name(), 0);
            if (price <= 0 || it.hasItemMeta()) { p.sendMessage("§cСкупщик это не берёт"); return true; }
            total = price * it.getAmount();
            p.getInventory().setItemInMainHand(null);
        } else if (a[0].equalsIgnoreCase("all")) {
            ItemStack[] cont = p.getInventory().getStorageContents();
            for (int i = 0; i < cont.length; i++) {
                ItemStack it = cont[i];
                if (it == null || it.hasItemMeta()) continue;
                long price = pl.getConfig().getLong("prices." + it.getType().name(), 0);
                if (price <= 0) continue;
                total += price * it.getAmount();
                cont[i] = null;
            }
            p.getInventory().setStorageContents(cont);
        } else { p.sendMessage("§c/sell hand | all"); return true; }
        if (total <= 0) { p.sendMessage("§cНечего продавать. Цены: /prices"); return true; }
        pl.eco().add(p.getUniqueId(), total);
        p.sendMessage("§aСкупщик заплатил §6" + Util.fmt(total) + "§a. Баланс: §6" + Util.fmt(pl.eco().get(p.getUniqueId())));
        return true;
    }
}
