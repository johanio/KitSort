package com.johan.kitsort.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    @Accessor("leftPos")
    int kitsort$leftPos();

    @Accessor("topPos")
    int kitsort$topPos();

    @Accessor("imageWidth")
    int kitsort$imageWidth();
}
