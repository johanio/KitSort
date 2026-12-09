package com.johan.kitsort;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The saved layouts and settings, stored in config/kitsort.json. */
public final class Layouts {
    /** Inventory slots that take part: 0-8 hotbar, 9-35 main inventory, 40 offhand. */
    public static final int OFFHAND = 40;

    /** One slot of a layout: which item lay there and its kind. */
    public static final class Entry {
        public int slot;
        public String item;
        public String kind;

        public Entry() {}

        Entry(int slot, String item, String kind) {
            this.slot = slot;
            this.item = item;
            this.kind = kind;
        }
    }

    public static final class Layout {
        public String name;
        public long lastUsed;
        public List<Entry> entries = new ArrayList<>();
    }

    public static final class Data {
        public boolean autoSort = true;
        /** Anticheat-safe: one click every 2 ticks instead of all moves at once. */
        public boolean safeClicks = false;
        public List<Layout> layouts = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Data data = new Data();

    private Layouts() {}

    static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("kitsort.json");
    }

    public static Data data() {
        return data;
    }

    public static void load() {
        Path f = file();
        if (!Files.exists(f)) return;
        try {
            Data d = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Data.class);
            if (d != null) {
                if (d.layouts == null) d.layouts = new ArrayList<>();
                d.layouts.removeIf(l -> l == null || l.name == null || l.entries == null);
                for (Layout l : d.layouts) {
                    l.entries.removeIf(e -> e == null || e.item == null || e.kind == null);
                    // since 1.3.3 these blocks are no "blocks" any more but only match themselves
                    for (Entry e : l.entries) if ("blocks".equals(e.kind) && ItemKinds.OWN_KIND_BLOCKS.contains(e.item)) e.kind = e.item;
                }
                data = d;
            }
        } catch (IOException | RuntimeException e) {
            KitSort.LOG.warn("Could not read {}: {}", f, e.toString());
        }
    }

    public static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), GSON.toJson(data), StandardCharsets.UTF_8);
        } catch (IOException e) {
            KitSort.LOG.warn("Could not write {}: {}", file(), e.toString());
        }
    }

    public static int[] slots() {
        int[] s = new int[37];
        for (int i = 0; i < 36; i++) s[i] = i;
        s[36] = OFFHAND;
        return s;
    }

    public static Layout find(String name) {
        for (Layout l : data.layouts) if (l.name.equalsIgnoreCase(name)) return l;
        return null;
    }

    /** Saves the current inventory as layout {@code name} (replaces a layout with the same name). Returns the number of items. */
    public static int saveFrom(Inventory inv, String name) {
        Layout l = find(name);
        if (l == null) {
            l = new Layout();
            data.layouts.add(l);
        }
        l.name = name;
        l.lastUsed = System.currentTimeMillis();
        l.entries.clear();
        for (int slot : slots()) {
            ItemStack st = inv.getItem(slot);
            if (!st.isEmpty()) l.entries.add(new Entry(slot, ItemKinds.itemId(st), ItemKinds.kind(st)));
        }
        save();
        return l.entries.size();
    }

    public static boolean delete(String name) {
        Layout l = find(name);
        if (l == null) return false;
        data.layouts.remove(l);
        save();
        return true;
    }
}
