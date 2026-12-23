package ru.dragon;

import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class Casino implements CommandExecutor {
    private static final long MAX = 100_000_000L;
    private static final int WAIT_SECONDS = 100;

    private final DragonDonate pl;
    private final Map<UUID, Long> bets = new LinkedHashMap<>();
    private BukkitTask task;
    private long endAt;

    public Casino(DragonDonate pl) { this.pl = pl; }

    private String name(UUID u) {
        String n = Bukkit.getOfflinePlayer(u).getName();
        return n == null ? "?" : n;
    }

    private long total() {
        long t = 0;
        for (long v : bets.values()) t += v;
        return t;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (c.getName().equals("casino")) { show(s); return true; }
        if (!(s instanceof Player p)) { s.sendMessage("Только для игроков"); return true; }
        if (a.length < 1) { p.sendMessage("§c/bet <сумма> (от 1 до 100 000 000)"); return true; }
        long amt = Util.parseAmount(a[0]);
        if (amt < 1 || amt > MAX) { p.sendMessage("§cСтавка от 1 до 100 000 000"); return true; }
        long cur = bets.getOrDefault(p.getUniqueId(), 0L);
        if (cur + amt > MAX) { p.sendMessage("§cОбщая ставка не может быть больше 100 000 000"); return true; }
        if (!pl.eco().take(p.getUniqueId(), amt)) { p.sendMessage("§cНе хватает денег. Баланс: " + Util.fmt(pl.eco().get(p.getUniqueId()))); return true; }
        bets.put(p.getUniqueId(), cur + amt);
        Bukkit.broadcastMessage("§6[Казино] §e" + p.getName() + " §fпоставил §6" + Util.fmt(amt) + " §f(банк: §6" + Util.fmt(total()) + "§f). /casino - шансы");
        if (bets.size() >= 2 && task == null) {
            endAt = System.currentTimeMillis() + WAIT_SECONDS * 1000L;
            task = Bukkit.getScheduler().runTaskLater(pl, () -> finish(), WAIT_SECONDS * 20L);
            Bukkit.broadcastMessage("§6[Казино] §fСтавки приняты от 2 игроков. Розыгрыш через §e" + WAIT_SECONDS + " §fсек! Ставь: /bet <сумма>");
        }
        return true;
    }

    private void show(CommandSender s) {
        if (bets.isEmpty()) {
            s.sendMessage("§6[Казино] §fСтавок нет. Поставьте: §e/bet <сумма> §7(от 1 до 100 000 000, нужно минимум 2 игрока)");
            return;
        }
        long t = total();
        s.sendMessage("§6[Казино] §fБанк: §6" + Util.fmt(t));
        for (Map.Entry<UUID, Long> en : bets.entrySet()) {
            s.sendMessage("§e" + name(en.getKey()) + " §7- §6" + Util.fmt(en.getValue()) + " §7(шанс " + String.format("%.1f", en.getValue() * 100.0 / t) + "%)");
        }
        if (task == null) s.sendMessage("§7Ждём второго игрока...");
        else s.sendMessage("§7До розыгрыша: §e" + Math.max(0, (endAt - System.currentTimeMillis()) / 1000) + " сек");
    }

    private void finish() {
        task = null;
        if (bets.size() < 2) { refundAll(); return; }
        long t = total();
        long roll = ThreadLocalRandom.current().nextLong(t);
        long acc = 0;
        UUID winner = null;
        for (Map.Entry<UUID, Long> en : bets.entrySet()) {
            acc += en.getValue();
            if (roll < acc) { winner = en.getKey(); break; }
        }
        if (winner == null) winner = bets.keySet().iterator().next();
        long chance = Math.round(bets.get(winner) * 100.0 / t);
        pl.eco().add(winner, t);
        Bukkit.broadcastMessage("§6[Казино] §fПобедитель: §a" + name(winner) + " §f(шанс " + chance + "%) выиграл §6" + Util.fmt(t) + "§f!");
        bets.clear();
    }

    public void refundAll() {
        if (task != null) { task.cancel(); task = null; }
        for (Map.Entry<UUID, Long> en : bets.entrySet()) pl.eco().add(en.getKey(), en.getValue());
        bets.clear();
    }
}
