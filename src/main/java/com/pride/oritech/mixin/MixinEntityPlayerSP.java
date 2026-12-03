package com.pride.oritech.mixin;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Oritech elytra jetpacks: the vanilla elytra checks in EntityPlayerSP also accept them (SRG names, remap = false). */
@Mixin(targets = "net.minecraft.client.entity.EntityPlayerSP", remap = false)
public abstract class MixinEntityPlayerSP {
    @Redirect(method = "func_70636_d()V", remap = false, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;func_77973_b()Lnet/minecraft/item/Item;"))
    private Item oritech$elytraItem(ItemStack s) { return com.pride.oritech.armor.ItemJetpack.asElytra(s); }

    @Redirect(method = "func_70636_d()V", remap = false, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemElytra;func_185069_d(Lnet/minecraft/item/ItemStack;)Z"))
    private boolean oritech$elytraUsable(ItemStack s) { return com.pride.oritech.armor.ItemJetpack.elytraUsable(s); }
}
