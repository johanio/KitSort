package com.johan.kitsort.mixin;

import com.johan.kitsort.AutoSort;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Notices when the own player picks up an item, so that loot on the ground never starts the auto sort,
 * and the first inventory the server sends after joining.
 */
@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {
    @Inject(method = "handleTakeItemEntity", at = @At("HEAD"))
    private void kitsort$pickup(ClientboundTakeItemEntityPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isSameThread() && mc.player != null && packet.getPlayerId() == mc.player.getId()) AutoSort.pickedUp();
    }

    @Inject(method = "handleLogin", at = @At("TAIL"))
    private void kitsort$login(ClientboundLoginPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) AutoSort.joined();
    }

    @Inject(method = "handleContainerContent", at = @At("TAIL"))
    private void kitsort$content(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().isSameThread()) AutoSort.containerContent(packet.containerId());
    }
}
