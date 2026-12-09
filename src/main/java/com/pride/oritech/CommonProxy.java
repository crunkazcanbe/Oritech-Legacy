package com.pride.oritech;

public class CommonProxy {
    public void preInit() {}
    public void init() {}
    public void onItemsRegistered() {}
    /** client only: accelerator status / trail */
    public void accelMessage(AccelMessage m) {}
    /** client only: augment movement effects + ore finder for the local player */
    public void augmentClientTick(net.minecraft.entity.player.EntityPlayer p) {}
    /** client only: jetpack flight */
    /** client only: wrench used in the air - grab a power pole cable (zipline) */
    public boolean zipline(net.minecraft.entity.player.EntityPlayer p) { return false; }
    public void jetpackTick(net.minecraft.entity.player.EntityPlayer p, net.minecraft.item.ItemStack s, com.pride.oritech.armor.ItemJetpack j) {}
}
