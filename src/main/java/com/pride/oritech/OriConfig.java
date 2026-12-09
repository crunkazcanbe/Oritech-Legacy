package com.pride.oritech;

import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.ConfigManager;
import net.minecraftforge.fml.client.event.ConfigChangedEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** config/oritech.cfg, also editable in game: Mods > Oritech Legacy > Config. */
@Config(modid = Oritech.MODID, name = "oritech")
@Mod.EventBusSubscriber(modid = Oritech.MODID)
public class OriConfig {
    @Config.Comment("Client visuals")
    public static Client client = new Client();
    @Config.Comment("World generation")
    public static World world = new World();

    public static class Client {
        @Config.Comment({"Play the unfold/assembly ('deploy') animation when a machine is placed or a multiblock is assembled.",
                "Off = machines go straight to their idle pose (more realistic). Working animations (arms, presses, fans) always play.",
                "Default OFF in the Pride pack (Oritech's own default is on)."})
        public boolean deployAnimations = false;
        @Config.Comment("Machines play the sounds baked into their animations (servos, presses, welding).")
        public boolean machineSounds = true;
    }

    public static class World {
        @Config.Comment("Nickel ore veins per chunk (y 8-64). 0 = off")
        public int nickelVeins = 8;
        @Config.Comment("Platinum ore veins per chunk (y 2-20, deep) and in the End. 0 = off")
        public int platinumVeins = 3;
        @Config.Comment("Uranium ore veins per chunk (y 2-24). 0 = off")
        public int uraniumVeins = 2;
        @Config.Comment("Copper ore veins per chunk (1.12 has no vanilla copper; set 0 if another mod gives copper)")
        public int copperVeins = 8;
        @Config.Comment("Oil springs: 1 in N chunks in the overworld (Oritech: 120), deserts get a second roll (1 in 350). 0 = off")
        public int oilSpringChance = 120;
        @Config.Comment("Oil springs show a small oil fountain on the surface (Oritech easyFindFeatures)")
        public boolean oilFountains = true;
        @Config.Comment({"Resource nodes (deep drill targets) at bedrock, under a surface boulder of ores: 1 in N chunks per kind.",
                "Oritech: common 350, other 380, rare 500. 0 = off"})
        public int nodeCommonChance = 350, nodeOtherChance = 380, nodeRareChance = 500;
    }

    @SubscribeEvent
    public static void onChange(ConfigChangedEvent.OnConfigChangedEvent e) {
        if (e.getModID().equals(Oritech.MODID)) ConfigManager.sync(Oritech.MODID, Config.Type.INSTANCE);
    }
}
