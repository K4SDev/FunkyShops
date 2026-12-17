package com.k4sdev.funkyshops;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.block.Block;

/**
 * CraftBukkit 1060 calls the explosion event but then ignores the plugin's changes to its block list,
 * so a shop removed from the list is destroyed anyway. Project Poseidon fixed this. This class checks
 * which kind of server we're on, and can break the remaining blocks itself when the explosion has to be cancelled.
 */
public final class Explosions {
    private Explosions() {}

    private static Boolean usesList;

    /** True on Project Poseidon, which applies plugin changes to the explosion's block list.
     *  Everywhere else (CraftBukkit 1060 and unknown forks) we don't rely on it. */
    public static boolean serverUsesEventList() {
        if (usesList == null) {
            boolean poseidon;
            try { Class.forName("com.legacyminecraft.poseidon.PoseidonConfig", false, Bukkit.getServer().getClass().getClassLoader()); poseidon = true; }
            catch (Throwable t) { poseidon = false; }
            usesList = poseidon;
        }
        return usesList;
    }

    /** Breaks blocks the way an explosion would, dropping items with the explosion's yield. */
    public static void breakBlocks(List<Block> blocks, float yield) {
        Method drop = null; Field byId = null; Method handle = null;
        try {
            Class<?> nmsBlock = Class.forName("net.minecraft.server.Block", true, Bukkit.getServer().getClass().getClassLoader());
            byId = nmsBlock.getField("byId");
            Class<?> nmsWorld = Class.forName("net.minecraft.server.World", true, Bukkit.getServer().getClass().getClassLoader());
            drop = nmsBlock.getMethod("dropNaturally", nmsWorld, int.class, int.class, int.class, int.class, float.class);
        } catch (Throwable t) { drop = null; }
        for (Block b : blocks) {
            int id = b.getTypeId();
            if (id == 0) continue;
            if (id == 46) continue;   /* leave TNT blocks: we can't chain-light them without the server's own code */
            try {
                if (drop != null) {
                    if (handle == null) handle = b.getWorld().getClass().getMethod("getHandle");
                    Object world = handle.invoke(b.getWorld());
                    Object block = ((Object[]) byId.get(null))[id];
                    if (block != null) drop.invoke(block, world, b.getX(), b.getY(), b.getZ(), (int) b.getData(), yield);
                }
            } catch (Throwable t) { /* no drops on unknown servers, the block still breaks */ }
            b.setTypeId(0);
        }
    }
}
