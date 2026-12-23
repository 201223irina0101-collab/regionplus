package ru.dragon;

import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import java.util.Arrays;
import java.util.List;

/** NPC (/setnpc, /delnpc) и голограммы (/gologram) */
public class Npcs implements CommandExecutor, Listener {
    private static final List<String> TYPES = Arrays.asList("quests", "auction", "casino", "killer");

    private final NamespacedKey npcKey, holoKey;

    public Npcs(DragonDonate pl) {
        npcKey = new NamespacedKey(pl, "npc");
        holoKey = new NamespacedKey(pl, "holo");
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!Util.isAdmin(s)) { s.sendMessage("§cНет прав"); return true; }
        if (!(s instanceof Player p)) { s.sendMessage("Только для игроков"); return true; }
        switch (c.getName()) {
            case "setnpc": {
                if (a.length < 2 || !TYPES.contains(a[0].toLowerCase())) {
                    p.sendMessage("§c/setnpc <quests|auction|casino|killer> <название>");
                    return true;
                }
                String type = a[0].toLowerCase();
                String name = ChatColor.translateAlternateColorCodes('&', String.join(" ", Arrays.copyOfRange(a, 1, a.length)));
                Villager.Profession prof = switch (type) {
                    case "quests" -> Villager.Profession.LIBRARIAN;
                    case "auction" -> Villager.Profession.CARTOGRAPHER;
                    case "casino" -> Villager.Profession.CLERIC;
                    default -> Villager.Profession.WEAPONSMITH;
                };
                p.getWorld().spawn(p.getLocation(), Villager.class, v -> {
                    v.setAI(false);
                    v.setInvulnerable(true);
                    v.setSilent(true);
                    v.setPersistent(true);
                    v.setRemoveWhenFarAway(false);
                    v.setCollidable(false);
                    v.setProfession(prof);
                    v.setCustomName(name);
                    v.setCustomNameVisible(true);
                    v.getPersistentDataContainer().set(npcKey, PersistentDataType.STRING, type);
                });
                p.sendMessage("§aNPC создан: " + name + " §7(" + type + ")");
                return true;
            }
            case "delnpc": {
                for (Entity e : p.getNearbyEntities(3, 3, 3)) {
                    if (e.getPersistentDataContainer().has(npcKey, PersistentDataType.STRING)) {
                        e.remove();
                        p.sendMessage("§aNPC удалён");
                        return true;
                    }
                }
                p.sendMessage("§cРядом (3 блока) нет NPC");
                return true;
            }
            case "gologram": {
                if (a.length == 0) { p.sendMessage("§c/gologram <текст> §7(& - цвета), §c/gologram remove §7- удалить ближайшую"); return true; }
                if (a[0].equalsIgnoreCase("remove")) {
                    for (Entity e : p.getNearbyEntities(4, 4, 4)) {
                        if (e.getPersistentDataContainer().has(holoKey, PersistentDataType.BYTE)) {
                            e.remove();
                            p.sendMessage("§aГолограмма удалена");
                            return true;
                        }
                    }
                    p.sendMessage("§cРядом нет голограмм");
                    return true;
                }
                String text = ChatColor.translateAlternateColorCodes('&', String.join(" ", a));
                p.getWorld().spawn(p.getLocation().add(0, 1, 0), ArmorStand.class, st -> {
                    st.setVisible(false);
                    st.setGravity(false);
                    st.setMarker(true);
                    st.setInvulnerable(true);
                    st.setCustomName(text);
                    st.setCustomNameVisible(true);
                    st.getPersistentDataContainer().set(holoKey, PersistentDataType.BYTE, (byte) 1);
                });
                p.sendMessage("§aГолограмма создана. Для следующей строки отойдите/поднимитесь и повторите.");
                return true;
            }
        }
        return true;
    }

    @EventHandler
    public void onClickNpc(PlayerInteractEntityEvent e) {
        String type = e.getRightClicked().getPersistentDataContainer().get(npcKey, PersistentDataType.STRING);
        if (type == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        switch (type) {
            case "quests": p.performCommand("quests"); break;
            case "auction": p.performCommand("ah"); break;
            case "casino": p.performCommand("casino"); break;
            case "killer": p.performCommand("killer list"); break;
        }
    }
}
