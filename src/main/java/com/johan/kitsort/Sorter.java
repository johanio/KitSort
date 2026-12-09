package com.johan.kitsort;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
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
        regroup(layout, assign, items);
        placeForeign(layout, assign, kinds);
        return new Plan(layout, assign, matched);
    }

    /**
     * When there are fewer stacks of a kind than the layout has slots for it, the stacks take the hotbar slots of that kind
     * first and then the slots closest to the ones already taken, so stacks of one kind stay together.
     */
    private static void regroup(Layouts.Layout layout, Map<Integer, Integer> assign, Map<Integer, String> items) {
        Map<String, List<Layouts.Entry>> byKind = new LinkedHashMap<>();
        for (Layouts.Entry e : layout.entries) byKind.computeIfAbsent(e.kind, k -> new ArrayList<>()).add(e);
        for (List<Layouts.Entry> es : byKind.values()) {
            List<Integer> sources = new ArrayList<>();
            Map<Integer, Layouts.Entry> open = new LinkedHashMap<>();
            for (Layouts.Entry e : es) {
                open.put(e.slot, e);
                if (assign.containsKey(e.slot)) sources.add(assign.get(e.slot));
            }
            if (sources.isEmpty() || sources.size() == es.size()) continue;
            List<Integer> targets = new ArrayList<>();
            while (targets.size() < sources.size()) {
                int best = -1;
                for (int s : open.keySet()) if (best < 0 || rank(s, targets) < rank(best, targets)) best = s;
                targets.add(best);
                open.remove(best);
            }
            for (Layouts.Entry e : es) assign.remove(e.slot);
            List<Integer> left = new ArrayList<>(sources);
            List<Integer> todo = new ArrayList<>(targets);
            for (int t : targets) if (left.remove((Integer) t)) { assign.put(t, t); todo.remove((Integer) t); }
            for (int round = 0; round < 2; round++)
                for (java.util.Iterator<Integer> it = todo.iterator(); it.hasNext(); ) {
                    int t = it.next();
                    Layouts.Entry e = byKindEntry(es, t);
                    for (int src : left) {
                        if (round == 0 && !(e.item + "|" + e.kind).equals(items.get(src))) continue;
                        assign.put(t, src);
                        left.remove((Integer) src);
                        it.remove();
                        break;
                    }
                }
        }
    }

    private static Layouts.Entry byKindEntry(List<Layouts.Entry> es, int slot) {
        for (Layouts.Entry e : es) if (e.slot == slot) return e;
        throw new IllegalStateException();
    }

    /** Order for filling the slots of one kind: hotbar, offhand, then the slot closest to the ones taken. */
    private static long rank(int s, List<Integer> taken) {
        if (s < 9) return s;
        if (s == Layouts.OFFHAND) return 9;
        long d = taken.isEmpty() ? 0 : distTo(s, taken);
        return 100_000L + d * 1000 + (3 - row(s)) * 100L + s;
    }

    /**
     * Items whose kind is not in the layout at all ("foreign" items), after the kit moves:
     * 1. a foreign item goes to the slot where it lies in most of the other layouts (ties: the layout used last),
     *    unless the kit puts an item there; a foreign item without such a slot that lies there makes room;
     * 2. every other foreign kind gets one stack into the hotbar (one already there stays): first the kinds pushed out
     *    of the hotbar/offhand, then the ones from above. Free hotbar slots without a layout entry are used before layout
     *    slots whose item is missing; without a free slot, a second stack of another kind (or a surplus kit stack) makes room;
     * 3. further stacks of a foreign kind go into the hotbar only if there is still room;
     * 4. all other stacks, surplus kit stacks too (e.g. a fourth wind charge stack), go to the empty inventory slot
     *    closest to the stacks of their kind, so the same items always lie together.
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

        // leftovers: foreign items not placed yet and surplus kit items, grouped by kind (slot order)
        Map<String, List<Integer>> groups = new LinkedHashMap<>();
        Map<String, List<Integer>> anchors = new HashMap<>(); // where the kit and the wished slots put each kind
        for (int s : Layouts.slots()) {
            String k = kinds.get(s);
            if (k == null) continue;
            if (moves.containsValue(s) || placed.contains(s)) anchors.computeIfAbsent(k, x -> new ArrayList<>()).add(where[s]);
            else groups.computeIfAbsent(k, x -> new ArrayList<>()).add(s);
        }
        java.util.List<Integer> free = new java.util.ArrayList<>();
        for (int pass = 0; pass < 2; pass++)
            for (int h = 0; h < 9; h++)
                if (!kitTargets.contains(h) && at[h] < 0 && layoutSlots.contains(h) == (pass == 1)) free.add(h);

        // 2. every foreign kind gets one stack into the hotbar: pushed-out kinds first, then the ones from above.
        //    Without a free hotbar slot, a second stack of another kind (or a surplus kit stack) makes room.
        List<String> need = new ArrayList<>();
        for (var g : groups.entrySet()) {
            if (kitKinds.contains(g.getKey()) || hasHot(anchors.get(g.getKey()))) continue;
            boolean hot = false;
            for (int s : g.getValue()) hot |= hot(where[s]);
            if (!hot) need.add(g.getKey());
        }
        need.sort(java.util.Comparator.comparingInt(k -> pushedOut(groups.get(k)) ? 0 : 1));
        for (String k : need) {
            List<Integer> g = groups.get(k);
            int head = g.get(0);
            for (int s : g) if (s < 9 || s == Layouts.OFFHAND) { head = s; break; }
            int h;
            if (!free.isEmpty()) h = free.remove(0);
            else {
                int spare = spare(groups, anchors, kitKinds, where);
                if (spare < 0) continue;
                String sk = kinds.get(spare);
                int dest = nearestFree(at, layoutSlots, positions(groups.get(sk), anchors.get(sk), where, spare), -1);
                if (dest < 0) continue;
                h = where[spare];
                moves.put(dest, spare);
                simSwap(at, where, dest, spare);
            }
            moves.put(h, head);
            simSwap(at, where, h, head);
        }

        // 3. more stacks of a foreign kind go into the hotbar only if there is still room, next to their kind
        java.util.List<Integer> rest = new java.util.ArrayList<>();
        for (var g : groups.entrySet())
            if (!kitKinds.contains(g.getKey())) for (int s : g.getValue()) if (!hot(where[s])) rest.add(s);
        rest.sort(java.util.Comparator.comparingInt(s -> s < 9 || s == Layouts.OFFHAND ? 0 : 1));
        for (int s : rest) {
            if (free.isEmpty()) break;
            List<Integer> near = positions(groups.get(kinds.get(s)), anchors.get(kinds.get(s)), where, s);
            int h = free.get(0);
            for (int f : free) {
                int c = Boolean.compare(layoutSlots.contains(f), layoutSlots.contains(h));
                if (c < 0 || (c == 0 && distTo(f, near) < distTo(h, near))) h = f;
            }
            free.remove((Integer) h);
            moves.put(h, s);
            simSwap(at, where, h, s);
        }

        // 4. the other stacks lie in the inventory as close as possible to the stacks of their kind
        for (var g : groups.entrySet()) {
            List<Integer> todo = new ArrayList<>();
            for (int s : g.getValue()) if (!hot(where[s])) todo.add(s);
            List<Integer> near = new ArrayList<>(positions(g.getValue(), anchors.get(g.getKey()), where, -1));
            while (!todo.isEmpty()) {
                if (near.isEmpty()) { near.add(where[todo.remove(0)]); continue; }
                int s = todo.get(0);
                for (int t : todo) if (distTo(where[t], near) < distTo(where[s], near)) s = t;
                todo.remove((Integer) s);
                int dest = nearestFree(at, layoutSlots, near, where[s]);
                if (dest != where[s]) {
                    moves.put(dest, s);
                    simSwap(at, where, dest, s);
                }
                near.add(dest);
            }
        }
    }

    private static boolean hot(int slot) {
        return slot < 9 || slot == Layouts.OFFHAND;
    }

    private static boolean hasHot(List<Integer> slots) {
        if (slots != null) for (int s : slots) if (hot(s)) return true;
        return false;
    }

    private static boolean pushedOut(List<Integer> origins) {
        for (int s : origins) if (hot(s)) return true;
        return false;
    }

    /** Where the stacks of a kind lie now: the kit/wished slots and the stacks in the hotbar (without one stack). */
    private static List<Integer> positions(List<Integer> group, List<Integer> anchors, int[] where, int without) {
        List<Integer> p = new ArrayList<>();
        if (anchors != null) p.addAll(anchors);
        if (group != null) for (int s : group) if (s != without && hot(where[s])) p.add(where[s]);
        return p;
    }

    /**
     * A hotbar stack that can give up its slot: a surplus kit stack, or a further stack of a foreign kind
     * that keeps another stack in the hotbar. -1 if there is none.
     */
    private static int spare(Map<String, List<Integer>> groups, Map<String, List<Integer>> anchors, java.util.Set<String> kitKinds, int[] where) {
        for (int round = 0; round < 2; round++)
            for (var g : groups.entrySet()) {
                boolean kit = kitKinds.contains(g.getKey());
                if (kit != (round == 0)) continue;
                List<Integer> inBar = new ArrayList<>();
                for (int s : g.getValue()) if (where[s] < 9) inBar.add(s);
                if (inBar.isEmpty()) continue;
                if (kit || hasHot(anchors.get(g.getKey()))) return inBar.get(inBar.size() - 1);
                int hotCount = 0;
                for (int s : g.getValue()) if (hot(where[s])) hotCount++;
                if (hotCount >= 2) return inBar.get(inBar.size() - 1);
            }
        return -1;
    }

    // rows of the inventory screen: 0-2 the upper inventory, 3 the hotbar (the offhand left of it)
    private static int row(int s) { return hot(s) ? 3 : (s - 9) / 9; }
    private static int col(int s) { return s == Layouts.OFFHAND ? -1 : s % 9; }

    static int distTo(int s, List<Integer> near) {
        int d = Integer.MAX_VALUE;
        for (int n : near) d = Math.min(d, Math.abs(row(s) - row(n)) + Math.abs(col(s) - col(n)));
        return d;
    }

    /**
     * The empty upper-inventory slot without a layout entry closest to the given slots (ties: lower rows, nearer the hotbar,
     * then the lower slot number); {@code current} wins ties and is kept if nothing is closer. -1 if there is none.
     */
    private static int nearestFree(int[] at, java.util.Set<Integer> layoutSlots, List<Integer> near, int current) {
        int best = current;
        for (int s = 9; s < 36; s++) {
            if (at[s] >= 0 || layoutSlots.contains(s)) continue;
            if (best < 0) { best = s; continue; }
            int c = Integer.compare(distTo(s, near), distTo(best, near));
            if (c == 0 && best != current) c = Integer.compare(row(best), row(s));
            if (c < 0) best = s;
        }
        return best;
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
        if (mc.player != null && !mc.player.inventoryMenu.getCarried().isEmpty() && mc.player.containerMenu == mc.player.inventoryMenu)
            return Component.literal("KitSort: put down the item on your cursor first.");
        if (!canSort(mc)) return Component.literal("KitSort: can't sort right now (close the container first).");
        Inventory inv = mc.player.getInventory();
        Plan plan = only != null ? plan(inv, only) : best(inv);
        if (plan == null || plan.matched() == 0) return Component.literal("KitSort: no layout fits your inventory.");
        execute(mc, plan);
        return Component.literal("KitSort: sorted with '" + plan.layout().name + "' (" + plan.matched() + "/" + plan.layout().entries.size() + " slots)");
    }

    /** Clicks still to send in the anticheat-safe mode: {inventory slot, button}. */
    private static final java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
    private static int queueTick;

    /** The anticheat-safe mode is still sending the clicks of a sort. */
    public static boolean busy() {
        return !queue.isEmpty();
    }

    /**
     * Performs the moves of a plan with SWAP clicks: all at once, or in the anticheat-safe mode
     * one click every 2 ticks (see {@link #tickQueue}).
     */
    public static void execute(Minecraft mc, Plan plan) {
        plan.layout().lastUsed = System.currentTimeMillis();
        Layouts.save();
        queue.clear();
        if (plan.nothingToDo()) return;
        // where[id] = slot currently holding the item that started in slot id
        int[] where = new int[41], at = new int[41];
        for (int i = 0; i < 41; i++) { where[i] = i; at[i] = i; }
        List<int[]> clicks = new ArrayList<>();
        for (var m : plan.moves().entrySet()) {
            int target = m.getKey(), from = where[m.getValue()];
            if (from == target) continue;
            swap(clicks, from, target);
            int a = at[from], b = at[target];
            at[from] = b; at[target] = a;
            where[a] = target; where[b] = from;
        }
        if (Layouts.data().safeClicks) {
            queue.addAll(clicks);
            queueTick = 0;
        } else {
            for (int[] c : clicks) click(mc, c[0], c[1]);
        }
        AutoSort.sortedNow();
    }

    /**
     * Sends the next queued click every second tick. Stops when a container opens or the player dies,
     * waits while an item is on the cursor. Swaps never lose an item, even if the inventory changed meanwhile.
     */
    static void tickQueue(Minecraft mc) {
        if (queue.isEmpty()) return;
        LocalPlayer p = mc.player;
        if (p == null || mc.gameMode == null || !p.isAlive() || p.isSpectator() || p.containerMenu != p.inventoryMenu) {
            queue.clear();
            return;
        }
        if (!p.inventoryMenu.getCarried().isEmpty()) return;
        if (queueTick++ % 2 != 0) return;
        int[] c = queue.pollFirst();
        click(mc, c[0], c[1]);
        if (queue.isEmpty()) AutoSort.sortedNow();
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
    static void swap(List<int[]> clicks, int a, int b) {
        if (direct(b)) clicks.add(new int[]{a, b});
        else if (direct(a)) clicks.add(new int[]{b, a});
        else {
            clicks.add(new int[]{a, 0});
            clicks.add(new int[]{b, 0});
            clicks.add(new int[]{a, 0});
        }
    }

    private static void click(Minecraft mc, int invSlot, int button) {
        LocalPlayer p = mc.player;
        mc.gameMode.handleContainerInput(p.inventoryMenu.containerId, menuSlot(invSlot), button, ContainerInput.SWAP, p);
    }
}
