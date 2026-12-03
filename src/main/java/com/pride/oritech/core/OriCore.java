package com.pride.oritech.core;

import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;

import java.util.Map;

/**
 * Registers oritech.mixins.json (elytra jetpacks fly like an elytra) when Mixin is present (Cleanroom / MixinBooter).
 * Without Mixin the mod still loads; the elytra jetpacks then only work as plain jetpacks.
 */
@IFMLLoadingPlugin.Name("Oritech Legacy")
@IFMLLoadingPlugin.MCVersion("1.12.2")
@IFMLLoadingPlugin.SortingIndex(1001)
public class OriCore implements IFMLLoadingPlugin {
    public static boolean mixins;

    public OriCore() {
        try {
            org.spongepowered.asm.mixin.Mixins.addConfiguration("oritech.mixins.json");
            mixins = true;
        } catch (Throwable t) {
            mixins = false;
        }
    }

    @Override public String[] getASMTransformerClass() { return new String[0]; }
    @Override public String getModContainerClass() { return null; }
    @Override public String getSetupClass() { return null; }
    @Override public void injectData(Map<String, Object> data) {}
    @Override public String getAccessTransformerClass() { return null; }
}
