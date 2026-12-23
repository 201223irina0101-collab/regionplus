package ru.dragon;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public class DragonDonate extends JavaPlugin {
    private Economy eco;
    private Trade trade;
    private Casino casino;

    public Economy eco() { return eco; }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Util.WAND = new NamespacedKey(this, "wand");
        eco = new Economy(this);
        Ranks.init(this);

        Quests quests = new Quests(this);
        Regions regions = new Regions(this);
        PvpZones zones = new PvpZones(this);
        Auction auction = new Auction(this);
        trade = new Trade(this);
        casino = new Casino(this);
        Shop shop = new Shop(this);
        Misc misc = new Misc(this);
        Killer killer = new Killer(this);
        Npcs npcs = new Npcs(this);
        Kits kits = new Kits(this);
        Perks perks = new Perks(this);

        reg(quests, "quest", "quests");
        reg(regions, "rg", "rgg");
        reg(zones, "pvpwand", "pvpzone");
        reg(auction, "ah");
        reg(trade, "trade");
        reg(casino, "casino", "bet");
        reg(shop, "balance", "pay", "baltop", "eco", "sell", "setprice", "prices");
        reg(killer, "killer");
        reg(kits, "kit");
        reg(perks, "fly", "feed", "heal", "repair", "near", "time", "nick", "tptoggle", "ignore", "clear",
                "lightning", "sethome", "home", "delhome", "homes", "rank");
        reg(npcs, "setnpc", "delnpc", "gologram");
        reg(misc, "grant", "warp", "warps", "setwarp", "delwarp", "spawn", "setspawn",
                "tpa", "tpaccept", "tpdeny", "vanish", "gm", "invsee", "bc");

        for (Object l : new Object[]{quests, regions, zones, auction, trade, misc, killer, npcs, kits, perks}) {
            Bukkit.getPluginManager().registerEvents((org.bukkit.event.Listener) l, this);
        }
        Bukkit.getScheduler().runTaskTimer(this, () -> eco.save(), 1200L, 1200L);
    }

    @Override
    public void onDisable() {
        if (casino != null) casino.refundAll();
        if (trade != null) trade.shutdown();
        if (eco != null) eco.save();
    }

    private void reg(CommandExecutor ex, String... names) {
        for (String n : names) {
            PluginCommand c = getCommand(n);
            if (c != null) c.setExecutor(ex);
            else getLogger().warning("Нет команды в plugin.yml: " + n);
        }
    }
}
