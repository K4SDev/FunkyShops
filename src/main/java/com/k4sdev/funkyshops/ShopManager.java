package com.k4sdev.funkyshops;

import java.io.File;
import java.io.FileWriter;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;

import org.bukkit.ChatColor;
import org.bukkit.Chunk;
import org.bukkit.Effect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.Sign;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.bukkit.util.config.Configuration;

/** Keeps all shops: saving, signs, display items, and buying/selling. */
public class ShopManager {
    public static final int CHEST = 54, WALL_SIGN = 68;
    private static final BlockFace[] SIDES = { BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST };

    private final FunkyShops plugin;
    private final File file;
    private final Map<String, Shop> byChest = new HashMap<String, Shop>();
    private final Map<String, Shop> bySign = new HashMap<String, Shop>();
    private final Set<Integer> displayIds = new HashSet<Integer>();

    public ShopManager(FunkyShops plugin, File file) {
        this.plugin = plugin;
        this.file = file;
    }

    /* ================= storage ================= */

    public void load() {
        byChest.clear(); bySign.clear();
        if (!file.exists()) return;
        Configuration c = new Configuration(file);
        c.load();
        List<String> keys = c.getKeys("shops");
        if (keys == null) return;
        for (String k : keys) {
            try {
                String n = "shops." + k + ".";
                Shop s = new Shop(c.getString(n + "world", "world"), c.getInt(n + "x", 0), c.getInt(n + "y", 0), c.getInt(n + "z", 0));
                s.owner = c.getString(n + "owner", "?");
                s.type = "buy".equals(c.getString(n + "type", "sell")) ? Shop.BUY : Shop.SELL;
                s.admin = c.getBoolean(n + "admin", false);
                s.itemId = c.getInt(n + "item", 1);
                s.itemData = (short) c.getInt(n + "data", 0);
                s.amount = c.getInt(n + "amount", 1);
                s.problem = c.getInt(n + "problem", Shop.OK);
                s.price = Math.round(c.getDouble(n + "price", 1) * 100);
                String[] sg = c.getString(n + "sign", "0;0;0").split(";");
                s.signX = Integer.parseInt(sg[0]); s.signY = Integer.parseInt(sg[1]); s.signZ = Integer.parseInt(sg[2]);
                add(s);
            } catch (Exception e) {
                plugin.getServer().getLogger().log(Level.WARNING, "[FunkyShops] Skipping broken shop entry " + k, e);
            }
        }
    }

    public void save() {
        Configuration c = new Configuration(file);
        Map<String, Object> all = new HashMap<String, Object>();
        int id = 0;
        for (Shop s : byChest.values()) {
            Map<String, Object> m = new HashMap<String, Object>();
            m.put("world", s.world); m.put("x", s.x); m.put("y", s.y); m.put("z", s.z);
            m.put("owner", s.owner);
            m.put("type", s.type == Shop.BUY ? "buy" : "sell");
            m.put("admin", s.admin);
            m.put("item", s.itemId);
            m.put("data", (int) s.itemData);
            m.put("amount", s.amount);
            m.put("problem", s.problem);
            m.put("price", s.price / 100.0);
            m.put("sign", s.signX + ";" + s.signY + ";" + s.signZ);
            all.put("shop" + (++id), m);
        }
        c.setProperty("shops", all);
        c.save();
    }

    private void add(Shop s) {
        byChest.put(s.key(), s);
        bySign.put(Shop.key(s.world, s.signX, s.signY, s.signZ), s);
    }

    public Collection<Shop> all() { return byChest.values(); }

    /* ================= lookups ================= */

    private static String key(Block b) { return Shop.key(b.getWorld().getName(), b.getX(), b.getY(), b.getZ()); }

    /** The shop a chest belongs to, also through the other half of a double chest. */
    public Shop byChest(Block b) {
        if (b.getTypeId() != CHEST) return null;
        Shop s = byChest.get(key(b));
        if (s != null) return s;
        Block o = otherHalf(b);
        return o == null ? null : byChest.get(key(o));
    }

    public Shop bySign(Block b) {
        if (b.getTypeId() != WALL_SIGN) return null;
        return bySign.get(key(b));
    }

    /** Shop chest (either half) or shop sign. */
    public Shop byBlock(Block b) {
        Shop s = byChest(b);
        return s != null ? s : bySign(b);
    }

    /** Is this block the space above a shop chest? */
    public Shop byDisplaySpot(Block b) {
        if (b.getY() < 1) return null;
        return byChest(b.getRelative(BlockFace.DOWN));   /* above either half of a (double) chest */
    }

    /** Where the display item floats: above the chest, or in the middle of a double chest. */
    public Location displayLocation(Shop s, World w) {
        double x = s.x + 0.5, z = s.z + 0.5;
        Block o = otherHalf(s.chest(w));
        if (o != null) { x = (s.x + o.getX()) / 2.0 + 0.5; z = (s.z + o.getZ()) / 2.0 + 0.5; }
        return new Location(w, x, s.y + 1.1, z);
    }

    /** The air blocks above the shop chest (two for a double chest). */
    public List<Block> displaySpots(Shop s, World w) {
        List<Block> l = new ArrayList<Block>();
        Block c = s.chest(w);
        l.add(c.getRelative(BlockFace.UP));
        Block o = otherHalf(c);
        if (o != null) l.add(o.getRelative(BlockFace.UP));
        return l;
    }

    public static Block otherHalf(Block b) {
        for (BlockFace f : SIDES) {
            Block n = b.getRelative(f);
            if (n.getTypeId() == CHEST) return n;
        }
        return null;
    }

    public boolean isDisplay(Entity e) { return displayIds.contains(e.getEntityId()); }

    /* ================= creating / removing ================= */

    /** Returns an error message, or null when the shop was made. */
    public String create(Player p, Block chest, int type, boolean admin, ItemStack item, int amount, long price) {
        if (byChest(chest) != null) return "This chest is already a shop.";
        Block other = otherHalf(chest);
        if (chest.getRelative(BlockFace.UP).getTypeId() != 0 || (other != null && other.getRelative(BlockFace.UP).getTypeId() != 0))
            return "The space above the chest must be empty, for the display item.";
        if (other != null && byChest.containsKey(key(other))) return "The other half of this chest is already a shop.";
        Block signSpot = findSignSpot(p, chest);
        if (signSpot == null) return "There is no free side next to the chest for the sign.";

        Shop s = new Shop(chest.getWorld().getName(), chest.getX(), chest.getY(), chest.getZ());
        s.owner = p.getName();
        s.type = type;
        s.admin = admin;
        s.itemId = item.getTypeId();
        s.itemData = isDamageable(item.getTypeId()) ? 0 : item.getDurability();
        s.amount = amount;
        s.price = price;
        s.signX = signSpot.getX(); s.signY = signSpot.getY(); s.signZ = signSpot.getZ();
        add(s);
        placeSign(s, chest.getWorld());
        spawnDisplay(s, chest.getWorld());
        save();
        log((admin ? "ADMIN " : "") + "CREATE " + p.getName() + " " + (type == Shop.BUY ? "buy" : "sell") + " "
            + amount + "x " + ItemNames.name(s.itemId, s.itemData) + " for " + Economy.num(price) + " at " + s.key());
        return null;
    }

    /** A free side of the chest for the wall sign, preferring the side facing the player. */
    private Block findSignSpot(Player p, Block chest) {
        Location pl = p.getLocation();
        double dx = pl.getX() - (chest.getX() + 0.5), dz = pl.getZ() - (chest.getZ() + 0.5);
        /* plain x/z offsets: old Bukkit's BlockFace names don't match the compass */
        int sx = dx > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        int[][] order = Math.abs(dx) > Math.abs(dz)
            ? new int[][] { { sx, 0 }, { 0, sz }, { 0, -sz }, { -sx, 0 } }
            : new int[][] { { 0, sz }, { sx, 0 }, { -sx, 0 }, { 0, -sz } };
        for (int[] o : order) {
            Block b = chest.getRelative(o[0], 0, o[1]);
            if (b.getTypeId() == 0) return b;
        }
        return null;
    }

    public void remove(Shop s) {
        World w = plugin.getServer().getWorld(s.world);
        removeDisplay(s);
        if (w != null) {
            Block sb = s.sign(w);
            if (sb.getTypeId() == WALL_SIGN) sb.setTypeId(0);
        }
        byChest.remove(s.key());
        bySign.remove(Shop.key(s.world, s.signX, s.signY, s.signZ));
        save();
        log("REMOVE " + s.owner + " shop at " + s.key());
    }

    /* ================= sign ================= */

    /** Wall sign data value for a sign on the given side of the chest. */
    private static byte signData(int dx, int dz) {
        if (dz == -1) return 2;
        if (dz == 1) return 3;
        if (dx == -1) return 4;
        return 5;
    }

    /** Beta clients disconnect on sign lines over 15 characters, colour codes included. */
    private static String line(ChatColor c, String text) {
        String s = c.toString() + text;
        return s.length() > 15 ? s.substring(0, 15) : s;
    }

    public void placeSign(Shop s, World w) {
        Block b = s.sign(w);
        if (b.getTypeId() != WALL_SIGN) {
            if (b.getTypeId() != 0) return;
            b.setTypeIdAndData(WALL_SIGN, signData(s.signX - s.x, s.signZ - s.z), false);
        }
        BlockState st = b.getState();
        if (!(st instanceof Sign)) return;
        Sign sign = (Sign) st;
        String cur = s.price == 100 ? plugin.cfg.currencySingular : plugin.cfg.currencyPlural;
        /* line 1: what the shop does and how many; line 2: the item (plain black text, so all 15 characters are free) */
        ChatColor c = s.admin ? ChatColor.DARK_PURPLE : s.isSelling() ? ChatColor.DARK_BLUE : ChatColor.DARK_RED;
        sign.setLine(0, line(c, (s.isSelling() ? "Selling " : "Buying ") + s.amount));
        sign.setLine(1, ItemNames.shortName(ItemNames.name(s.itemId, s.itemData), 15));
        String price = Economy.num(s.price);
        sign.setLine(2, line(ChatColor.DARK_GREEN, (price + " " + cur).length() <= 13 ? price + " " + cur : price));
        sign.setLine(3, s.admin ? line(ChatColor.DARK_PURPLE, "Admin Shop") : line(ChatColor.DARK_GRAY, s.owner));
        sign.update(true);
    }

    /* ================= display item ================= */

    private Field pickupField, ageField;
    private Method handleMethod;
    private boolean reflectionTried;

    /** Stops the item being picked up and despawning (works on CB1060 and Poseidon; skipped quietly elsewhere). */
    private void keepAlive(Item it) {
        try {
            if (!reflectionTried) {
                reflectionTried = true;
                handleMethod = it.getClass().getMethod("getHandle");
                Object h = handleMethod.invoke(it);
                Class<?> c = h.getClass();
                pickupField = c.getField("pickupDelay");
                Field age = c.getField("b");
                if (age.getType() == int.class) ageField = age;
            }
            if (handleMethod == null) return;
            Object h = handleMethod.invoke(it);
            if (pickupField != null) pickupField.setInt(h, 32000);
            if (ageField != null) ageField.setInt(h, 0);
        } catch (Throwable t) {
            handleMethod = null;   /* not available on this server: the respawn timer and pickup blocking still work */
        }
    }

    public void spawnDisplay(Shop s, World w) {
        removeDisplay(s);
        if (!w.isChunkLoaded(s.x >> 4, s.z >> 4)) return;
        for (Block b : displaySpots(s, w)) if (b.getTypeId() != 0) return;
        Item it = w.dropItem(displayLocation(s, w), new ItemStack(s.itemId, 1, s.itemData));
        it.setVelocity(new Vector(0, 0, 0));
        keepAlive(it);
        s.display = it;
        displayIds.add(it.getEntityId());
    }

    public void removeDisplay(Shop s) {
        if (s.display != null) {
            displayIds.remove(s.display.getEntityId());
            s.display.remove();
            s.display = null;
        }
    }

    /** Runs every second: keeps display items in place, alive, and the shop's sign and chest intact. */
    private int ticks;

    public void tick() {
        boolean checkNow = (++ticks % 5) == 0;
        List<Shop> gone = new ArrayList<Shop>();
        for (Shop s : byChest.values()) {
            World w = plugin.getServer().getWorld(s.world);
            if (w == null) continue;
            if (!w.isChunkLoaded(s.x >> 4, s.z >> 4)) { removeDisplay(s); if (checkNow) checkStatus(s, w, false); continue; }
            if (checkNow) checkStatus(s, w, true);
            if (w.getBlockTypeIdAt(s.x, s.y, s.z) != CHEST) { gone.add(s); continue; }
            if (w.getBlockTypeIdAt(s.signX, s.signY, s.signZ) != WALL_SIGN && w.isChunkLoaded(s.signX >> 4, s.signZ >> 4)) placeSign(s, w);
            for (Block spot : displaySpots(s, w)) if (spot.getTypeId() != 0) {
                List<Block> l = new ArrayList<Block>(); l.add(spot);
                Explosions.breakBlocks(l, 1.0f);   /* drops it as an item, so nothing is lost */
            }
            pushAwayThrownItems(s, w);
            Item it = s.display;
            if (it == null || it.isDead() || !it.getWorld().getName().equals(s.world)
                    || it.getLocation().toVector().distanceSquared(displayLocation(s, w).toVector()) > 0.09) {
                spawnDisplay(s, w);
            } else {
                keepAlive(it);
            }
        }
        for (Shop s : gone) {
            plugin.getServer().getLogger().info("[FunkyShops] Chest of shop at " + s.key() + " is gone, removing the shop");
            remove(s);
        }
    }

    /** Items thrown onto a shop could pose as a fake display item: slide them off the chest. */
    private void pushAwayThrownItems(Shop s, World w) {
        Location c = displayLocation(s, w);
        Set<Chunk> chunks = new HashSet<Chunk>();
        for (Block spot : displaySpots(s, w)) chunks.add(spot.getChunk());
        for (Chunk ch : chunks) for (Entity e : ch.getEntities()) {
            if (!(e instanceof Item) || isDisplay(e)) continue;
            Location l = e.getLocation();
            if (l.getY() < s.y + 0.9 || l.getY() > s.y + 2.5 || byDisplaySpot(w.getBlockAt(l.getBlockX(), s.y + 1, l.getBlockZ())) != s) continue;
            double dx = l.getX() - c.getX(), dz = l.getZ() - c.getZ();
            if (Math.abs(dx) < 0.05 && Math.abs(dz) < 0.05) dx = 0.1;
            double len = Math.sqrt(dx * dx + dz * dz);
            e.setVelocity(new Vector(dx / len * 0.3, 0.25, dz / len * 0.3));
        }
    }

    /** Light smoke around display items that a player is near. */
    public void smoke() {
        Player[] online = plugin.getServer().getOnlinePlayers();
        if (online.length == 0) return;
        for (Shop s : byChest.values()) {
            if (s.display == null || s.display.isDead()) continue;
            Location l = s.display.getLocation();
            for (Player p : online) {
                if (p.getWorld().getName().equals(s.world) && p.getLocation().distanceSquared(l) < 24 * 24) {
                    Location d = displayLocation(s, l.getWorld());
                    l.getWorld().playEffect(new Location(l.getWorld(), d.getX(), s.y + 1.2, d.getZ()), Effect.SMOKE, 4);
                    break;
                }
            }
        }
    }

    /** Display items are never saved with the chunk; remove ours before it unloads. */
    public void chunkUnload(Chunk c) {
        for (Shop s : byChest.values()) {
            if (!s.world.equals(c.getWorld().getName())) continue;
            boolean here = (s.x >> 4) == c.getX() && (s.z >> 4) == c.getZ();
            if (s.display != null) {
                Location l = s.display.getLocation();
                if ((l.getBlockX() >> 4) == c.getX() && (l.getBlockZ() >> 4) == c.getZ()) here = true;
            }
            if (here) removeDisplay(s);
        }
    }

    /** Removes leftover display items (e.g. after a crash) lying on shop chests in this chunk. */
    public void cleanChunk(Chunk c) {
        for (Entity e : c.getEntities()) {
            if (!(e instanceof Item) || isDisplay(e)) continue;
            Location l = e.getLocation();
            Shop s = byDisplaySpot(l.getBlock());
            if (s == null) continue;
            Location d = displayLocation(s, c.getWorld());
            if (Math.abs(l.getX() - d.getX()) > 0.25 || Math.abs(l.getZ() - d.getZ()) > 0.25) continue;
            ItemStack st = ((Item) e).getItemStack();
            if (st != null && st.getTypeId() == s.itemId && st.getAmount() == 1) e.remove();
        }
    }

    public void removeAllDisplays() {
        for (Shop s : byChest.values()) removeDisplay(s);
        displayIds.clear();
    }

    /* ================= inventories ================= */

    public static boolean isDamageable(int id) {
        Material m = Material.getMaterial(id);
        return m != null && m.getMaxDurability() > 0;
    }

    private static boolean matches(ItemStack st, Shop s) {
        if (st == null || st.getTypeId() != s.itemId || st.getAmount() <= 0) return false;
        return st.getDurability() == s.itemData;   /* tools: only unused ones (data 0) */
    }

    private static int maxStack(int id) {
        Material m = Material.getMaterial(id);
        int n = m == null ? 64 : m.getMaxStackSize();
        return n <= 0 ? 64 : n;
    }

    /** Both halves of a double chest. */
    public static List<Inventory> chestInventories(Block chest) {
        List<Inventory> l = new ArrayList<Inventory>();
        BlockState st = chest.getState();
        if (st instanceof Chest) l.add(((Chest) st).getInventory());
        Block o = otherHalf(chest);
        if (o != null) {
            BlockState os = o.getState();
            if (os instanceof Chest) l.add(((Chest) os).getInventory());
        }
        return l;
    }

    public static int count(List<Inventory> invs, Shop s) {
        int n = 0;
        for (Inventory inv : invs) for (ItemStack st : inv.getContents()) if (matches(st, s)) n += st.getAmount();
        return n;
    }

    public static int space(List<Inventory> invs, Shop s) {
        int max = maxStack(s.itemId), n = 0;
        for (Inventory inv : invs) for (ItemStack st : inv.getContents()) {
            if (st == null || st.getTypeId() == 0 || st.getAmount() <= 0) n += max;
            else if (matches(st, s) && st.getAmount() < max) n += max - st.getAmount();
        }
        return n;
    }

    public static void take(List<Inventory> invs, Shop s, int amount) {
        for (Inventory inv : invs) {
            ItemStack[] c = inv.getContents();
            for (int i = 0; i < c.length && amount > 0; i++) {
                if (!matches(c[i], s)) continue;
                int t = Math.min(amount, c[i].getAmount());
                amount -= t;
                if (t == c[i].getAmount()) inv.setItem(i, null);
                else { c[i].setAmount(c[i].getAmount() - t); inv.setItem(i, c[i]); }
            }
        }
    }

    public static void give(List<Inventory> invs, Shop s, int amount) {
        int max = maxStack(s.itemId);
        for (Inventory inv : invs) {                         /* top up stacks first */
            ItemStack[] c = inv.getContents();
            for (int i = 0; i < c.length && amount > 0; i++) {
                if (matches(c[i], s) && c[i].getAmount() < max) {
                    int t = Math.min(amount, max - c[i].getAmount());
                    c[i].setAmount(c[i].getAmount() + t); inv.setItem(i, c[i]); amount -= t;
                }
            }
        }
        for (Inventory inv : invs) {                         /* then empty slots */
            ItemStack[] c = inv.getContents();
            for (int i = 0; i < c.length && amount > 0; i++) {
                if (c[i] == null || c[i].getTypeId() == 0 || c[i].getAmount() <= 0) {
                    int t = Math.min(amount, max);
                    inv.setItem(i, new ItemStack(s.itemId, t, s.itemData)); amount -= t;
                }
            }
        }
    }

    /* ================= trading ================= */

    public void trade(Player p, Shop s) {
        World w = p.getWorld();
        Economy eco = plugin.economy;
        String item = s.amount + " " + ItemNames.name(s.itemId, s.itemData);
        String price = plugin.money(s.price);
        List<Inventory> player = new ArrayList<Inventory>();
        player.add(p.getInventory());
        List<Inventory> chest = chestInventories(s.chest(w));
        String who = s.admin ? "the server" : s.owner;

        if (s.isSelling()) {
            if (!s.admin && count(chest, s) < s.amount) { msg(p, ChatColor.RED + "This shop is out of stock."); checkStatus(s, w, true); return; }
            if (eco.get(p.getName()) < s.price) { msg(p, ChatColor.RED + "You need " + price + ", you have " + Economy.num(eco.get(p.getName())) + "."); return; }
            if (space(player, s) < s.amount) { msg(p, ChatColor.RED + "Not enough room in your inventory."); return; }
            if (!eco.take(p.getName(), s.price)) return;
            if (!s.admin) { take(chest, s, s.amount); eco.add(s.owner, s.price); }
            give(player, s, s.amount);
            p.updateInventory();
            msg(p, ChatColor.GREEN + "You bought " + ChatColor.WHITE + item + ChatColor.GREEN + " from " + who + " for " + ChatColor.WHITE + price + ChatColor.GREEN + ".");
            tellOwner(s, ChatColor.GREEN + p.getName() + " bought " + item + " from your shop for " + price + ".");
            eco.save();
            record(s, p, true);
            checkStatus(s, w, true);
            log("BUY " + p.getName() + " bought " + item + " from " + who + " for " + Economy.num(s.price) + " at " + s.key());
        } else {
            if (count(player, s) < s.amount) { msg(p, ChatColor.RED + "You need " + item + " to sell here."); return; }
            if (!s.admin && eco.get(s.owner) < s.price) { msg(p, ChatColor.RED + "The owner can't afford to buy right now."); checkStatus(s, w, true); return; }
            if (!s.admin && space(chest, s) < s.amount) { msg(p, ChatColor.RED + "This shop's chest is full."); checkStatus(s, w, true); return; }
            if (!s.admin && !eco.take(s.owner, s.price)) return;
            take(player, s, s.amount);
            if (!s.admin) give(chest, s, s.amount);
            eco.add(p.getName(), s.price);
            p.updateInventory();
            msg(p, ChatColor.GREEN + "You sold " + ChatColor.WHITE + item + ChatColor.GREEN + " to " + who + " for " + ChatColor.WHITE + price + ChatColor.GREEN + ".");
            tellOwner(s, ChatColor.GREEN + p.getName() + " sold " + item + " to your shop for " + price + ".");
            eco.save();
            record(s, p, false);
            checkStatus(s, w, true);
            log("SELL " + p.getName() + " sold " + item + " to " + who + " for " + Economy.num(s.price) + " at " + s.key());
        }
    }

    private void record(Shop s, Player customer, boolean customerBought) {
        if (s.admin) return;
        SalesHistory.Entry e = new SalesHistory.Entry();
        e.time = System.currentTimeMillis(); e.customer = customer.getName(); e.customerBought = customerBought;
        e.amount = s.amount; e.itemId = s.itemId; e.itemData = s.itemData; e.price = s.price; e.where = s.where();
        plugin.history.record(s.owner, e);
    }

    /* ================= restock warnings ================= */

    /** Works out what's wrong with a shop. Stock and chest space are only known while its chunk is loaded. */
    public void checkStatus(Shop s, World w, boolean chunkLoaded) {
        if (s.admin) return;
        int p = s.problem;
        if (!s.isSelling() && plugin.economy.get(s.owner) < s.price) p = Shop.OWNER_BROKE;
        else if (chunkLoaded) {
            List<Inventory> chest = chestInventories(s.chest(w));
            if (s.isSelling()) p = count(chest, s) < s.amount ? Shop.SOLD_OUT : Shop.OK;
            else p = space(chest, s) < s.amount ? Shop.CHEST_FULL : Shop.OK;
        } else if (p == Shop.OWNER_BROKE) p = Shop.OK;
        if (p == s.problem) return;
        s.problem = p;
        save();
        if (p == Shop.OK) return;
        Player o = plugin.getServer().getPlayer(s.owner);
        if (o != null && o.getName().equalsIgnoreCase(s.owner)) msg(o, ChatColor.YELLOW + problemText(s));
    }

    public String problemText(Shop s) {
        String item = ItemNames.name(s.itemId, s.itemData);
        switch (s.problem) {
            case Shop.SOLD_OUT: return "Your " + item + " shop at " + s.where() + " is sold out.";
            case Shop.CHEST_FULL: return "Your shop buying " + item + " at " + s.where() + " is full. Empty the chest so it can buy more.";
            case Shop.OWNER_BROKE: return "Your shop buying " + item + " at " + s.where() + " has stopped: you need " + plugin.money(s.price) + " for each purchase.";
        }
        return "";
    }

    public List<Shop> problems(String owner) {
        List<Shop> l = new ArrayList<Shop>();
        for (Shop s : byChest.values()) if (!s.admin && s.problem != Shop.OK && s.owner.equalsIgnoreCase(owner)) l.add(s);
        return l;
    }

    public void info(Player p, Shop s) {
        World w = p.getWorld();
        String item = s.amount + " " + ItemNames.name(s.itemId, s.itemData);
        String price = plugin.money(s.price);
        msg(p, ChatColor.YELLOW + (s.admin ? "Server shop" : s.owner + "'s shop") + ": "
            + (s.isSelling() ? "sells " : "buys ") + ChatColor.WHITE + item + ChatColor.YELLOW + " for " + ChatColor.WHITE + price);
        if (!s.admin) {
            List<Inventory> chest = chestInventories(s.chest(w));
            if (s.isSelling()) msg(p, ChatColor.GRAY + "In stock: " + count(chest, s) + " (" + count(chest, s) / s.amount + " sales)");
            else msg(p, ChatColor.GRAY + "Room for: " + space(chest, s) + " more");
        }
        msg(p, ChatColor.GRAY + "Right-click the chest or sign to " + (s.isSelling() ? "buy." : "sell."));
    }

    private void tellOwner(Shop s, String m) {
        if (s.admin) return;
        Player o = plugin.getServer().getPlayer(s.owner);
        if (o != null && o.isOnline() && o.getName().equalsIgnoreCase(s.owner)) msg(o, m);
    }

    public static void msg(Player p, String m) {
        for (String l : wrap(ChatColor.GOLD + "[Shop] " + ChatColor.WHITE + m)) p.sendMessage(l);
    }

    /** Beta cuts chat lines at 60 characters (colour codes included), often mid-word.
     *  Wrap at spaces instead and carry the colour over to the next line. */
    public static List<String> wrap(String m) {
        List<String> out = new ArrayList<String>();
        String color = "";
        while (m.length() > 60) {
            int cut = m.lastIndexOf(' ', 60);
            if (cut <= 10) cut = 60;
            if (m.charAt(cut - 1) == '\u00a7') cut--;
            String part = m.substring(0, cut);
            out.add(part);
            for (int i = 0; i < part.length() - 1; i++) if (part.charAt(i) == '\u00a7') color = part.substring(i, i + 2);
            m = color + m.substring(cut).trim();
        }
        out.add(m);
        return out;
    }

    private final SimpleDateFormat logDate = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    public void log(String line) {
        if (!plugin.cfg.logTransactions) return;
        try {
            FileWriter fw = new FileWriter(new File(plugin.getDataFolder(), "transactions.log"), true);
            fw.write(logDate.format(new Date()) + " " + line + "\n");
            fw.close();
        } catch (Exception e) { /* logging must never break a trade */ }
    }
}
