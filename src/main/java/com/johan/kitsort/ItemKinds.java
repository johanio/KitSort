package com.johan.kitsort;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.TntBlock;

/**
 * Decides which items count as "the same kind" for a layout slot.
 * Swords, axes, pickaxes, shovels, hoes, spears and armor pieces match across materials,
 * every full building block counts as "blocks" (except respawn anchor, glowstone, obsidian and crying obsidian), potions match by item (normal/splash/lingering) and effect,
 * golden and enchanted golden apples are one kind. Everything else matches by item.
 */
public final class ItemKinds {
    private ItemKinds() {}

    /** Full blocks that only match themselves (crystal PvP), not any building block. */
    static final java.util.Set<String> OWN_KIND_BLOCKS = java.util.Set.of(
            "minecraft:respawn_anchor", "minecraft:glowstone", "minecraft:obsidian", "minecraft:crying_obsidian");

    /** The exact item id, e.g. "minecraft:diamond_sword". */
    public static String itemId(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /** The kind key used for matching, e.g. "sword", "blocks" or "minecraft:splash_potion#minecraft:strong_healing". */
    public static String kind(ItemStack stack) {
        if (stack.is(ItemTags.SWORDS)) return "sword";
        if (stack.is(ItemTags.AXES)) return "axe";
        if (stack.is(ItemTags.PICKAXES)) return "pickaxe";
        if (stack.is(ItemTags.SHOVELS)) return "shovel";
        if (stack.is(ItemTags.HOES)) return "hoe";
        if (stack.is(ItemTags.SPEARS)) return "spear";
        if (stack.is(ItemTags.HEAD_ARMOR)) return "helmet";
        if (stack.is(ItemTags.CHEST_ARMOR)) return "chestplate";
        if (stack.is(ItemTags.LEG_ARMOR)) return "leggings";
        if (stack.is(ItemTags.FOOT_ARMOR)) return "boots";
        if (stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE)) return "golden_apple";
        PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
        if (potion != null && potion.potion().isPresent()) {
            String effect = potion.potion().get().unwrapKey().map(k -> k.identifier().toString()).orElse("?");
            return itemId(stack) + "#" + effect;
        }
        if (isBuildingBlock(stack)) return "blocks";
        return itemId(stack);
    }

    /** A placeable full cube without a block entity (no chests, shulkers ...) and not TNT. */
    static boolean isBuildingBlock(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem bi)) return false;
        Block block = bi.getBlock();
        if (block instanceof EntityBlock || block instanceof TntBlock || OWN_KIND_BLOCKS.contains(itemId(stack))) return false;
        try {
            return block.defaultBlockState().isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** A readable name for a kind key, for the menu. */
    public static String label(String kind) {
        return switch (kind) {
            case "sword" -> "Any sword";
            case "axe" -> "Any axe";
            case "pickaxe" -> "Any pickaxe";
            case "shovel" -> "Any shovel";
            case "hoe" -> "Any hoe";
            case "spear" -> "Any spear";
            case "helmet" -> "Any helmet";
            case "chestplate" -> "Any chestplate";
            case "leggings" -> "Any leggings";
            case "boots" -> "Any boots";
            case "golden_apple" -> "Golden apple (also enchanted)";
            case "blocks" -> "Any building block";
            default -> null;
        };
    }
}
