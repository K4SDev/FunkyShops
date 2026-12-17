package com.k4sdev.funkyshops;

import java.io.File;
import java.util.List;
import java.util.Map;

import org.bukkit.ChatColor;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.config.Configuration;

public class FunkyShops extends JavaPlugin {
    public static class Cfg {
        public String currencySingular, currencyPlural;
        public long startingBalance;
        public boolean smoke;
        public int smokeInterval;
        public int maxShops;
        public boolean logTransactions;
    }

    public Cfg cfg;
    public Economy economy;
    public ShopManager shops;
    public SalesHistory history;
    private int displayTask = -1, smokeTask = -1, saveTask = -1;

    @Override
    public void onEnable() {
        getDataFolder().mkdirs();
        loadConfig();
        economy = new Economy(new File(getDataFolder(), "balances.yml"), cfg.startingBalance);
        history = new SalesHistory(new File(getDataFolder(), "sales.yml"));
        shops = new ShopManager(this, new File(getDataFolder(), "shops.yml"));
        shops.load();

        Listeners l = new Listeners(this);
        PluginManager pm = getServer().getPluginManager();
        pm.registerEvent(Event.Type.PLAYER_JOIN, l.player, Event.Priority.Monitor, this);
        pm.registerEvent(Event.Type.PLAYER_QUIT, l.player, Event.Priority.Monitor, this);
        pm.registerEvent(Event.Type.PLAYER_INTERACT, l.player, Event.Priority.High, this);
        pm.registerEvent(Event.Type.PLAYER_PICKUP_ITEM, l.player, Event.Priority.Highest, this);
        pm.registerEvent(Event.Type.PLAYER_BUCKET_EMPTY, l.player, Event.Priority.Highest, this);
        pm.registerEvent(Event.Type.BLOCK_BREAK, l.block, Event.Priority.Highest, this);
        pm.registerEvent(Event.Type.BLOCK_PLACE, l.block, Event.Priority.Highest, this);
        pm.registerEvent(Event.Type.BLOCK_BURN, l.block, Event.Priority.Highest, this);
        pm.registerEvent(Event.Type.SIGN_CHANGE, l.block, Event.Priority.Highest, this);
        pm.registerEvent(Event.Type.BLOCK_IGNITE, l.block, Event.Priority.Highest, this);
        pm.registerEvent(Event.Type.BLOCK_FROMTO, l.block, Event.Priority.Highest, this);
        pm.registerEvent(Event.Type.BLOCK_FORM, l.block, Event.Priority.Highest, this);
        pm.registerEvent(Event.Type.BLOCK_PHYSICS, l.block, Event.Priority.Highest, this);
        pm.registerEvent(Event.Type.BLOCK_PISTON_EXTEND, l.block, Event.Priority.Highest, this);
        pm.registerEvent(Event.Type.BLOCK_PISTON_RETRACT, l.block, Event.Priority.Highest, this);
        pm.registerEvent(Event.Type.ENTITY_EXPLODE, l.entity, Event.Priority.Highest, this);
        pm.registerEvent(Event.Type.ENTITY_DAMAGE, l.entity, Event.Priority.Highest, this);
        pm.registerEvent(Event.Type.CHUNK_UNLOAD, l.world, Event.Priority.Monitor, this);
        pm.registerEvent(Event.Type.CHUNK_LOAD, l.world, Event.Priority.Monitor, this);

        for (Player p : getServer().getOnlinePlayers()) economy.ensureAccount(p.getName());   /* after /reload */
        for (org.bukkit.World w : getServer().getWorlds())
            for (org.bukkit.Chunk c : w.getLoadedChunks()) shops.cleanChunk(c);

        displayTask = getServer().getScheduler().scheduleSyncRepeatingTask(this, new Runnable() {
            public void run() { shops.tick(); }
        }, 20L, 20L);
        if (cfg.smoke) smokeTask = getServer().getScheduler().scheduleSyncRepeatingTask(this, new Runnable() {
            public void run() { shops.smoke(); }
        }, 40L, Math.max(1, cfg.smokeInterval) * 20L);
        saveTask = getServer().getScheduler().scheduleSyncRepeatingTask(this, new Runnable() {
            public void run() { economy.save(); }
        }, 600L, 600L);

        System.out.println("[FunkyShops] version " + getDescription().getVersion() + " enabled, " + shops.all().size() + " shops loaded.");
    }

    @Override
    public void onDisable() {
        getServer().getScheduler().cancelTasks(this);
        if (history != null) for (Player p : getServer().getOnlinePlayers()) history.seen(p.getName());
        if (shops != null) { shops.removeAllDisplays(); shops.save(); }
        if (economy != null) economy.save();
        System.out.println("[FunkyShops] disabled.");
    }

    private void loadConfig() {
        File f = new File(getDataFolder(), "config.yml");
        Configuration c = new Configuration(f);
        c.load();
        cfg = new Cfg();
        cfg.currencySingular = c.getString("currency.singular", "coin");
        cfg.currencyPlural = c.getString("currency.plural", "coins");
        cfg.startingBalance = Math.round(c.getDouble("starting-balance", 100) * 100);
        cfg.smoke = c.getBoolean("display.smoke", true);
        cfg.smokeInterval = c.getInt("display.smoke-interval-seconds", 3);
        cfg.maxShops = c.getInt("max-shops-per-player", 0);
        cfg.logTransactions = c.getBoolean("log-transactions", true);
        if (!f.exists()) {
            c.setProperty("currency.singular", cfg.currencySingular);
            c.setProperty("currency.plural", cfg.currencyPlural);
            c.setProperty("starting-balance", cfg.startingBalance / 100.0);
            c.setProperty("display.smoke", cfg.smoke);
            c.setProperty("display.smoke-interval-seconds", cfg.smokeInterval);
            c.setProperty("max-shops-per-player", cfg.maxShops);
            c.setProperty("log-transactions", cfg.logTransactions);
            c.save();
        }
    }

    public String money(long cents) {
        return Economy.num(cents) + " " + (cents == 100 ? cfg.currencySingular : cfg.currencyPlural);
    }

    /** CB1060's CommandSender has no getName(). */
    private static String nameOf(CommandSender s) { return s instanceof Player ? ((Player) s).getName() : "Console"; }

    private static void send(CommandSender s, String m) {
        for (String l : ShopManager.wrap(ChatColor.GOLD + "[Shop] " + ChatColor.WHITE + m)) s.sendMessage(l);
    }

    private static boolean perm(CommandSender s, String p) {
        return !(s instanceof Player) || ((Player) s).hasPermission(p) || s.isOp();
    }

    /* ================= commands ================= */

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        String n = cmd.getName().toLowerCase();
        if (n.equals("shop")) return shopCommand(sender, a);
        if (n.equals("money")) {
            if (a.length == 0) {
                if (!(sender instanceof Player)) { send(sender, "Usage: /money <player>"); return true; }
                send(sender, "Balance: " + ChatColor.GREEN + money(economy.get(nameOf(sender))));
            } else {
                if (!economy.hasAccount(a[0])) { send(sender, ChatColor.RED + "No player called " + a[0] + "."); return true; }
                send(sender, a[0] + "'s balance: " + ChatColor.GREEN + money(economy.get(a[0])));
            }
            return true;
        }
        if (n.equals("pay")) {
            if (!(sender instanceof Player)) { send(sender, "Only players can pay."); return true; }
            if (a.length != 2) return false;
            long amt = Economy.parse(a[1]);
            if (amt <= 0) { send(sender, ChatColor.RED + "Enter an amount like 10 or 2.5"); return true; }
            Player to = getServer().getPlayer(a[0]);
            String toName = to != null ? to.getName() : a[0];
            if (to == null && !economy.hasAccount(a[0])) { send(sender, ChatColor.RED + "No player called " + a[0] + "."); return true; }
            if (toName.equalsIgnoreCase(nameOf(sender))) { send(sender, ChatColor.RED + "You can't pay yourself."); return true; }
            if (!economy.take(nameOf(sender), amt)) { send(sender, ChatColor.RED + "You don't have " + money(amt) + "."); return true; }
            economy.add(toName, amt);
            send(sender, "You paid " + ChatColor.GREEN + money(amt) + ChatColor.WHITE + " to " + toName + ".");
            if (to != null) send(to, nameOf(sender) + " paid you " + ChatColor.GREEN + money(amt) + ChatColor.WHITE + ".");
            economy.save();
            shops.log("PAY " + nameOf(sender) + " paid " + Economy.num(amt) + " to " + toName);
            return true;
        }
        if (n.equals("baltop")) {
            List<Map.Entry<String, Long>> all = economy.sorted();
            int pages = Math.max(1, (all.size() + 9) / 10), page = 1;
            if (a.length > 0) try { page = Integer.parseInt(a[0]); } catch (NumberFormatException e) { }
            page = Math.max(1, Math.min(pages, page));
            send(sender, "Richest players" + (pages > 1 ? " (page " + page + "/" + pages + ")" : "") + ":");
            for (int i = (page - 1) * 10; i < Math.min(all.size(), page * 10); i++) {
                Map.Entry<String, Long> e = all.get(i);
                sender.sendMessage(ChatColor.GRAY + "" + (i + 1) + ". " + ChatColor.WHITE + e.getKey() + ChatColor.GRAY + " - " + ChatColor.GREEN + money(e.getValue()));
            }
            if (sender instanceof Player) {
                for (int i = 0; i < all.size(); i++) if (all.get(i).getKey().equalsIgnoreCase(nameOf(sender))) {
                    if (i < (page - 1) * 10 || i >= page * 10)
                        sender.sendMessage(ChatColor.GRAY + "You: #" + (i + 1) + " with " + ChatColor.GREEN + money(all.get(i).getValue()));
                    break;
                }
            }
            if (page < pages) sender.sendMessage(ChatColor.GRAY + "Next page: /baltop " + (page + 1));
            return true;
        }
        if (n.equals("eco")) {
            if (!perm(sender, "funkyshops.eco")) { send(sender, ChatColor.RED + "You don't have permission."); return true; }
            if (a.length != 3) return false;
            long amt = Economy.parse(a[2]);
            if (amt < 0) { send(sender, ChatColor.RED + "Enter an amount like 10 or 2.5"); return true; }
            Player t = getServer().getPlayer(a[1]);
            String name = t != null ? t.getName() : a[1];
            String op = a[0].toLowerCase();
            if (op.equals("give")) economy.add(name, amt);
            else if (op.equals("take")) economy.set(name, economy.get(name) - amt);
            else if (op.equals("set")) economy.set(name, amt);
            else return false;
            send(sender, name + " now has " + ChatColor.GREEN + money(economy.get(name)) + ChatColor.WHITE + ".");
            economy.save();
            shops.log("ECO " + nameOf(sender) + " " + op + " " + Economy.num(amt) + " " + name);
            return true;
        }
        return false;
    }

    private Block target(Player p) {
        try { return p.getTargetBlock(null, 6); } catch (Exception e) { return null; }
    }

    private boolean shopCommand(CommandSender sender, String[] a) {
        if (!(sender instanceof Player)) { send(sender, "Shop commands are for players."); return true; }
        Player p = (Player) sender;
        String sub = a.length == 0 ? "help" : a[0].toLowerCase();

        if (sub.equals("create")) {
            if (!perm(p, "funkyshops.create")) { send(p, ChatColor.RED + "You don't have permission to make shops."); return true; }
            if (a.length < 3) { send(p, "Usage: /shop create <sell|buy> <price> [amount] [admin]"); return true; }
            int type;
            if (a[1].equalsIgnoreCase("sell")) type = Shop.SELL;
            else if (a[1].equalsIgnoreCase("buy")) type = Shop.BUY;
            else { send(p, ChatColor.RED + "Use sell (you sell to players) or buy (you buy from players)."); return true; }
            long price = Economy.parse(a[2]);
            if (price <= 0) { send(p, ChatColor.RED + "Enter a price like 10 or 2.5"); return true; }
            ItemStack hand = p.getItemInHand();
            if (hand == null || hand.getTypeId() == 0) { send(p, ChatColor.RED + "Hold the item you want to trade."); return true; }
            int amount = hand.getAmount();
            boolean admin = false;
            for (int i = 3; i < a.length; i++) {
                if (a[i].equalsIgnoreCase("admin")) admin = true;
                else {
                    try { amount = Integer.parseInt(a[i]); } catch (NumberFormatException e) { send(p, ChatColor.RED + "Amount must be a number."); return true; }
                }
            }
            if (amount < 1 || amount > 64 * 9) { send(p, ChatColor.RED + "Amount must be between 1 and 576."); return true; }
            if (admin && !perm(p, "funkyshops.admin")) { send(p, ChatColor.RED + "Only admins can make admin shops."); return true; }
            if (!admin && cfg.maxShops > 0 && countShops(p.getName()) >= cfg.maxShops) {
                send(p, ChatColor.RED + "You already have the maximum of " + cfg.maxShops + " shops."); return true;
            }
            Block b = target(p);
            if (b == null || b.getTypeId() != ShopManager.CHEST) { send(p, ChatColor.RED + "Look at a chest (within 6 blocks)."); return true; }
            if (!canOpen(p, b)) { send(p, ChatColor.RED + "You don't have access to this chest."); return true; }
            String err = shops.create(p, b, type, admin, hand, amount, price);
            if (err != null) { send(p, ChatColor.RED + err); return true; }
            String item = amount + " " + ItemNames.name(hand.getTypeId(), ShopManager.isDamageable(hand.getTypeId()) ? 0 : hand.getDurability());
            send(p, ChatColor.GREEN + "Shop created: " + (type == Shop.SELL ? "selling " : "buying ") + ChatColor.WHITE + item
                + ChatColor.GREEN + " for " + ChatColor.WHITE + money(price) + ChatColor.GREEN + ".");
            if (type == Shop.SELL && !admin) send(p, ChatColor.GRAY + "Put the items in the chest to stock it.");
            if (type == Shop.BUY && !admin) send(p, ChatColor.GRAY + "Bought items go into the chest; payment comes from your balance.");
            if (ShopManager.isDamageable(hand.getTypeId())) send(p, ChatColor.GRAY + "Tools and armour: only unused ones are traded.");
            return true;
        }

        if (sub.equals("remove") || sub.equals("info") || sub.equals("set")) {
            Block b = target(p);
            Shop s = b == null ? null : shops.byBlock(b);
            if (s == null) { send(p, ChatColor.RED + "Look at a shop chest or sign."); return true; }
            boolean mine = !s.admin && p.getName().equalsIgnoreCase(s.owner);
            boolean admin = perm(p, "funkyshops.admin");
            if (sub.equals("info")) { shops.info(p, s); return true; }
            if (!mine && !admin) { send(p, ChatColor.RED + "This isn't your shop."); return true; }
            if (sub.equals("remove")) {
                shops.remove(s);
                send(p, ChatColor.GREEN + "Shop removed." + (s.admin ? "" : " The chest and its items stay."));
                return true;
            }
            if (a.length < 2) { send(p, "Usage: /shop set <price> [amount]"); return true; }
            long price = Economy.parse(a[1]);
            if (price <= 0) { send(p, ChatColor.RED + "Enter a price like 10 or 2.5"); return true; }
            int amount = s.amount;
            if (a.length >= 3) {
                try { amount = Integer.parseInt(a[2]); } catch (NumberFormatException e) { send(p, ChatColor.RED + "Amount must be a number."); return true; }
                if (amount < 1 || amount > 64 * 9) { send(p, ChatColor.RED + "Amount must be between 1 and 576."); return true; }
            }
            s.price = price; s.amount = amount;
            shops.placeSign(s, b.getWorld());
            shops.save();
            send(p, ChatColor.GREEN + "Shop now " + (s.isSelling() ? "sells " : "buys ") + ChatColor.WHITE + amount + " "
                + ItemNames.name(s.itemId, s.itemData) + ChatColor.GREEN + " for " + ChatColor.WHITE + money(price) + ChatColor.GREEN + ".");
            return true;
        }

        if (sub.equals("sales")) {
            List<SalesHistory.Entry> l = history.get(p.getName());
            if (l.isEmpty()) { send(p, "No sales yet."); return true; }
            int pages = (l.size() + 7) / 8, page = 1;
            if (a.length > 1) try { page = Integer.parseInt(a[1]); } catch (NumberFormatException e) { }
            page = Math.max(1, Math.min(pages, page));
            send(p, "Your shop sales" + (pages > 1 ? " (page " + page + "/" + pages + ")" : "") + ":");
            for (int i = (page - 1) * 8; i < Math.min(l.size(), page * 8); i++) p.sendMessage(saleLine(l.get(i), true));
            if (page < pages) p.sendMessage(ChatColor.GRAY + "Older: /shop sales " + (page + 1));
            return true;
        }

        if (sub.equals("list")) {
            int i = 0;
            for (Shop s : shops.all()) {
                if (s.admin || !s.owner.equalsIgnoreCase(p.getName())) continue;
                if (i++ == 0) send(p, "Your shops:");
                p.sendMessage(ChatColor.GRAY + "- " + ChatColor.WHITE + (s.isSelling() ? "Sells " : "Buys ") + s.amount + " "
                    + ItemNames.name(s.itemId, s.itemData) + ChatColor.GRAY + " at " + s.x + ", " + s.y + ", " + s.z + " (" + s.world + ")"
                    + (s.problem == Shop.SOLD_OUT ? ChatColor.YELLOW + " sold out" : s.problem == Shop.CHEST_FULL ? ChatColor.YELLOW + " full"
                       : s.problem == Shop.OWNER_BROKE ? ChatColor.YELLOW + " no coins" : ""));
            }
            if (i == 0) send(p, "You don't have any shops yet.");
            return true;
        }

        send(p, ChatColor.YELLOW + "Chest shops - look at a chest and hold the item:");
        p.sendMessage(ChatColor.WHITE + "/shop create sell <price> [amount]" + ChatColor.GRAY + " - players buy from you");
        p.sendMessage(ChatColor.WHITE + "/shop create buy <price> [amount]" + ChatColor.GRAY + " - players sell to you");
        p.sendMessage(ChatColor.WHITE + "/shop set <price> [amount]" + ChatColor.GRAY + " - change a shop");
        p.sendMessage(ChatColor.WHITE + "/shop remove" + ChatColor.GRAY + " - remove your shop");
        p.sendMessage(ChatColor.WHITE + "/shop info" + ChatColor.GRAY + ", " + ChatColor.WHITE + "/shop list" + ChatColor.GRAY + ", " + ChatColor.WHITE + "/shop sales");
        p.sendMessage(ChatColor.WHITE + "/money, /pay <player> <amount>, /baltop");
        return true;
    }

    /** One line of sales history, e.g. "2h ago Steve bought 16 Cobblestone +5 coins". */
    private String saleLine(SalesHistory.Entry e, boolean withTime) {
        String line = (withTime ? ChatColor.GRAY + SalesHistory.ago(e.time) + " " : "") + ChatColor.WHITE + e.customer
            + (e.customerBought ? " bought " : " sold you ") + e.amount + " " + ItemNames.name(e.itemId, e.itemData) + " "
            + (e.customerBought ? ChatColor.GREEN + "+" : ChatColor.RED + "-") + money(e.price);
        return line.length() <= 60 ? line : ShopManager.wrap(line).get(0);
    }

    /** Shown shortly after an owner joins: what sold while they were away, and shops that need attention. */
    public void loginSummary(Player p) {
        if (!p.isOnline()) return;
        List<SalesHistory.Entry> l = history.sinceLastSeen(p.getName());
        history.seen(p.getName());
        if (!l.isEmpty()) {
            long earned = 0, spent = 0;
            for (SalesHistory.Entry e : l) { if (e.customerBought) earned += e.price; else spent += e.price; }
            send(p, ChatColor.YELLOW + "While you were away: " + l.size() + (l.size() == 1 ? " trade" : " trades")
                + (earned > 0 ? ChatColor.GREEN + " +" + money(earned) : "") + (spent > 0 ? ChatColor.RED + " -" + money(spent) : ""));
            for (int i = 0; i < Math.min(3, l.size()); i++) p.sendMessage(saleLine(l.get(i), true));
            if (l.size() > 3) p.sendMessage(ChatColor.GRAY + "See all with /shop sales");
        }
        List<Shop> bad = shops.problems(p.getName());
        for (int i = 0; i < Math.min(3, bad.size()); i++) send(p, ChatColor.YELLOW + shops.problemText(bad.get(i)));
        if (bad.size() > 3) send(p, ChatColor.YELLOW + "...and " + (bad.size() - 3) + " more shops need attention. See /shop list");
    }

    /** Asks the other plugins (LWC, Lockette, region plugins...) whether this player may open the chest,
     *  by sending them the same event a right-click would. Both halves of a double chest are checked. */
    private boolean canOpen(Player p, Block chest) {
        Block[] halves = { chest, ShopManager.otherHalf(chest) };
        for (Block h : halves) {
            if (h == null) continue;
            org.bukkit.event.player.PlayerInteractEvent test = new org.bukkit.event.player.PlayerInteractEvent(
                p, org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK, p.getItemInHand(), h, org.bukkit.block.BlockFace.SELF);
            getServer().getPluginManager().callEvent(test);
            if (test.isCancelled()) return false;
        }
        return true;
    }

    private int countShops(String name) {
        int n = 0;
        for (Shop s : shops.all()) if (!s.admin && s.owner.equalsIgnoreCase(name)) n++;
        return n;
    }
}
