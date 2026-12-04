package com.johan.kitsort;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;

/**
 * Sorts by itself when a kit arrives: at least {@link #MIN_NEW} slots get a new item within one second
 * (another item, a filled empty slot, a bigger stack or a repaired/new tool),
 * while no screen is open and nothing was picked up from the ground. Waits until the items stop coming in.
 */
public final class AutoSort {
    static final int MIN_NEW = 4;
    static final int WINDOW = 20;       // ticks in which the new items must arrive
    static final int SETTLE = 5;        // ticks without further changes before sorting
    static final int PICKUP_GRACE = 5;  // changes this long after a pickup are ignored

    // the inventory as it was last tick
    private static final String[] prevId = new String[41];
    private static final int[] prevCount = new int[41], prevDamage = new int[41];
    private static final ArrayDeque<int[]> changes = new ArrayDeque<>(); // {tick, count}
    private static long tick;
    private static long ignoreUntil, pickupUntil, lastChange;
    private static LocalPlayer lastPlayer;

    private AutoSort() {}

    /** The own player picked up an item entity. */
    public static void pickedUp() {
        pickupUntil = tick + PICKUP_GRACE;
    }

    /** Called after sorting: the moved items are no new items. */
    static void sortedNow() {
        ignoreUntil = tick + 20;
        changes.clear();
        absorbNow = true;
    }

    private static boolean absorbNow;

    static void tick(Minecraft mc) {
        tick++;
        LocalPlayer p = mc.player;
        if (p == null) {
            lastPlayer = null;
            changes.clear();
            return;
        }
        if (lastPlayer == null) ignoreUntil = tick + 40; // just joined: the first inventory sync is no kit
        lastPlayer = p;

        boolean quiet = mc.screen != null || p.containerMenu != p.inventoryMenu || !p.isAlive() || p.isSpectator();
        if (quiet) changes.clear();
        boolean absorb = absorbNow || quiet || tick < ignoreUntil || tick < pickupUntil || !Layouts.data().autoSort;
        absorbNow = false;

        int fresh = 0;
        for (int i = 0; i < 41; i++) {
            if (i > 35 && i != Layouts.OFFHAND) continue;
            ItemStack st = p.getInventory().getItem(i);
            String id = st.isEmpty() ? null : ItemKinds.itemId(st);
            if (id != null && (!id.equals(prevId[i]) || st.getCount() > prevCount[i] || st.getDamageValue() < prevDamage[i])) fresh++;
            prevId[i] = id;
            prevCount[i] = st.getCount();
            prevDamage[i] = st.getDamageValue();
        }
        if (absorb) return;
        if (fresh > 0) {
            changes.add(new int[]{(int) tick, fresh});
            lastChange = tick;
        }
        while (!changes.isEmpty() && changes.peekFirst()[0] < tick - WINDOW - SETTLE) changes.pollFirst();
        if (changes.isEmpty() || tick - lastChange < SETTLE) return;
        int sum = 0;
        for (int[] c : changes) {
            if (c[0] >= lastChange - WINDOW) sum += c[1];
        }
        if (sum < MIN_NEW) return;
        changes.clear();
        if (!Sorter.canSort(mc)) return;
        Sorter.Plan plan = Sorter.best(p.getInventory());
        if (!Sorter.goodForAuto(plan)) return;
        boolean moved = !plan.nothingToDo();
        Sorter.execute(mc, plan);
        if (moved) p.displayClientMessage(Component.literal("KitSort: sorted with '" + plan.layout().name + "'"), true);
    }
}
