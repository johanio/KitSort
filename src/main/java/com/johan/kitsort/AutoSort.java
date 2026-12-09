package com.johan.kitsort;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Sorts by itself when a kit arrives: at least {@link #MIN_NEW} different slots get a new item within one second
 * (another item, a filled empty slot, a bigger stack or a repaired/new tool),
 * while no screen is open and nothing was picked up from the ground. Waits until the items stop coming in.
 * Swapping the main hand and the offhand (F key) brings no new items. The same slot changing again and again
 * (mending, a server refilling blocks) counts only once.
 * A kit chosen in a server menu (a chest-like window) counts when the window closes right after the items came.
 * After joining a server, only the first inventory the server sends is ignored; a kit given after it is sorted.
 */
public final class AutoSort {
    static final int MIN_NEW = 4;
    static final int WINDOW = 20;       // ticks in which the new items must arrive
    static final int SETTLE = 5;        // ticks without further changes before sorting
    static final int PICKUP_GRACE = 5;  // changes this long after a pickup are ignored
    static final int MENU_GRACE = 5;    // items that came this shortly before a server menu closed count as a kit
    static final int SYNC_WAIT = 100;   // after joining, wait this long at most for the first inventory

    // the inventory as it was last tick
    private static final String[] prevId = new String[41];
    private static final int[] prevCount = new int[41], prevDamage = new int[41];
    private static final ArrayDeque<int[]> changes = new ArrayDeque<>(); // {tick, slot}
    private static final ArrayDeque<int[]> inMenu = new ArrayDeque<>();  // {tick, slot} while a server menu is open
    private static long tick;
    private static long ignoreUntil, pickupUntil, lastChange, syncUntil;
    private static boolean absorbNow, awaitingSync;

    private AutoSort() {}

    /** The own player picked up an item entity. */
    public static void pickedUp() {
        pickupUntil = tick + PICKUP_GRACE;
    }

    /** Joined a server or world: the first full inventory the server sends is no kit. */
    public static void joined() {
        awaitingSync = true;
        syncUntil = tick + SYNC_WAIT;
        changes.clear();
        inMenu.clear();
    }

    /** The server sent a whole container. */
    public static void containerContent(int containerId) {
        if (containerId == 0 && awaitingSync) {
            awaitingSync = false;
            absorbNow = true;
        }
    }

    /** Called after sorting: the moved items are no new items. */
    static void sortedNow() {
        ignoreUntil = tick + 20;
        changes.clear();
        inMenu.clear();
        absorbNow = true;
    }

    static void tick(Minecraft mc) {
        tick++;
        LocalPlayer p = mc.player;
        if (p == null) {
            changes.clear();
            inMenu.clear();
            return;
        }
        if (awaitingSync && tick > syncUntil) awaitingSync = false;

        boolean menuOpen = p.containerMenu != p.inventoryMenu;
        boolean screen = mc.gui.screen() != null && !(mc.gui.screen() instanceof ChatScreen);
        boolean quiet = screen || menuOpen || !p.isAlive() || p.isSpectator();
        boolean ignored = absorbNow || awaitingSync || tick < ignoreUntil || tick < pickupUntil
                || !Layouts.data().autoSort || Sorter.busy();
        absorbNow = false;
        if (quiet) changes.clear();

        // the main hand and the offhand swapped with each other (F key): no new items
        int sel = p.getInventory().getSelectedSlot();
        ItemStack hand = p.getInventory().getItem(sel), off = p.getInventory().getItem(Layouts.OFFHAND);
        boolean handSwap = same(hand, prevId[Layouts.OFFHAND], prevCount[Layouts.OFFHAND])
                && same(off, prevId[sel], prevCount[sel]) && !same(hand, prevId[sel], prevCount[sel]);
        List<Integer> fresh = new ArrayList<>();
        for (int i : Layouts.slots()) {
            ItemStack st = p.getInventory().getItem(i);
            String id = st.isEmpty() ? null : ItemKinds.itemId(st);
            boolean swapped = handSwap && (i == sel || i == Layouts.OFFHAND);
            if (id != null && !swapped && (!id.equals(prevId[i]) || st.getCount() > prevCount[i] || st.getDamageValue() < prevDamage[i])) fresh.add(i);
            prevId[i] = id;
            prevCount[i] = st.getCount();
            prevDamage[i] = st.getDamageValue();
        }
        if (quiet) {
            // a server menu: remember the new items, they count if the menu closes right after them
            if (menuOpen && !ignored && p.isAlive() && !p.isSpectator()) for (int i : fresh) inMenu.add(new int[]{(int) tick, i});
            while (!inMenu.isEmpty() && inMenu.peekFirst()[0] < tick - MENU_GRACE) inMenu.pollFirst();
            return;
        }
        if (!inMenu.isEmpty()) {
            for (int[] c : inMenu) {
                changes.add(c);
                lastChange = Math.max(lastChange, c[0]);
            }
            inMenu.clear();
        }
        if (ignored) return;
        for (int i : fresh) changes.add(new int[]{(int) tick, i});
        if (!fresh.isEmpty()) lastChange = tick;
        while (!changes.isEmpty() && changes.peekFirst()[0] < tick - WINDOW - SETTLE) changes.pollFirst();
        if (changes.isEmpty() || tick - lastChange < SETTLE) return;
        Set<Integer> slots = new HashSet<>();
        for (int[] c : changes) {
            if (c[0] >= lastChange - WINDOW) slots.add(c[1]);
        }
        if (slots.size() < MIN_NEW) return;
        changes.clear();
        if (!Sorter.canSort(mc)) return;
        Sorter.Plan plan = Sorter.best(p.getInventory());
        if (!Sorter.goodForAuto(plan)) return;
        boolean moved = !plan.nothingToDo();
        Sorter.execute(mc, plan);
        if (moved) p.sendOverlayMessage(Component.literal("KitSort: sorted with '" + plan.layout().name + "'"));
    }

    private static boolean same(ItemStack st, String id, int count) {
        if (st.isEmpty()) return id == null;
        return ItemKinds.itemId(st).equals(id) && st.getCount() == count;
    }
}
