package com.johan.kitsort;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;

import java.util.ArrayList;
import java.util.List;

/** The layouts menu: list of layouts with a preview, save the current inventory, delete, sort now, auto sort on/off. */
public class KitSortScreen extends Screen {
    private static final int ROWS = 7;
    private final Screen parent;
    private int selected = -1, page;
    private boolean confirmDelete;
    private EditBox name;
    private Component status = Component.empty();
    private int listX, listY, gridX, gridY;

    public KitSortScreen(Screen parent) {
        super(Component.literal("KitSort - Layouts"));
        this.parent = parent;
    }

    private List<Layouts.Layout> layouts() {
        return Layouts.data().layouts;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        listX = cx - 175;
        listY = 40;
        gridX = cx + 5;
        gridY = 52;
        if (selected >= layouts().size()) selected = layouts().size() - 1;
        if (selected < 0 && !layouts().isEmpty()) selected = 0;

        // layout list (one page)
        int pages = Math.max(1, (layouts().size() + ROWS - 1) / ROWS);
        page = Math.min(page, pages - 1);
        for (int r = 0; r < ROWS; r++) {
            int i = page * ROWS + r;
            if (i >= layouts().size()) break;
            Layouts.Layout l = layouts().get(i);
            String label = (i == selected ? "> " : "") + l.name;
            addRenderableWidget(Button.builder(Component.literal(label), b -> {
                selected = i;
                confirmDelete = false;
                name.setValue(l.name);
                rebuildWidgets();
            }).bounds(listX, listY + r * 22, 150, 20).build());
        }
        if (pages > 1) {
            addRenderableWidget(Button.builder(Component.literal("<"), b -> { page = (page + pages - 1) % pages; rebuildWidgets(); })
                    .bounds(listX, listY + ROWS * 22, 20, 20).build());
            addRenderableWidget(Button.builder(Component.literal(">"), b -> { page = (page + 1) % pages; rebuildWidgets(); })
                    .bounds(listX + 130, listY + ROWS * 22, 20, 20).build());
        }

        // right side under the preview
        int by = gridY + 4 * 18 + 16;
        Button del = addRenderableWidget(Button.builder(Component.literal(confirmDelete ? "Really delete?" : "Delete"), b -> {
            if (selected < 0) return;
            if (!confirmDelete) { confirmDelete = true; rebuildWidgets(); return; }
            String n = layouts().get(selected).name;
            Layouts.delete(n);
            status = Component.literal("Deleted '" + n + "'.");
            confirmDelete = false;
            selected = Math.min(selected, layouts().size() - 1);
            rebuildWidgets();
        }).bounds(gridX, by, 80, 20).build());
        del.active = selected >= 0;
        Button sortWith = addRenderableWidget(Button.builder(Component.literal("Sort with this"), b -> {
            if (selected < 0) return;
            status = Sorter.sort(minecraft, layouts().get(selected));
        }).bounds(gridX + 84, by, 86, 20).build());
        sortWith.active = selected >= 0;

        // save row
        int sy = height - 76;
        name = new EditBox(font, listX, sy, 196, 20, Component.literal("Layout name"));
        name.setMaxLength(32);
        name.setHint(Component.literal("Layout name, e.g. Sword PvP"));
        if (selected >= 0) name.setValue(layouts().get(selected).name);
        addRenderableWidget(name);
        addRenderableWidget(Button.builder(Component.literal("Save current inventory"), b -> {
            String n = name.getValue().trim();
            if (n.isEmpty()) { status = Component.literal("Enter a name first."); return; }
            if (minecraft.player == null) return;
            int count = Layouts.saveFrom(minecraft.player.getInventory(), n);
            status = Component.literal("Saved '" + n + "' with " + count + " items.");
            selected = layouts().indexOf(Layouts.find(n));
            page = selected / ROWS;
            rebuildWidgets();
        }).tooltip(Tooltip.create(Component.literal("Sort your inventory by hand first. Same name = overwrite.")))
                .bounds(listX + 200, sy, 150, 20).build());

        // bottom row
        int ry = height - 30;
        addRenderableWidget(Button.builder(autoLabel(), b -> {
            Layouts.data().autoSort = !Layouts.data().autoSort;
            Layouts.save();
            b.setMessage(autoLabel());
        }).tooltip(Tooltip.create(Component.literal("Sorts by itself when 4 or more new items arrive at once (a kit). Never for items picked up from the ground.")))
                .bounds(listX, ry, 86, 20).build());
        addRenderableWidget(Button.builder(speedLabel(), b -> {
            Layouts.data().safeClicks = !Layouts.data().safeClicks;
            Layouts.save();
            b.setMessage(speedLabel());
        }).tooltip(Tooltip.create(Component.literal("Instant: all moves at once. Safe: one click every 2 ticks, "
                        + "so anticheats see normal clicking (takes a second or two).")))
                .bounds(listX + 88, ry, 86, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Sort now"), b -> status = Sorter.sort(minecraft, null))
                .bounds(listX + 176, ry, 86, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(listX + 264, ry, 86, 20).build());
    }

    private static Component speedLabel() {
        return Component.literal("Speed: " + (Layouts.data().safeClicks ? "Safe" : "Instant"));
    }

    private static Component autoLabel() {
        return Component.literal("Auto sort: " + (Layouts.data().autoSort ? "ON" : "OFF"));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractRenderState(g, mx, my, delta);
        g.centeredText(font, title, width / 2, 14, 0xFFFFFFFF);
        g.text(font, "Your layouts", listX, listY - 11, 0xFFA0A0A0);
        if (layouts().isEmpty())
            g.text(font, "None yet: sort your inventory, enter a name, save.", listX, listY + 4, 0xFFA0A0A0);
        g.centeredText(font, status, width / 2, height - 48, 0xFFFFFF55);
        if (selected < 0 || selected >= layouts().size()) return;

        Layouts.Layout l = layouts().get(selected);
        g.text(font, "Preview: " + l.name, gridX, gridY - 13, 0xFFA0A0A0);
        // empty slots: 3 rows main inventory, gap, hotbar, offhand left of the hotbar
        List<int[]> cells = new ArrayList<>();
        for (int s = 9; s < 36; s++) cells.add(new int[]{s, gridX + 22 + (s % 9) * 18, gridY + (s / 9 - 1) * 18});
        for (int s = 0; s < 9; s++) cells.add(new int[]{s, gridX + 22 + s * 18, gridY + 3 * 18 + 4});
        cells.add(new int[]{Layouts.OFFHAND, gridX, gridY + 3 * 18 + 4});
        for (int[] c : cells) {
            g.fill(c[1], c[2], c[1] + 17, c[2] + 17, 0xFF373737);
            g.fill(c[1] + 1, c[2] + 1, c[1] + 17, c[2] + 17, 0xFF8B8B8B);
        }
        Component hover = null;
        for (Layouts.Entry e : l.entries) {
            int[] c = cells.stream().filter(x -> x[0] == e.slot).findFirst().orElse(null);
            if (c == null) continue;
            ItemStack st = stack(e.item, e.kind);
            g.item(st, c[1] + 1, c[2] + 1);
            if (mx >= c[1] && mx < c[1] + 17 && my >= c[2] && my < c[2] + 17) {
                String kind = ItemKinds.label(e.kind);
                hover = Component.literal(kind != null ? kind : st.getHoverName().getString());
            }
        }
        g.text(font, "Offhand", gridX - 2, gridY + 4 * 18 + 6, 0xFFA0A0A0);
        if (hover != null) g.setTooltipForNextFrame(hover, mx, my);
    }

    private static ItemStack stack(String id, String kind) {
        Identifier rl = Identifier.tryParse(id);
        if (rl == null) return ItemStack.EMPTY;
        ItemStack st = new ItemStack(BuiltInRegistries.ITEM.getValue(rl));
        int hash = kind.indexOf('#'); // potions: show the right one
        Identifier potion = hash < 0 ? null : Identifier.tryParse(kind.substring(hash + 1));
        if (potion != null)
            BuiltInRegistries.POTION.get(potion).ifPresent(h -> st.set(DataComponents.POTION_CONTENTS, new PotionContents(h)));
        return st;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
