# KitSort

**Your kit, your slots.** KitSort does not sort by item name. You decide where every item goes, and KitSort puts it there every time you get a new kit.

Perfect for PvP servers and practice arenas: grab a kit and it is instantly arranged the way you like it.

![Before and after](https://raw.githubusercontent.com/johanio/KitSort/main/upload/screenshot-2-after.png)

## How it works

1. Sort your inventory by hand once, exactly the way you like it.
2. Press **U** (or type `/kitsort`), enter a name like *Sword PvP* and click **Save current inventory**.
3. Next time you get a kit, KitSort sorts it for you, automatically or with one key press.

## Features

- **Layouts from your inventory:** no complicated editor, just save what you already have.
- **Matches by item kind:** your sword slot takes any sword (wood to netherite), the same goes for axes, pickaxes, shovels, hoes, spears and armor pieces. Any full building block fits your "blocks" slot. Potions match by effect (splash and normal are separate). Golden and enchanted golden apples count as one kind. If the exact item is there, it wins.
- **Several layouts:** save one per kit (Sword, Axe, Mace, UHC ...). KitSort picks the layout that fits your current inventory best.
- **Auto sort:** when a kit arrives (4 or more new items within one second), KitSort sorts by itself. It never reacts to items you pick up from the ground, never while a chest or menu is open, and never on a dimension change. It can be turned off.
- **Smart extras:** an item that is not in the chosen layout goes to the slot it has in most of your other layouts (e.g. golden apples from your Mace layout). Other items go into free hotbar slots instead of disappearing in your inventory.
- **Hotbar, inventory and offhand.** Armor is left alone.
- **Client-side only:** works on any server, no server mod needed.

## Controls

| Action | Default |
|---|---|
| Sort now | **Z** on QWERTZ keyboards (the key next to T), **Y** on QWERTY |
| Open the layouts menu | **U** |
| Buttons | **Sort** and **Layouts** above your inventory |

Keys can be changed in *Options → Controls → KitSort*.

## Commands

- `/kitsort` opens the layouts menu
- `/kitsort sort [layout]` sorts now (optionally with a specific layout)
- `/kitsort save <name>` saves your current inventory as a layout
- `/kitsort delete <name>` deletes a layout
- `/kitsort list` lists your layouts
- `/kitsort auto on|off` turns auto sort on or off

## Please note

KitSort moves items with fast slot swaps, like pressing the number keys over slots very quickly. **Some servers do not allow mods that move items automatically. Check the rules of your server before using it.**

## Requirements

- Minecraft 1.21.11, 26.2 or 26.3 (download the file for your version)
- Fabric Loader
- [Fabric API](https://modrinth.com/mod/fabric-api)

Layouts are stored in `config/kitsort.json`.
