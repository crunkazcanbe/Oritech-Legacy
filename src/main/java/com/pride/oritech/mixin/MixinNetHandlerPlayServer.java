package com.pride.oritech.mixin;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Oritech elytra jetpacks: the vanilla elytra checks in NetHandlerPlayServer also accept them (SRG names, remap = false). */
@Mixin(targets = "net.minecraft.network.NetHandlerPlayServer", remap = false)
public abstract class MixinNetHandlerPlayServer {
    @Redirect(method = "func_147357_a(Lnet/minecraft/network/play/client/CPacketEntityAction;)V", remap = false, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;func_77973_b()Lnet/minecraft/item/Item;"))
    private Item oritech$elytraItem(ItemStack s) { return com.pride.oritech.armor.ItemJetpack.asElytra(s); }

    @Redirect(method = "func_147357_a(Lnet/minecraft/network/play/client/CPacketEntityAction;)V", remap = false, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemElytra;func_185069_d(Lnet/minecraft/item/ItemStack;)Z"))
    private boolean oritech$elytraUsable(ItemStack s) { return com.pride.oritech.armor.ItemJetpack.elytraUsable(s); }
}
