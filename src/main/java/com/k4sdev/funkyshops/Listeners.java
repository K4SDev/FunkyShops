package com.k4sdev.funkyshops;

import org.bukkit.ChatColor;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockListener;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityListener;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerListener;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.WorldListener;

/** All event handling, in the old (CB1060) listener style. */
public class Listeners {
    private final FunkyShops plugin;
    private final ShopManager shops;

    public final PlayerListener player = new PlayerListener() {
        @Override public void onPlayerJoin(PlayerJoinEvent e) {
            final Player p = e.getPlayer();
            plugin.economy.ensureAccount(p.getName());
            plugin.getServer().getScheduler().scheduleSyncDelayedTask(plugin, new Runnable() {
                public void run() { plugin.loginSummary(p); }
            }, 40L);
        }

        @Override public void onPlayerQuit(PlayerQuitEvent e) { plugin.history.seen(e.getPlayer().getName()); }

        @Override public void onPlayerInteract(PlayerInteractEvent e) {
            Block b = e.getClickedBlock();
            if (b == null) return;
            Shop s = shops.byBlock(b);
            if (s == null) return;
            Player p = e.getPlayer();
            if (e.getAction() == Action.LEFT_CLICK_BLOCK) { shops.info(p, s); return; }
            if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
            boolean isChest = b.getTypeId() == ShopManager.CHEST;
            boolean owner = !s.admin && p.getName().equalsIgnoreCase(s.owner);
            if (isChest && (owner || (s.admin && p.hasPermission("funkyshops.admin")))) {
                return;   /* owner restocks: the chest opens normally (unless another plugin says no) */
            }
            e.setCancelled(true);       /* never let others open the chest */
            if (owner) { shops.info(p, s); return; }
            shops.trade(p, s);
        }

        @Override public void onPlayerPickupItem(PlayerPickupItemEvent e) {
            if (shops.isDisplay(e.getItem())) e.setCancelled(true);
        }

        @Override public void onPlayerBucketEmpty(PlayerBucketEmptyEvent e) {
            Block target = e.getBlockClicked().getRelative(e.getBlockFace());
            if (shops.byDisplaySpot(target) != null || shops.byBlock(target) != null) e.setCancelled(true);
        }
    };

    public final BlockListener block = new BlockListener() {
        @Override public void onBlockBreak(BlockBreakEvent e) {
            if (shops.byBlock(e.getBlock()) != null) {
                e.setCancelled(true);
                ShopManager.msg(e.getPlayer(), ChatColor.RED + "Shops can't be broken. The owner can use /shop remove.");
            }
        }

        @Override public void onBlockPlace(BlockPlaceEvent e) {
            Block b = e.getBlock();
            if (shops.byDisplaySpot(b) != null) {
                e.setCancelled(true);
                ShopManager.msg(e.getPlayer(), ChatColor.RED + "You can't place blocks on a shop's display item.");
                return;
            }
            if (b.getTypeId() == ShopManager.CHEST) {
                /* a chest next to a shop would join it into a double chest and open up the shop's stock */
                Block other = ShopManager.otherHalf(b);
                Shop s = other == null ? null : shops.byChest(other);
                if (s != null && (s.admin || !e.getPlayer().getName().equalsIgnoreCase(s.owner))) {
                    e.setCancelled(true);
                    ShopManager.msg(e.getPlayer(), ChatColor.RED + "You can't place a chest next to someone else's shop.");
                } else if (s != null && b.getRelative(BlockFace.UP).getTypeId() != 0) {
                    e.setCancelled(true);   /* the display item will float above both halves */
                    ShopManager.msg(e.getPlayer(), ChatColor.RED + "Clear the space above first: the display item floats over the whole double chest.");
                }
            }
        }

        @Override public void onSignChange(SignChangeEvent e) {
            final Shop s = shops.bySign(e.getBlock());
            if (s == null) return;
            e.setCancelled(true);
            /* the editing client already shows its own text: send the real text back to everyone */
            final org.bukkit.World w = e.getBlock().getWorld();
            plugin.getServer().getScheduler().scheduleSyncDelayedTask(plugin, new Runnable() {
                public void run() { shops.placeSign(s, w); }
            }, 2L);
        }

        @Override public void onBlockBurn(BlockBurnEvent e) { if (shops.byBlock(e.getBlock()) != null) e.setCancelled(true); }

        @Override public void onBlockIgnite(BlockIgniteEvent e) {
            Block b = e.getBlock();
            if (shops.byDisplaySpot(b) != null || shops.byBlock(b) != null) e.setCancelled(true);
        }

        @Override public void onBlockFromTo(BlockFromToEvent e) {
            Block to = e.getToBlock();
            if (shops.byDisplaySpot(to) != null || shops.byBlock(to) != null) e.setCancelled(true);
        }

        @Override public void onBlockForm(BlockFormEvent e) {   /* snow and ice */
            if (shops.byDisplaySpot(e.getBlock()) != null) e.setCancelled(true);
        }

        @Override public void onBlockPhysics(BlockPhysicsEvent e) {   /* keep the sign on the chest */
            Block b = e.getBlock();
            if (b.getTypeId() == ShopManager.WALL_SIGN && shops.bySign(b) != null) e.setCancelled(true);
        }

        @Override public void onBlockPistonExtend(BlockPistonExtendEvent e) {
            BlockFace d = e.getDirection();
            Block head = e.getBlock().getRelative(d);
            if (touchesShop(head)) { e.setCancelled(true); return; }
            for (Block b : e.getBlocks()) {
                if (touchesShop(b) || touchesShop(b.getRelative(d))) { e.setCancelled(true); return; }
            }
        }

        @Override public void onBlockPistonRetract(BlockPistonRetractEvent e) {
            if (!e.isSticky()) return;
            BlockFace d = e.getDirection();
            if (touchesShop(e.getBlock().getRelative(d, 2)) || touchesShop(e.getBlock().getRelative(d))) e.setCancelled(true);
        }
    };

    private boolean touchesShop(Block b) {
        return shops.byBlock(b) != null || shops.byDisplaySpot(b) != null;
    }

    public final EntityListener entity = new EntityListener() {
        @Override public void onEntityExplode(EntityExplodeEvent e) {
            if (e.isCancelled()) return;
            boolean hitsShop = false;
            java.util.Iterator<Block> it = e.blockList().iterator();
            while (it.hasNext()) if (shops.byBlock(it.next()) != null) { it.remove(); hitsShop = true; }
            if (!hitsShop || Explosions.serverUsesEventList()) return;
            /* CraftBukkit 1060 ignores changes to the block list, so the shop would be destroyed anyway:
               cancel the explosion and break the other blocks ourselves, with their normal drops */
            e.setCancelled(true);
            Explosions.breakBlocks(e.blockList(), e.getYield());
        }

        @Override public void onEntityDamage(EntityDamageEvent e) {
            if (e.getEntity() instanceof Item && shops.isDisplay(e.getEntity())) e.setCancelled(true);
        }
    };

    public final WorldListener world = new WorldListener() {
        @Override public void onChunkUnload(ChunkUnloadEvent e) {
            if (!e.isCancelled()) shops.chunkUnload(e.getChunk());
        }

        @Override public void onChunkLoad(ChunkLoadEvent e) { shops.cleanChunk(e.getChunk()); }
    };

    public Listeners(FunkyShops plugin) {
        this.plugin = plugin;
        this.shops = plugin.shops;
    }
}
