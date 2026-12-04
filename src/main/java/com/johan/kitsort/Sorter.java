package com.johan.kitsort;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Moves the items of the inventory onto the slots of a layout. Only uses SWAP clicks
 * (like pressing a hotbar key over a slot), so nothing is ever held on the cursor.
 */
public final class Sorter {
    private Sorter() {}

    /** Where each layout slot gets its item from: target inventory slot -> source inventory slot. */
    public record Plan(Layouts.Layout layout, Map<Integer, Integer> moves, int matched) {
        public boolean nothingToDo() {
            for (var e : moves.entrySet()) if (!e.getKey().equals(e.getValue())) return false;
            return true;
        }
    }

    /** Matches the inventory to the layout: exact item first, then same kind; items already in place stay. */
    public static Plan plan(Inventory inv, Layouts.Layout layout) {
        Map<Integer, String> items = new HashMap<>();
        Map<Integer, String> kinds = new HashMap<>();
        for (int s : Layouts.slots()) {
            ItemStack st = inv.getItem(s);
            if (st.isEmpty()) continue;
            kinds.put(s, ItemKinds.kind(st));
            items.put(s, ItemKinds.itemId(st) + "|" + kinds.get(s));
        }
        Map<Integer, Integer> assign = new LinkedHashMap<>();
        java.util.Set<Integer> used = new java.util.HashSet<>();
        for (int pass = 0; pass < 4; pass++) {
            boolean exact = pass < 2, inPlace = pass % 2 == 0;
            for (Layouts.Entry e : layout.entries) {
                if (assign.containsKey(e.slot)) continue;
                Map<Integer, String> by = exact ? items : kinds;
                String want = exact ? e.item + "|" + e.kind : e.kind;
                if (inPlace) {
                    if (want.equals(by.get(e.slot)) && !used.contains(e.slot)) {
                        assign.put(e.slot, e.slot);
                        used.add(e.slot);
                    }
                    continue;
                }
                for (int s : Layouts.slots()) {
                    if (used.contains(s) || !want.equals(by.get(s))) continue;
                    // don't take an item from a slot whose own layout entry it fits and that is still open
                    if (wantedHere(layout, s, items.get(s), kinds.get(s), assign)) continue;
                    assign.put(e.slot, s);
                    used.add(s);
                    break;
                }
            }
        }
        // second chance for the items skipped above
        for (Layouts.Entry e : layout.entries) {
            if (assign.containsKey(e.slot)) continue;
            for (int s : Layouts.slots()) {
                if (used.contains(s) || !e.kind.equals(kinds.get(s))) continue;
                assign.put(e.slot, s);
                used.add(s);
                break;
            }
        }
        int matched = assign.size();
        placeForeign(layout, assign, kinds);
        return new Plan(layout, assign, matched);
    }

    /**
     * Items whose kind is not in the layout at all go into free hotbar slots (after the kit moves):
     * foreign items already in a hotbar slot the kit doesn't need stay; items pushed out of the hotbar or offhand
     * by a kit item come first, then foreign items from the upper inventory. Free hotbar slots without a layout entry
     * are used before layout slots whose item is missing. Surplus kit items (e.g. a second pearl stack) stay where they are.
     */
    private static void placeForeign(Layouts.Layout layout, Map<Integer, Integer> moves, Map<Integer, String> kinds) {
        java.util.Set<String> kitKinds = new java.util.HashSet<>();
        java.util.Set<Integer> layoutSlots = new java.util.HashSet<>();
        for (Layouts.Entry e : layout.entries) { kitKinds.add(e.kind); layoutSlots.add(e.slot); }
        java.util.Set<Integer> kitSources = new java.util.HashSet<>(moves.values());

        // simulate the kit moves: at[slot] = original slot of the item now there (-1 = empty)
        int[] at = new int[41], where = new int[41];
        for (int i = 0; i < 41; i++) { at[i] = kinds.containsKey(i) ? i : -1; where[i] = i; }
        for (var m : moves.entrySet()) {
            int target = m.getKey(), from = where[m.getValue()];
            if (from == target) continue;
            int a = at[from], b = at[target];
            at[from] = b; at[target] = a;
            if (a >= 0) where[a] = target;
            if (b >= 0) where[b] = from;
        }

        java.util.List<Integer> pushedOut = new java.util.ArrayList<>(), fromAbove = new java.util.ArrayList<>();
        for (int s : Layouts.slots()) {
            String k = kinds.get(s);
            if (k == null || kitSources.contains(s) || kitKinds.contains(k)) continue;
            boolean hotbarish = s < 9 || s == Layouts.OFFHAND;
            if (where[s] < 9) continue; // already in the hotbar (stayed there or landed there): fine
            if (s == Layouts.OFFHAND && !moves.containsKey(s)) continue; // the offhand item stays unless the kit needs the offhand
            if (hotbarish && moves.containsKey(s)) pushedOut.add(s);
            else fromAbove.add(s);
        }
        java.util.List<Integer> free = new java.util.ArrayList<>();
        for (int pass = 0; pass < 2; pass++)
            for (int h = 0; h < 9; h++)
                if (!moves.containsKey(h) && at[h] < 0 && layoutSlots.contains(h) == (pass == 1)) free.add(h);
        java.util.List<Integer> todo = new java.util.ArrayList<>(pushedOut);
        todo.addAll(fromAbove);
        for (int i = 0; i < todo.size() && i < free.size(); i++) moves.put(free.get(i), todo.get(i));
    }

    private static boolean wantedHere(Layouts.Layout layout, int slot, String item, String kind, Map<Integer, Integer> assign) {
        if (assign.containsKey(slot)) return false;
        for (Layouts.Entry e : layout.entries)
            if (e.slot == slot) return e.kind.equals(kind);
        return false;
    }

    /** The layout that fits the inventory best (most items matched; on a tie the one used last), or null. */
    public static Plan best(Inventory inv) {
        Plan best = null;
        for (Layouts.Layout l : Layouts.data().layouts) {
            Plan p = plan(inv, l);
            if (p.matched() == 0) continue;
            if (best == null || p.matched() > best.matched()
                    || (p.matched() == best.matched() && l.lastUsed > best.layout().lastUsed)) best = p;
        }
        return best;
    }

    /** Good enough for sorting without being asked: at least 3 items and at least half of the layout. */
    public static boolean goodForAuto(Plan p) {
        return p != null && p.matched() >= 3 && p.matched() * 2 >= p.layout().entries.size();
    }

    /** Sorting needs the plain player inventory (no chest open) and an empty cursor. */
    public static boolean canSort(Minecraft mc) {
        LocalPlayer p = mc.player;
        return p != null && mc.gameMode != null && p.containerMenu == p.inventoryMenu
                && p.inventoryMenu.getCarried().isEmpty() && !p.isSpectator();
    }

    /** Sorts with the best layout (or the given one). Returns a message for the player. */
    public static Component sort(Minecraft mc, Layouts.Layout only) {
        if (Layouts.data().layouts.isEmpty())
            return Component.literal("KitSort: no layout saved yet. Sort your inventory and use /kitsort save <name>.");
        if (!canSort(mc)) return Component.literal("KitSort: can't sort right now (close the container first).");
        Inventory inv = mc.player.getInventory();
        Plan plan = only != null ? plan(inv, only) : best(inv);
        if (plan == null || plan.matched() == 0) return Component.literal("KitSort: no layout fits your inventory.");
        execute(mc, plan);
        return Component.literal("KitSort: sorted with '" + plan.layout().name + "' (" + plan.matched() + "/" + plan.layout().entries.size() + " slots)");
    }

    /** Performs the moves of a plan with SWAP clicks. */
    public static void execute(Minecraft mc, Plan plan) {
        plan.layout().lastUsed = System.currentTimeMillis();
        Layouts.save();
        if (plan.nothingToDo()) return;
        // where[id] = slot currently holding the item that started in slot id
        int[] where = new int[41], at = new int[41];
        for (int i = 0; i < 41; i++) { where[i] = i; at[i] = i; }
        for (var m : plan.moves().entrySet()) {
            int target = m.getKey(), from = where[m.getValue()];
            if (from == target) continue;
            swap(mc, from, target);
            int a = at[from], b = at[target];
            at[from] = b; at[target] = a;
            where[a] = target; where[b] = from;
        }
        AutoSort.sortedNow();
    }

    private static boolean direct(int slot) {
        return slot < 9 || slot == Layouts.OFFHAND;
    }

    private static int menuSlot(int invSlot) {
        if (invSlot < 9) return 36 + invSlot;
        if (invSlot == Layouts.OFFHAND) return 45;
        return invSlot;
    }

    /** Swaps two inventory slots. Two main-inventory slots go through the first hotbar slot, which ends up unchanged. */
    static void swap(Minecraft mc, int a, int b) {
        if (direct(b)) click(mc, a, b);
        else if (direct(a)) click(mc, b, a);
        else {
            click(mc, a, 0);
            click(mc, b, 0);
            click(mc, a, 0);
        }
    }

    private static void click(Minecraft mc, int invSlot, int button) {
        LocalPlayer p = mc.player;
        mc.gameMode.handleInventoryMouseClick(p.inventoryMenu.containerId, menuSlot(invSlot), button, ClickType.SWAP, p);
    }
}
