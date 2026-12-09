package com.johan.kitsort;

import com.johan.kitsort.mixin.AbstractContainerScreenAccessor;
import com.johan.kitsort.mixin.RecipeBookComponentAccessor;
import com.johan.kitsort.mixin.RecipeBookScreenAccessor;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

/** KitSort: puts every item of a kit on the slot chosen in a saved layout. */
public class KitSort implements ClientModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("kitsort");

    public static KeyMapping sortKey, menuKey;
    private static boolean openMenu;

    @Override
    public void onInitializeClient() {
        Layouts.load();
        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("kitsort", "main"));
        // GLFW key codes are physical (US) positions: GLFW_KEY_Y is the key labelled Z on a QWERTZ keyboard.
        sortKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.kitsort.sort", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, cat));
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.kitsort.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, cat));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (sortKey.consumeClick()) sortNow(mc);
            while (menuKey.consumeClick()) mc.setScreen(new KitSortScreen(null));
            if (openMenu) {
                openMenu = false;
                mc.setScreen(new KitSortScreen(null));
            }
            Sorter.tickQueue(mc);
            AutoSort.tick(mc);
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            SuggestionProvider<FabricClientCommandSource> names = (ctx, b) -> {
                for (Layouts.Layout l : Layouts.data().layouts) b.suggest(l.name);
                return b.buildFuture();
            };
            dispatcher.register(literal("kitsort")
                    .executes(ctx -> { openMenu = true; return 1; })
                    .then(literal("sort")
                            .executes(ctx -> { sortNow(Minecraft.getInstance()); return 1; })
                            .then(ClientCommandManager.argument("layout", StringArgumentType.greedyString()).suggests(names)
                                    .executes(ctx -> sortWith(ctx))))
                    .then(literal("save")
                            .then(ClientCommandManager.argument("name", StringArgumentType.greedyString()).suggests(names)
                                    .executes(ctx -> {
                                        String name = StringArgumentType.getString(ctx, "name").trim();
                                        int n = Layouts.saveFrom(ctx.getSource().getPlayer().getInventory(), name);
                                        ctx.getSource().sendFeedback(Component.literal("KitSort: saved layout '" + name + "' with " + n + " items."));
                                        return 1;
                                    })))
                    .then(literal("delete")
                            .then(ClientCommandManager.argument("name", StringArgumentType.greedyString()).suggests(names)
                                    .executes(ctx -> {
                                        String name = StringArgumentType.getString(ctx, "name").trim();
                                        ctx.getSource().sendFeedback(Component.literal(Layouts.delete(name)
                                                ? "KitSort: deleted layout '" + name + "'." : "KitSort: no layout '" + name + "'."));
                                        return 1;
                                    })))
                    .then(literal("list").executes(ctx -> {
                        var ls = Layouts.data().layouts;
                        if (ls.isEmpty()) ctx.getSource().sendFeedback(Component.literal("KitSort: no layouts saved."));
                        for (Layouts.Layout l : ls)
                            ctx.getSource().sendFeedback(Component.literal("- " + l.name + " (" + l.entries.size() + " items)"));
                        ctx.getSource().sendFeedback(Component.literal("Auto sort: " + (Layouts.data().autoSort ? "on" : "off")));
                        return 1;
                    }))
                    .then(literal("auto")
                            .then(literal("on").executes(ctx -> setAuto(ctx, true)))
                            .then(literal("off").executes(ctx -> setAuto(ctx, false)))));
        });

        // Sort and Layouts buttons above the survival inventory, and the keys work there too
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof InventoryScreen inv)) return;
            Button sort = Button.builder(Component.literal("Sort"), b -> sortNow(mc)).bounds(0, 0, 34, 14)
                    .tooltip(Tooltip.create(Component.literal("Put your items on their layout slots"))).build();
            Button menu = Button.builder(Component.literal("Layouts"), b -> mc.setScreen(new KitSortScreen(inv))).bounds(0, 0, 44, 14)
                    .tooltip(Tooltip.create(Component.literal("Save and manage your layouts"))).build();
            net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(screen).add(sort);
            net.fabricmc.fabric.api.client.screen.v1.Screens.getButtons(screen).add(menu);
            Runnable place = () -> {
                AbstractContainerScreenAccessor a = (AbstractContainerScreenAccessor) inv;
                int right = a.kitsort$leftPos() + a.kitsort$imageWidth();
                menu.setPosition(right - 44, a.kitsort$topPos() - 16);
                sort.setPosition(right - 44 - 36, a.kitsort$topPos() - 16);
            };
            place.run();
            ScreenEvents.beforeRender(screen).register((s, g, mx, my, d) -> place.run()); // recipe book moves the inventory
            ScreenKeyboardEvents.afterKeyPress(screen).register((s, key) -> {
                if (typing(s)) return; // e.g. the recipe book search: the key is a letter there
                if (sortKey.matches(key)) sortNow(mc);
                else if (menuKey.matches(key)) mc.setScreen(new KitSortScreen(inv));
            });
        });
    }

    /** A text field of the screen has the focus (the recipe book search or another edit box). */
    static boolean typing(net.minecraft.client.gui.screens.Screen s) {
        if (s.getFocused() instanceof net.minecraft.client.gui.components.EditBox e && e.isFocused()) return true;
        if (s instanceof AbstractRecipeBookScreen<?> rb) {
            var book = ((RecipeBookScreenAccessor) rb).kitsort$recipeBook();
            if (book != null && book.isVisible()) {
                var search = ((RecipeBookComponentAccessor) book).kitsort$searchBox();
                return search != null && search.isFocused();
            }
        }
        return false;
    }

    private static int setAuto(CommandContext<FabricClientCommandSource> ctx, boolean on) {
        Layouts.data().autoSort = on;
        Layouts.save();
        ctx.getSource().sendFeedback(Component.literal("KitSort: auto sort " + (on ? "on" : "off") + "."));
        return 1;
    }

    private static int sortWith(CommandContext<FabricClientCommandSource> ctx) {
        String name = StringArgumentType.getString(ctx, "layout").trim();
        Layouts.Layout l = Layouts.find(name);
        if (l == null) ctx.getSource().sendFeedback(Component.literal("KitSort: no layout '" + name + "'."));
        else ctx.getSource().sendFeedback(Sorter.sort(Minecraft.getInstance(), l));
        return 1;
    }

    static void sortNow(Minecraft mc) {
        if (mc.player == null) return;
        mc.player.displayClientMessage(Sorter.sort(mc, null), true);
    }
}
