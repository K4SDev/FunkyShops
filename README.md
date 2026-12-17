# FunkyShops

Chest shops with a built-in coin economy for **Minecraft Beta 1.7.3**.
Works on **CraftBukkit 1060**, **Project Poseidon** and other CB1060-based servers.

- Shops are made with a command while looking at a chest. The plugin puts a **coloured sign** on the chest showing what's sold, the amount, the price and the owner.
- The item for sale **floats above the chest**. It can't be picked up, nothing can be placed on it, and it comes back if it's ever removed. Light **smoke puffs** around it draw attention.
- Works with chest-protection plugins (LWC, Lockette, region plugins): you can only turn a chest into a shop if you're allowed to open it.
- Shops **can't be broken** by anyone, not by players, explosions, fire, water, lava or pistons. Only `/shop remove` takes a shop down.
- **Sell shops** (players buy from you), **buy shops** (players sell to you) and **admin shops** with unlimited stock.
- **Sales history**: owners get a message for every sale, `/shop sales` lists past trades, and logging in shows what sold while you were away.
- **Restock warnings** when a shop sells out, its chest is full, or you can't afford to keep buying, both live and at login.
- Built-in **coins**: `/money`, `/pay`, `/baltop` (with pages and your own rank), plus `/eco` for admins. No other plugin needed.

## Making a shop
1. Place a chest and leave the space above it empty.
2. Hold the item you want to trade and look at the chest.
3. Run one of:
   - `/shop create sell <price> [amount]`: players buy from you. Put the stock in the chest.
   - `/shop create buy <price> [amount]`: players sell to you. Items go into the chest and payment comes from your balance.

If you leave out the amount, the size of the stack you're holding is used. Prices can have decimals, like `2.5`.

Players **right-click** the chest or sign to buy or sell, and **left-click** for info. As the owner, right-clicking your own chest opens it to restock.

## Commands

| Command | What it does |
|---|---|
| `/shop create <sell\|buy> <price> [amount] [admin]` | Make a shop on the chest you're looking at |
| `/shop set <price> [amount]` | Change your shop's price and amount |
| `/shop remove` | Remove your shop (the chest and its items stay) |
| `/shop info` | Details and stock of a shop |
| `/shop list` | All your shops, marking any that are sold out or stuck |
| `/shop sales [page]` | Your shops' sales history |
| `/money [player]` (or `/balance`, `/bal`) | Coin balance |
| `/pay <player> <amount>` | Give coins to another player |
| `/baltop [page]` | Richest players, and your own rank |
| `/eco <give\|take\|set> <player> <amount>` | Change balances (admins) |

## Permissions

| Permission | Default | Allows |
|---|---|---|
| `funkyshops.create` | everyone | Making your own shops |
| `funkyshops.admin` | ops | Admin shops, and managing or removing any shop |
| `funkyshops.eco` | ops | `/eco` |

## Config (`plugins/FunkyShops/config.yml`)
```yaml
currency:
  singular: coin
  plural: coins
starting-balance: 100        # coins a new player starts with
display:
  smoke: true                # smoke puffs around display items
  smoke-interval-seconds: 3
max-shops-per-player: 0      # 0 = no limit
log-transactions: true       # every trade is written to transactions.log
```

Shops are saved in `shops.yml`, balances in `balances.yml` and sales history in `sales.yml` (the last 100 trades per owner).

## Notes
- Tools and armour are only traded unused (full durability).
- Beta 1.7.3 only supports smoke particles; sparkles and other effects were added in later Minecraft versions.
- Explosions next to a shop still break the blocks around it as normal; only the shop's chest and sign are spared. (CraftBukkit 1060 has a bug where it ignores plugins protecting blocks from explosions; FunkyShops works around it there.)
- Shop signs can't be rewritten, not even by hacked clients. Falling sand or gravel landing on a shop is knocked off, and items thrown onto a shop slide off, so nobody can fake a display item.
- Display items are never saved into the world, so they can't be duplicated or picked up after a restart or chunk reload.

## Building
Copy your CraftBukkit 1060 (or Poseidon) server jar to `lib/craftbukkit.jar`, then run `./build.sh`. Needs JDK 8 or newer.
