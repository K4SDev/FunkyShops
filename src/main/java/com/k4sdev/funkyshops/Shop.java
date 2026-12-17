package com.k4sdev.funkyshops;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Item;

/** One chest shop. */
public class Shop {
    public static final int SELL = 0;   /* owner sells, players buy */
    public static final int BUY = 1;    /* owner buys, players sell */

    public final String world;
    public final int x, y, z;           /* the chest the shop was made on */
    public String owner;
    public int type;
    public boolean admin;
    public int itemId;
    public short itemData;
    public int amount;
    public long price;                  /* in cents */
    public int signX, signY, signZ;

    /* what's wrong with the shop, for restock warnings (saved) */
    public static final int OK = 0, SOLD_OUT = 1, CHEST_FULL = 2, OWNER_BROKE = 3;
    public int problem = OK;

    /* runtime only */
    public Item display;

    public Shop(String world, int x, int y, int z) {
        this.world = world; this.x = x; this.y = y; this.z = z;
    }

    public String key() { return key(world, x, y, z); }

    public static String key(String world, int x, int y, int z) {
        return world + ";" + x + ";" + y + ";" + z;
    }

    public Block chest(World w) { return w.getBlockAt(x, y, z); }
    public Block sign(World w) { return w.getBlockAt(signX, signY, signZ); }

    /** The air block above the chest, where the display item floats. */
    public boolean isDisplaySpot(Block b) {
        return b.getX() == x && b.getY() == y + 1 && b.getZ() == z && b.getWorld().getName().equals(world);
    }

    public Location displayLocation(World w) {
        return new Location(w, x + 0.5, y + 1.1, z + 0.5);
    }

    public boolean isSelling() { return type == SELL; }

    public String where() { return x + ", " + y + ", " + z; }
}
