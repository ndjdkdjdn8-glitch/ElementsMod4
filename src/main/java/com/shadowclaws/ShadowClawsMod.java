package com.shadowclaws;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(ShadowClawsMod.ID)
public class ShadowClawsMod {
    public static final String ID = "shadowclaws";

    public ShadowClawsMod() {
        Network.register();
        ShadowParticles.TYPES.register(FMLJavaModLoadingContext.get().getModEventBus());
        ShadowDragon.TYPES.register(FMLJavaModLoadingContext.get().getModEventBus());
    }
}
