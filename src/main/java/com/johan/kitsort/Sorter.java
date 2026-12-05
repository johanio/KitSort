package com.johan.kitsort;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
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
     * Items whose kind is not in the layout at all ("foreign" items), after the kit moves:
     * 1. a foreign item goes to the slot where it lies in most of the other layouts (ties: the layout used last),
     *    unless the kit puts an item there; a foreign item without such a slot that lies there makes room;
     * 2. foreign items already in the hotbar (or offhand) stay;
     * 3. the rest go into free hotbar slots: first the ones pushed out of the hotbar/offhand, then the ones from above.
     *    Free hotbar slots without a layout entry are used before layout slots whose item is missing.
     * Surplus kit items (e.g. a second pearl stack) stay where they are.
     */
    private static void placeForeign(Layouts.Layout layout, Map<Integer, Integer> moves, Map<Integer, String> kinds) {
        java.util.Set<String> kitKinds = new java.util.HashSet<>();
        java.util.Set<Integer> layoutSlots = new java.util.HashSet<>();
        for (Layouts.Entry e : layout.entries) { kitKinds.add(e.kind); layoutSlots.add(e.slot); }
        java.util.Set<Integer> kitTargets = new java.util.HashSet<>(moves.keySet());

        // simulate the kit moves: at[slot] = original slot of the item now there (-1 = empty), where[original] = slot now
        int[] at = new int[41], where = new int[41];
        for (int i = 0; i < 41; i++) { at[i] = kinds.containsKey(i) ? i : -1; where[i] = i; }
        for (var m : moves.entrySet()) simSwap(at, where, m.getKey(), m.getValue());

        java.util.List<Integer> foreign = new java.util.ArrayList<>();
        for (int s : Layouts.slots()) {
            String k = kinds.get(s);
            if (k != null && !moves.containsValue(s) && !kitKinds.contains(k)) foreign.add(s);
        }
        java.util.Map<Integer, List<Integer>> wish = new java.util.HashMap<>();
        for (int s : foreign) {
            List<Integer> w = new java.util.ArrayList<>(wishSlots(layout, kinds.get(s)));
            w.removeIf(kitTargets::contains);
            if (!w.isEmpty()) wish.put(s, w);
        }

        // 1. wished slots (several stacks of one kind take the next slot in the ranking)
        java.util.Set<Integer> placed = new java.util.HashSet<>();
        for (int s : foreign) {
            List<Integer> ws = wish.get(s);
            if (ws == null) continue;
            for (int w : ws) {
                int holder = at[w];
                boolean ok = holder < 0 || holder == s || (foreign.contains(holder) && !wish.containsKey(holder) && !placed.contains(holder));
                if (!ok) continue;
                if (holder != s) {
                    moves.put(w, s);
                    simSwap(at, where, w, s);
                }
                placed.add(s);
                break;
            }
        }

        // 2./3. the others
        java.util.List<Integer> pushedOut = new java.util.ArrayList<>(), fromAbove = new java.util.ArrayList<>();
        for (int s : foreign) {
            if (placed.contains(s)) continue;
            int cur = where[s];
            if (cur < 9 || cur == Layouts.OFFHAND) continue; // in the hotbar or offhand: stays
            if (s < 9 || s == Layouts.OFFHAND) pushedOut.add(s);
            else fromAbove.add(s);
        }
        java.util.List<Integer> free = new java.util.ArrayList<>();
        for (int pass = 0; pass < 2; pass++)
            for (int h = 0; h < 9; h++)
                if (!kitTargets.contains(h) && at[h] < 0 && layoutSlots.contains(h) == (pass == 1)) free.add(h);
        java.util.List<Integer> todo = new java.util.ArrayList<>(pushedOut);
        todo.addAll(fromAbove);
        for (int i = 0; i < todo.size() && i < free.size(); i++) {
            moves.put(free.get(i), todo.get(i));
            simSwap(at, where, free.get(i), todo.get(i));
        }
    }

    private static void simSwap(int[] at, int[] where, int target, int original) {
        int from = where[original];
        if (from == target) return;
        int a = at[from], b = at[target];
        at[from] = b; at[target] = a;
        if (a >= 0) where[a] = target;
        if (b >= 0) where[b] = from;
    }

    /**
     * The slots where items of this kind lie in the other layouts, best first: in most layouts first,
     * then hotbar before offhand before upper inventory, then the layout used last.
     */
    static List<Integer> wishSlots(Layouts.Layout chosen, String kind) {
        Map<Integer, Integer> count = new HashMap<>();
        Map<Integer, Long> last = new HashMap<>();
        for (Layouts.Layout l : Layouts.data().layouts) {
            if (l == chosen) continue;
            java.util.Set<Integer> seen = new java.util.HashSet<>();
            for (Layouts.Entry e : l.entries) {
                if (!e.kind.equals(kind) || !seen.add(e.slot)) continue;
                count.merge(e.slot, 1, Integer::sum);
                last.merge(e.slot, l.lastUsed, Math::max);
            }
        }
        List<Integer> slots = new java.util.ArrayList<>(count.keySet());
        slots.sort(java.util.Comparator.<Integer>comparingInt(x -> -count.get(x))
                .thenComparingInt(x -> x < 9 ? 0 : x == Layouts.OFFHAND ? 1 : 2)
                .thenComparing(x -> -last.get(x))
                .thenComparingInt(x -> x));
        return slots;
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
        mc.gameMode.handleContainerInput(p.inventoryMenu.containerId, menuSlot(invSlot), button, ContainerInput.SWAP, p);
    }
}
