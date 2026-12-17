package com.k4sdev.funkyshops;

import org.bukkit.Material;

/** Readable names for Beta 1.7.3 items, including the ones that differ by data value. */
public final class ItemNames {
    private ItemNames() {}

    private static final String[] COLORS = { "White", "Orange", "Magenta", "Light Blue", "Yellow", "Lime", "Pink", "Gray",
        "Light Gray", "Cyan", "Purple", "Blue", "Brown", "Green", "Red", "Black" };
    /* dye data 0-15 */
    private static final String[] DYES = { "Ink Sac", "Rose Red", "Cactus Green", "Cocoa Beans", "Lapis Lazuli", "Purple Dye",
        "Cyan Dye", "Light Gray Dye", "Gray Dye", "Pink Dye", "Lime Dye", "Yellow Dye", "Light Blue Dye", "Magenta Dye",
        "Orange Dye", "Bone Meal" };

    public static String name(int id, int data) {
        switch (id) {
            case 35: return COLORS[data & 15] + " Wool";
            case 351: return DYES[data & 15];
            case 17: return data == 1 ? "Spruce Log" : data == 2 ? "Birch Log" : "Oak Log";
            case 6: return data == 1 ? "Spruce Sapling" : data == 2 ? "Birch Sapling" : "Oak Sapling";
            case 18: return data == 1 ? "Spruce Leaves" : data == 2 ? "Birch Leaves" : "Oak Leaves";
            case 44: case 43: {
                String[] s = { "Stone", "Sandstone", "Wooden", "Cobblestone" };
                return (data >= 0 && data < 4 ? s[data] : "Stone") + (id == 43 ? " Double Slab" : " Slab");
            }
            case 263: return data == 1 ? "Charcoal" : "Coal";
            case 31: return data == 2 ? "Fern" : data == 0 ? "Dead Shrub" : "Tall Grass";
            case 29: return "Sticky Piston";
            case 33: return "Piston";
            case 48: return "Moss Stone";
            case 76: return "Redstone Torch";
            case 299: return "Leather Tunic";
            case 302: return "Chain Helmet";
            case 303: return "Chain Chestplate";
            case 304: return "Chain Leggings";
            case 305: return "Chain Boots";
            case 342: return "Chest Minecart";
            case 343: return "Furnace Minecart";
            case 2256: return "Record 13";
            case 2257: return "Record Cat";
        }
        Material m = Material.getMaterial(id);
        if (m == null) return "Item " + id;
        StringBuilder b = new StringBuilder();
        for (String w : m.name().toLowerCase().split("_")) {
            if (w.length() == 0) continue;
            if (b.length() > 0) b.append(' ');
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return b.toString();
    }

    private static final String[][] SHORT = {
        { "Double Slab", "Dbl Slab" }, { "Light Gray", "Lt Gray" }, { "Light Blue", "Lt Blue" }, { "Diamond", "Dia." },
        { "Cobblestone", "Cobble" }, { "Minecart", "Cart" }, { "Chestplate", "Chestpl." }, { "Leggings", "Legs" },
        { "Sandstone", "Sandst." }, { "Wooden", "Wood" }, { "Golden", "Gold" }, { "Redstone", "Redst." }, { "Mushroom", "Mushr." },
    };

    /** Fits a name on a sign line: abbreviates common long words first, then cuts as a last resort. */
    public static String shortName(String name, int max) {
        for (String[] r : SHORT) {
            if (name.length() <= max) return name;
            name = name.replace(r[0], r[1]);
        }
        return name.length() <= max ? name : name.substring(0, max);
    }
}
