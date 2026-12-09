package com.johan.kitsort.gametest;

import com.johan.kitsort.KitSort;
import com.johan.kitsort.KitSortScreen;
import com.johan.kitsort.Layouts;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

import java.util.Map;
import java.util.TreeMap;

/** A real client on a dedicated server: save a layout, get a kit, check auto sort, pickups, the sort key and the menus. */
public class KitSortClientTest implements FabricClientGameTest {
    private static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().get(0);
    }

    private static Map<Integer, String> snapshot(Inventory inv) {
        Map<Integer, String> m = new TreeMap<>();
        for (int i = 0; i < 41; i++) {
            if (i > 35 && i != 40) continue;
            ItemStack st = inv.getItem(i);
            if (st.isEmpty()) continue;
            String id = BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
            var pc = st.get(net.minecraft.core.component.DataComponents.POTION_CONTENTS);
            if (pc != null && pc.potion().isPresent()) id += "#" + pc.potion().get().unwrapKey().orElseThrow().identifier().getPath();
            m.put(i, id);
        }
        return m;
    }

    private static void check(boolean ok, String what) {
        System.out.println("KITSORT-TEST " + (ok ? "OK   " : "FAIL ") + what);
        if (!ok) throw new AssertionError(what);
    }

    private static final Map<Integer, String> EXPECTED = Map.of(
            0, "netherite_sword", 1, "netherite_axe", 2, "enchanted_golden_apple", 3, "oak_planks",
            4, "splash_potion#healing", 5, "splash_potion#strength", 8, "ender_pearl", 20, "water_bucket", 40, "totem_of_undying");

    private static boolean sorted(Map<Integer, String> inv) {
        for (var e : EXPECTED.entrySet()) if (!e.getValue().equals(inv.get(e.getKey()))) return false;
        return true;
    }

    private static void giveKit(MinecraftServer s) {
        ServerPlayer p = player(s);
        Inventory inv = p.getInventory();
        inv.clearContent();
        inv.setItem(0, new ItemStack(Items.ENDER_PEARL, 16));
        inv.setItem(1, new ItemStack(Items.OAK_PLANKS, 64));
        inv.setItem(2, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRENGTH));
        inv.setItem(3, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.HEALING));
        inv.setItem(4, new ItemStack(Items.NETHERITE_SWORD));
        inv.setItem(5, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 4));
        inv.setItem(6, new ItemStack(Items.TOTEM_OF_UNDYING));
        inv.setItem(7, new ItemStack(Items.NETHERITE_AXE));
        inv.setItem(8, new ItemStack(Items.WATER_BUCKET));
        inv.setItem(10, new ItemStack(Items.STICK));
    }

    private static Layouts.Layout layout(String name, Object... slotAndItem) {
        Layouts.Layout l = new Layouts.Layout();
        l.name = name;
        for (int i = 0; i < slotAndItem.length; i += 2) {
            Layouts.Entry e = new Layouts.Entry();
            e.slot = (Integer) slotAndItem[i];
            ItemStack st = new ItemStack((net.minecraft.world.item.Item) slotAndItem[i + 1]);
            e.item = com.johan.kitsort.ItemKinds.itemId(st);
            e.kind = com.johan.kitsort.ItemKinds.kind(st);
            l.entries.add(e);
        }
        return l;
    }

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.runOnClient(mc -> { Layouts.data().layouts.clear(); Layouts.data().autoSort = true; });
        try (TestDedicatedServerContext server = ctx.worldBuilder().createServer()) {
            try (TestDedicatedServerConnection conn = server.connect()) {
                ctx.waitTicks(60);
                System.out.println("KITSORT-TEST sort key shows as: " + ctx.computeOnClient(mc -> KitSort.sortKey.getTranslatedKeyMessage().getString())
                        + ", menu key: " + ctx.computeOnClient(mc -> KitSort.menuKey.getTranslatedKeyMessage().getString()));
                server.runCommand("gamerule keepInventory true");

                // 1. my favourite layout, saved from the inventory
                server.runOnServer(s -> {
                    Inventory inv = player(s).getInventory();
                    inv.clearContent();
                    inv.setItem(0, new ItemStack(Items.DIAMOND_SWORD));
                    inv.setItem(1, new ItemStack(Items.DIAMOND_AXE));
                    inv.setItem(2, new ItemStack(Items.GOLDEN_APPLE, 8));
                    inv.setItem(3, new ItemStack(Items.COBBLESTONE, 64));
                    inv.setItem(4, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.HEALING));
                    inv.setItem(5, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRENGTH));
                    inv.setItem(8, new ItemStack(Items.ENDER_PEARL, 16));
                    inv.setItem(20, new ItemStack(Items.WATER_BUCKET));
                    inv.setItem(40, new ItemStack(Items.TOTEM_OF_UNDYING));
                });
                ctx.waitTicks(10);
                ctx.runOnClient(mc -> Layouts.saveFrom(mc.player.getInventory(), "Sword PvP"));
                // a second layout that must not win
                ctx.runOnClient(mc -> {
                    Layouts.Layout l = new Layouts.Layout();
                    l.name = "Bow";
                    Layouts.Entry e = new Layouts.Entry();
                    e.slot = 0; e.item = "minecraft:bow"; e.kind = "minecraft:bow";
                    l.entries.add(e);
                    Layouts.data().layouts.add(l);
                });
                ctx.waitTicks(30);

                // 2. a kit arrives in another order -> auto sort
                server.runOnServer(KitSortClientTest::giveKit);
                ctx.waitTicks(40);
                Map<Integer, String> client = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                Map<Integer, String> srv = server.computeOnServer(s -> snapshot(player(s).getInventory()));
                System.out.println("KITSORT-TEST client after kit: " + client);
                check(sorted(client), "auto sort after kit (client)");
                check(client.equals(srv), "server has the same inventory as the client");
                check("stick".equals(client.get(6)), "foreign stick from above went into a free hotbar slot");

                // 2b. foreign items: pushed out of the hotbar/offhand first, the ones already in a free hotbar slot stay
                server.runOnServer(s -> {
                    Inventory inv = player(s).getInventory();
                    inv.clearContent();
                    inv.setItem(0, new ItemStack(Items.FLINT_AND_STEEL));   // kit needs slot 0 -> pushed out
                    inv.setItem(6, new ItemStack(Items.FISHING_ROD));       // free hotbar slot -> stays
                    inv.setItem(40, new ItemStack(Items.SHIELD));           // kit needs the offhand -> pushed out
                    inv.setItem(10, new ItemStack(Items.STICK));            // above: no room left -> stays
                    inv.setItem(12, new ItemStack(Items.BREAD, 5));         // above: no room left -> stays
                    inv.setItem(9, new ItemStack(Items.NETHERITE_SWORD));
                    inv.setItem(13, new ItemStack(Items.NETHERITE_AXE));
                    inv.setItem(14, new ItemStack(Items.GOLDEN_APPLE, 6));
                    inv.setItem(15, new ItemStack(Items.STONE, 64));
                    inv.setItem(16, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.HEALING));
                    inv.setItem(17, PotionContents.createItemStack(Items.SPLASH_POTION, Potions.STRENGTH));
                    inv.setItem(1, new ItemStack(Items.WATER_BUCKET));
                    inv.setItem(18, new ItemStack(Items.TOTEM_OF_UNDYING)); // no pearls: layout slot 8 is free
                });
                ctx.waitTicks(40);
                Map<Integer, String> foreign = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                System.out.println("KITSORT-TEST foreign items: " + foreign);
                check("netherite_sword".equals(foreign.get(0)) && "totem_of_undying".equals(foreign.get(40)) && "water_bucket".equals(foreign.get(20)), "kit sorted (foreign test)");
                check("fishing_rod".equals(foreign.get(6)), "foreign item in a free hotbar slot stays");
                check("flint_and_steel".equals(foreign.get(7)) && "shield".equals(foreign.get(8)), "pushed-out items go to free hotbar slots (no-layout slot first, then the unused pearl slot)");
                check(foreign.containsValue("stick") && foreign.containsValue("bread"), "items from above stay when the hotbar is full");
                check(foreign.equals(server.computeOnServer(s -> snapshot(player(s).getInventory()))), "server agrees (foreign test)");
                ctx.takeScreenshot("kitsort-01-after-kit");

                // 3. picking up items from the ground never sorts
                server.runOnServer(s -> player(s).getInventory().clearContent());
                ctx.waitTicks(30);
                server.runOnServer(s -> {
                    ServerPlayer p = player(s);
                    for (var it : new net.minecraft.world.item.Item[]{Items.ENDER_PEARL, Items.COBBLESTONE, Items.GOLDEN_APPLE,
                            Items.DIAMOND_AXE, Items.TOTEM_OF_UNDYING, Items.DIAMOND_SWORD}) {
                        ItemEntity e = new ItemEntity(p.level(), p.getX(), p.getY() + 0.5, p.getZ(), new ItemStack(it, it == Items.DIAMOND_SWORD || it == Items.DIAMOND_AXE || it == Items.TOTEM_OF_UNDYING ? 1 : 8));
                        e.setNoPickUpDelay();
                        p.level().addFreshEntity(e);
                    }
                });
                ctx.waitTicks(20);
                Map<Integer, String> picked = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                ctx.waitTicks(40);
                Map<Integer, String> later = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                System.out.println("KITSORT-TEST after pickups: " + later);
                check(picked.size() == 6, "all 6 items picked up");
                check(!("diamond_sword".equals(picked.get(0)) && "diamond_axe".equals(picked.get(1))), "pickup order differs from the layout (test is meaningful)");
                check(picked.equals(later), "pickups did not start the auto sort");

                // 4. the sort key sorts by hand
                ctx.getInput().pressKey(KitSort.sortKey);
                ctx.waitTicks(10);
                Map<Integer, String> keyed = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                System.out.println("KITSORT-TEST after sort key: " + keyed);
                check("diamond_sword".equals(keyed.get(0)) && "diamond_axe".equals(keyed.get(1)) && "golden_apple".equals(keyed.get(2))
                        && "cobblestone".equals(keyed.get(3)) && "ender_pearl".equals(keyed.get(8)) && "totem_of_undying".equals(keyed.get(40)), "sort key");
                check(keyed.equals(server.computeOnServer(s -> snapshot(player(s).getInventory()))), "server agrees after sort key");

                // 5. auto off: a kit stays as it is
                ctx.runOnClient(mc -> Layouts.data().autoSort = false);
                server.runOnServer(KitSortClientTest::giveKit);
                ctx.waitTicks(40);
                check(!sorted(ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()))), "auto off: no sorting");
                ctx.runOnClient(mc -> Layouts.data().autoSort = true);

                // 6. refill: the kit comes again almost in my order, only 2 slots swapped, the rest refilled
                ctx.getInput().pressKey(KitSort.sortKey); // the same kit again changes nothing, so sort by hand
                ctx.waitTicks(30);
                check(sorted(ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()))), "sorted by key");
                server.runOnServer(s -> {
                    Inventory inv = player(s).getInventory();
                    inv.getItem(0).setDamageValue(500);
                    inv.setItem(8, new ItemStack(Items.ENDER_PEARL, 3));
                    inv.setItem(2, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1));
                });
                ctx.waitTicks(40);
                server.runOnServer(s -> {
                    Inventory inv = player(s).getInventory();
                    inv.setItem(0, new ItemStack(Items.NETHERITE_SWORD));
                    inv.setItem(8, new ItemStack(Items.ENDER_PEARL, 16));
                    inv.setItem(2, new ItemStack(Items.OAK_PLANKS, 64));
                    inv.setItem(3, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 4));
                });
                ctx.waitTicks(40);
                check(sorted(ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()))), "auto sort after a refill with 2 swapped slots");

                // a dimension change (inventory sent again) must not sort: put two items out of place by hand first
                ctx.runOnClient(mc -> com.johan.kitsort.Sorter.execute(mc, new com.johan.kitsort.Sorter.Plan(Layouts.find("Sword PvP"), new java.util.LinkedHashMap<>(Map.of(0, 1)), 1)));
                ctx.waitTicks(30);
                Map<Integer, String> before = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                server.runCommand("execute as @a in minecraft:the_nether run tp @s 0 120 0");
                ctx.waitTicks(60);
                check(before.equals(ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()))), "dimension change does not sort");

                // 8. UHC kit sorted like "Axe", but the golden apples (not in Axe) go where most other layouts have them (slot 7)
                ctx.runOnClient(mc -> {
                    Layouts.data().layouts.add(layout("Axe", 0, Items.DIAMOND_AXE, 1, Items.DIAMOND_SWORD, 2, Items.CROSSBOW,
                            3, Items.WATER_BUCKET, 4, Items.COBBLESTONE, 40, Items.SHIELD));
                    Layouts.data().layouts.add(layout("Mace", 0, Items.MACE, 1, Items.WIND_CHARGE, 2, Items.DIAMOND_SWORD, 34, Items.GOLDEN_APPLE, 7, Items.GOLDEN_APPLE));
                    Layouts.data().layouts.add(layout("Crystal", 0, Items.DIAMOND_SWORD, 1, Items.END_CRYSTAL, 2, Items.OBSIDIAN, 34, Items.GOLDEN_APPLE, 7, Items.GOLDEN_APPLE));
                });
                server.runOnServer(s -> {
                    Inventory inv = player(s).getInventory();
                    inv.clearContent();
                    inv.setItem(7, new ItemStack(Items.FISHING_ROD)); // foreign without a wished slot, lies on the apples' slot
                    inv.setItem(9, new ItemStack(Items.NETHERITE_AXE));
                    inv.setItem(10, new ItemStack(Items.NETHERITE_SWORD));
                    inv.setItem(11, new ItemStack(Items.CROSSBOW));
                    inv.setItem(12, new ItemStack(Items.WATER_BUCKET));
                    inv.setItem(13, new ItemStack(Items.OAK_PLANKS, 64));
                    inv.setItem(14, new ItemStack(Items.SHIELD));
                    inv.setItem(15, new ItemStack(Items.GOLDEN_APPLE, 12));
                });
                ctx.waitTicks(40);
                Map<Integer, String> uhc = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                System.out.println("KITSORT-TEST UHC kit: " + uhc);
                check("netherite_axe".equals(uhc.get(0)) && "netherite_sword".equals(uhc.get(1)) && "crossbow".equals(uhc.get(2))
                        && "water_bucket".equals(uhc.get(3)) && "oak_planks".equals(uhc.get(4)) && "shield".equals(uhc.get(40)), "UHC kit sorted like Axe");
                check("golden_apple".equals(uhc.get(7)), "golden apples on slot 7 like in Mace and Crystal");
                check("fishing_rod".equals(uhc.get(5)), "fishing rod made room and went to a free hotbar slot");
                check(uhc.equals(server.computeOnServer(s -> snapshot(player(s).getInventory()))), "server agrees (UHC)");

                // 8b. two stacks of apples: hotbar slot 7 and the slot above it (34), like in Mace
                server.runOnServer(s -> {
                    Inventory inv = player(s).getInventory();
                    inv.clearContent();
                    inv.setItem(9, new ItemStack(Items.NETHERITE_AXE));
                    inv.setItem(10, new ItemStack(Items.NETHERITE_SWORD));
                    inv.setItem(11, new ItemStack(Items.CROSSBOW));
                    inv.setItem(12, new ItemStack(Items.WATER_BUCKET));
                    inv.setItem(13, new ItemStack(Items.OAK_PLANKS, 64));
                    inv.setItem(14, new ItemStack(Items.SHIELD));
                    inv.setItem(15, new ItemStack(Items.GOLDEN_APPLE, 12));
                    inv.setItem(16, new ItemStack(Items.GOLDEN_APPLE, 12));
                });
                ctx.waitTicks(40);
                Map<Integer, String> two = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                System.out.println("KITSORT-TEST UHC kit, two apple stacks: " + two);
                check("golden_apple".equals(two.get(7)) && "golden_apple".equals(two.get(34)), "two apple stacks on 7 and 34");


                server.runCommand("effect give @a minecraft:resistance 600 255 true");
                server.runCommand("execute as @a in minecraft:overworld run tp @s 0 100 0");
                ctx.waitTicks(40);

                // 9. stacks of one kind stay together: 2 of 3 wind charges -> hotbar and the slot above it;
                //    a full hotbar: the second bread in the hotbar makes room for the flint, breads lie next to each other
                ctx.runOnClient(mc -> Layouts.data().layouts.add(layout("Wind", 0, Items.MACE, 1, Items.WIND_CHARGE, 2, Items.DIAMOND_SWORD,
                        10, Items.WIND_CHARGE, 28, Items.WIND_CHARGE)));
                server.runOnServer(s -> {
                    Inventory inv = player(s).getInventory();
                    inv.clearContent();
                    inv.setItem(0, new ItemStack(Items.BREAD, 5));
                    inv.setItem(3, new ItemStack(Items.BREAD, 5));
                    inv.setItem(4, new ItemStack(Items.BREAD, 5));
                    inv.setItem(5, new ItemStack(Items.FISHING_ROD));
                    inv.setItem(6, new ItemStack(Items.SHEARS));
                    inv.setItem(7, new ItemStack(Items.COMPASS));
                    inv.setItem(8, new ItemStack(Items.CLOCK));
                    inv.setItem(9, new ItemStack(Items.MACE));
                    inv.setItem(12, new ItemStack(Items.DIAMOND_SWORD));
                    inv.setItem(15, new ItemStack(Items.WIND_CHARGE, 16));
                    inv.setItem(20, new ItemStack(Items.WIND_CHARGE, 16));
                    inv.setItem(25, new ItemStack(Items.FLINT_AND_STEEL));
                    inv.setItem(33, new ItemStack(Items.BREAD, 5));
                });
                ctx.waitTicks(40);
                Map<Integer, String> wind = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                System.out.println("KITSORT-TEST together: " + wind);
                check("mace".equals(wind.get(0)) && "diamond_sword".equals(wind.get(2)), "Wind kit sorted");
                check("wind_charge".equals(wind.get(1)) && "wind_charge".equals(wind.get(28)) && !wind.containsKey(10), "2 of 3 wind charges: hotbar and the closest wind charge slot");
                check("flint_and_steel".equals(wind.get(4)), "second bread in the hotbar made room for the flint");
                check("bread".equals(wind.get(3)) && "bread".equals(wind.get(29)) && "bread".equals(wind.get(30)) && "bread".equals(wind.get(31)), "breads lie together");
                check(wind.equals(server.computeOnServer(s -> snapshot(player(s).getInventory()))), "server agrees (together)");

                // 9b. a fourth wind charge stack (surplus) goes next to the others
                server.runOnServer(s -> {
                    Inventory inv = player(s).getInventory();
                    inv.clearContent();
                    inv.setItem(9, new ItemStack(Items.MACE));
                    inv.setItem(12, new ItemStack(Items.DIAMOND_SWORD));
                    inv.setItem(15, new ItemStack(Items.WIND_CHARGE, 16));
                    inv.setItem(20, new ItemStack(Items.WIND_CHARGE, 16));
                    inv.setItem(24, new ItemStack(Items.WIND_CHARGE, 16));
                    inv.setItem(35, new ItemStack(Items.WIND_CHARGE, 16));
                });
                ctx.waitTicks(40);
                Map<Integer, String> four = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                System.out.println("KITSORT-TEST four wind charges: " + four);
                check("wind_charge".equals(four.get(1)) && "wind_charge".equals(four.get(10)) && "wind_charge".equals(four.get(28)), "3 wind charges on their slots");
                int extra = -1;
                for (var e : four.entrySet()) if ("wind_charge".equals(e.getValue()) && e.getKey() != 1 && e.getKey() != 10 && e.getKey() != 28) extra = e.getKey();
                check(extra == 27 || extra == 29 || extra == 19 || extra == 9 || extra == 11, "surplus wind charge next to the others (slot " + extra + ")");

                // 10. no auto sort without a kit: one slot refilled again and again, main hand and offhand swapped (F) again and again
                ctx.runOnClient(mc -> Layouts.data().autoSort = false);
                server.runOnServer(s -> {
                    Inventory inv = player(s).getInventory();
                    inv.clearContent();
                    inv.setItem(0, new ItemStack(Items.COBBLESTONE, 10));
                    inv.setItem(9, new ItemStack(Items.MACE));
                    inv.setItem(12, new ItemStack(Items.DIAMOND_SWORD));
                    inv.setItem(15, new ItemStack(Items.WIND_CHARGE, 16));
                    inv.setItem(40, new ItemStack(Items.SHIELD));
                });
                ctx.waitTicks(30);
                ctx.runOnClient(mc -> Layouts.data().autoSort = true);
                ctx.waitTicks(30);
                Map<Integer, String> calm = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
                for (int i = 0; i < 8; i++) {
                    final int n = i;
                    server.runOnServer(s -> player(s).getInventory().getItem(0).setCount(10 + n)); // a server refilling blocks
                    ctx.waitTicks(2);
                }
                for (int i = 0; i < 6; i++) {
                    server.runOnServer(s -> {
                        Inventory inv = player(s).getInventory();
                        ItemStack a = inv.getItem(0), b = inv.getItem(40);
                        inv.setItem(0, b);
                        inv.setItem(40, a);
                    });
                    ctx.waitTicks(3);
                }
                ctx.waitTicks(40);
                Map<Integer, String> stillCalm = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                System.out.println("KITSORT-TEST before: " + calm + ", after refills and hand swaps: " + stillCalm);
                check("mace".equals(calm.get(9)) && calm.equals(stillCalm), "refilling one slot and swapping hands did not sort");

                // 11. crystal blocks only match themselves, other full blocks are "blocks"
                check(ctx.computeOnClient(mc -> "minecraft:obsidian".equals(com.johan.kitsort.ItemKinds.kind(new ItemStack(Items.OBSIDIAN)))
                        && "minecraft:respawn_anchor".equals(com.johan.kitsort.ItemKinds.kind(new ItemStack(Items.RESPAWN_ANCHOR)))
                        && "minecraft:glowstone".equals(com.johan.kitsort.ItemKinds.kind(new ItemStack(Items.GLOWSTONE)))
                        && "blocks".equals(com.johan.kitsort.ItemKinds.kind(new ItemStack(Items.COBBLESTONE)))), "obsidian, anchor, glowstone are no building blocks");

                // 12. typing Z in the recipe book search does not sort, the key outside the search does
                ctx.runOnClient(mc -> Layouts.data().autoSort = false);
                server.runOnServer(KitSortClientTest::giveKit);
                ctx.waitTicks(20);
                Map<Integer, String> unsorted = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                ctx.runOnClient(mc -> {
                    InventoryScreen inv = new InventoryScreen(mc.player);
                    mc.gui.setScreen(inv);
                    var book = ((com.johan.kitsort.mixin.RecipeBookScreenAccessor) inv).kitsort$recipeBook();
                    if (!book.isVisible()) book.toggleVisibility();
                    ((com.johan.kitsort.mixin.RecipeBookComponentAccessor) book).kitsort$searchBox().setFocused(true);
                });
                ctx.waitTicks(5);
                ctx.getInput().pressKey(KitSort.sortKey);
                ctx.waitTicks(10);
                check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof InventoryScreen), "inventory still open");
                check(unsorted.equals(ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()))), "Z typed in the recipe book search did not sort");
                ctx.runOnClient(mc -> {
                    var book = ((com.johan.kitsort.mixin.RecipeBookScreenAccessor) mc.gui.screen()).kitsort$recipeBook();
                    ((com.johan.kitsort.mixin.RecipeBookComponentAccessor) book).kitsort$searchBox().setFocused(false);
                    if (book.isVisible()) book.toggleVisibility();
                });
                ctx.waitTicks(5);
                ctx.getInput().pressKey(KitSort.sortKey);
                ctx.waitTicks(10);
                check(sorted(ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()))), "Z in the inventory without the search sorts");
                ctx.runOnClient(mc -> { mc.gui.setScreen(null); Layouts.data().autoSort = true; });
                ctx.waitTicks(30);

                // 13. a kit chosen in a server menu: sorted when the menu closes right after the items came,
                //     not when the items came long before (taking things out of a chest)
                for (int round = 0; round < 2; round++) {
                    final boolean quick = round == 0;
                    ctx.runOnClient(mc -> com.johan.kitsort.Sorter.execute(mc, new com.johan.kitsort.Sorter.Plan(Layouts.find("Sword PvP"), new java.util.LinkedHashMap<>(Map.of(0, 1)), 1)));
                    ctx.waitTicks(30);
                    server.runOnServer(s -> player(s).openMenu(new net.minecraft.world.SimpleMenuProvider(
                            (id, inv, pl) -> net.minecraft.world.inventory.ChestMenu.threeRows(id, inv), net.minecraft.network.chat.Component.literal("Kits"))));
                    ctx.waitTicks(10);
                    check(ctx.computeOnClient(mc -> mc.player.containerMenu != mc.player.inventoryMenu), "server menu open");
                    server.runOnServer(KitSortClientTest::giveKit);
                    ctx.waitTicks(quick ? 1 : 40);
                    server.runOnServer(s -> player(s).closeContainer());
                    ctx.waitTicks(40);
                    Map<Integer, String> menuKit = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                    System.out.println("KITSORT-TEST menu kit (" + (quick ? "closed right after" : "closed later") + "): " + menuKit);
                    check(sorted(menuKit) == quick, quick ? "kit from a server menu sorted when the menu closed" : "items long before closing a menu do not sort");
                }

                // 14. anticheat-safe mode: one click every 2 ticks, same result
                ctx.runOnClient(mc -> Layouts.data().safeClicks = true);
                server.runOnServer(s -> player(s).getInventory().clearContent());
                ctx.waitTicks(30);
                server.runOnServer(KitSortClientTest::giveKit);
                ctx.waitTicks(14);
                boolean early = sorted(ctx.computeOnClient(mc -> snapshot(mc.player.getInventory())));
                ctx.waitTicks(100);
                Map<Integer, String> safe = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                System.out.println("KITSORT-TEST safe mode: " + safe);
                check(!early, "safe mode takes its time");
                check(sorted(safe), "safe mode sorted the kit");
                check(safe.equals(server.computeOnServer(s -> snapshot(player(s).getInventory()))), "server agrees (safe mode)");
                ctx.runOnClient(mc -> Layouts.data().safeClicks = false);

                // 7. screenshots for the project page: before / after sorting, layouts menu
                server.runCommand("effect give @a minecraft:resistance 120 255 true");
                server.runCommand("execute as @a in minecraft:overworld run tp @s 0 100 0");
                server.runCommand("time set day");
                server.runCommand("weather clear");
                ctx.runOnClient(mc -> Layouts.data().autoSort = false);
                server.runOnServer(KitSortClientTest::giveKit);
                ctx.waitTicks(160); // toasts gone
                ctx.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
                ctx.waitTicks(10);
                ctx.getInput().setCursorPos(5, 5);
                ctx.waitTicks(5);
                ctx.takeScreenshot("kitsort-02-before");
                ctx.runOnClient(mc -> com.johan.kitsort.Sorter.sort(mc, Layouts.find("Sword PvP")));
                ctx.waitTicks(10);
                ctx.takeScreenshot("kitsort-03-after");
                ctx.runOnClient(mc -> mc.gui.setScreen(new KitSortScreen(null)));
                ctx.waitTicks(10);
                ctx.takeScreenshot("kitsort-04-menu");
                ctx.runOnClient(mc -> { mc.gui.setScreen(null); Layouts.data().autoSort = true; });
                ctx.waitTicks(5);
                // leave with an unsorted inventory
                server.runOnServer(KitSortClientTest::giveKit);
                ctx.waitTicks(40);
                ctx.runOnClient(mc -> com.johan.kitsort.Sorter.execute(mc, new com.johan.kitsort.Sorter.Plan(Layouts.find("Sword PvP"), new java.util.LinkedHashMap<>(Map.of(0, 1)), 1)));
                ctx.waitTicks(30);
            }
            // 15. joining again: the inventory the server sends first is no kit, a kit right after it is
            try (TestDedicatedServerConnection conn = server.connect()) {
                ctx.waitTicks(60);
                Map<Integer, String> rejoined = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                System.out.println("KITSORT-TEST after joining again: " + rejoined);
                check(rejoined.size() > 5 && !sorted(rejoined), "the inventory sent on joining was not sorted");
            }
            try (TestDedicatedServerConnection conn = server.connect()) {
                ctx.waitTicks(5);
                server.runOnServer(KitSortClientTest::giveKit);
                ctx.waitTicks(40);
                Map<Integer, String> joinKit = ctx.computeOnClient(mc -> snapshot(mc.player.getInventory()));
                System.out.println("KITSORT-TEST kit right after joining: " + joinKit);
                check(sorted(joinKit), "a kit right after joining is sorted");
            }
        }
    }
}
