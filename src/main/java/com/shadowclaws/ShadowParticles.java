package com.shadowclaws;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ShadowParticles {
    public static final DeferredRegister<ParticleType<?>> TYPES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, ShadowClawsMod.ID);

    public static final RegistryObject<SimpleParticleType> WISP = add("shadow_wisp");
    public static final RegistryObject<SimpleParticleType> GLOW = add("shadow_glow");
    public static final RegistryObject<SimpleParticleType> SHARD = add("shadow_shard");
    public static final RegistryObject<SimpleParticleType> RING = add("shadow_ring");

    public static final RegistryObject<SimpleParticleType> SLASH = add("shadow_slash");

    private static RegistryObject<SimpleParticleType> add(String name) {
        return TYPES.register(name, () -> new SimpleParticleType(true));
    }
}
