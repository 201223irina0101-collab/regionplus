package ru.dragon;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public class Util {
    public static NamespacedKey WAND;

    public static String fmt(long n) {
        return String.format("%,d", n).replace(',', ' ').replace('\u00a0', ' ');
    }

    /** 100, 5k, 2kk, 1.5m -> число; -1 если ошибка */
    public static long parseAmount(String s) {
        try {
            s = s.toLowerCase().replace("_", "").replace(",", ".");
            long mult = 1;
            if (s.endsWith("kk")) { mult = 1_000_000L; s = s.substring(0, s.length() - 2); }
            else if (s.endsWith("k")) { mult = 1000L; s = s.substring(0, s.length() - 1); }
            else if (s.endsWith("m")) { mult = 1_000_000L; s = s.substring(0, s.length() - 1); }
            return (long) (Double.parseDouble(s) * mult);
        } catch (Exception e) {
            return -1;
        }
    }

    public static ItemStack wand(Material m, String name, String type) {
        ItemStack it = new ItemStack(m);
        ItemMeta mm = it.getItemMeta();
        mm.setDisplayName(name);
        mm.getPersistentDataContainer().set(WAND, PersistentDataType.STRING, type);
        it.setItemMeta(mm);
        return it;
    }

    public static String wandType(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return null;
        return it.getItemMeta().getPersistentDataContainer().get(WAND, PersistentDataType.STRING);
    }

    public static void give(Player p, ItemStack it) {
        p.getInventory().addItem(it).values().forEach(i -> p.getWorld().dropItemNaturally(p.getLocation(), i));
    }

    public static boolean isAdmin(CommandSender s) {
        return s.hasPermission("dragon.admin");
    }
}
