package com.shadowclaws.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureManager;
import com.shadowclaws.ShadowClawsMod;
import com.shadowclaws.ShadowParticles;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.*;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** One class, four behaviours: smoke wisp, blue glow, spinning shard, ground ripple. */
public class ShadowParticle extends TextureSheetParticle {
    enum Kind { WISP, GLOW, SHARD, RING, SLASH }

    // Additive blending: overlapping light gets brighter, like a real glow
    private static final ParticleRenderType ADDITIVE = new ParticleRenderType() {
        @Override
        public void begin(BufferBuilder builder, TextureManager textures) {
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            RenderSystem.setShaderTexture(0, TextureAtlas.LOCATION_PARTICLES);
            builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
        }

        @Override
        public void end(Tesselator tesselator) {
            tesselator.end();
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
        }
    };

    private final Kind kind;
    private final SpriteSet sprites;
    private final float baseSize, spin;

    ShadowParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz,
                   SpriteSet sprites, Kind kind) {
        super(level, x, y, z);
        this.kind = kind;
        this.sprites = sprites;
        xd = vx;
        yd = vy;
        zd = vz;
        spin = (random.nextFloat() - 0.5F) * 0.5F;
        switch (kind) {
            case WISP -> { lifetime = 14 + random.nextInt(14); baseSize = 0.18F + random.nextFloat() * 0.14F; gravity = -0.02F; friction = 0.9F; }
            case GLOW -> { lifetime = 10 + random.nextInt(12); baseSize = 0.07F + random.nextFloat() * 0.07F; gravity = -0.01F; friction = 0.88F; }
            case SHARD -> { lifetime = 18 + random.nextInt(14); baseSize = 0.12F + random.nextFloat() * 0.1F; gravity = 0.7F; friction = 0.96F; roll = oRoll = random.nextFloat() * 6.28F; }
            case SLASH -> { lifetime = 7; baseSize = 1.4F; gravity = 0; xd = yd = zd = 0; roll = oRoll = -0.55F; }
            default -> { lifetime = 18; baseSize = 6F; gravity = 0; xd = yd = zd = 0; }
        }
        quadSize = baseSize;
        hasPhysics = kind == Kind.SHARD;
        if (kind == Kind.RING && Minecraft.getInstance().player != null
                && Minecraft.getInstance().player.distanceToSqr(x, y, z) < 100) {
            ChaseCamera.shake(3F);
            PostFx.flash(20);
        }
        if (kind == Kind.RING) setSprite(sprites.get(0, 1));
        else setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        oRoll = roll;
        super.tick();
        if (removed) return;
        float life = age / (float) lifetime;
        if (kind == Kind.WISP || kind == Kind.GLOW) {
            // Gentle swirl so smoke and sparks curl instead of flying straight
            xd += Math.sin((y + age * 0.21) * 3) * 0.004;
            zd += Math.cos((x + age * 0.17) * 3) * 0.004;
        }
        if (kind == Kind.GLOW) {
            rCol = 0.6F + 0.4F * life;
            gCol = 1 - 0.7F * life;
        }
        if (kind == Kind.WISP) roll += spin * 0.3F;
        if (kind != Kind.RING) setSpriteFromAge(sprites);
        switch (kind) {
            case WISP -> { quadSize = baseSize * (1 + life); alpha = 1 - life * life; }
            case GLOW -> { quadSize = baseSize * (1 - life * 0.7F); }
            case SHARD -> { if (!onGround) roll += spin; alpha = Math.min(1, (1 - life) * 3); }
            case SLASH -> { quadSize = baseSize * (1 + life * 0.6F); alpha = 1 - life * life; }
            default -> {}
        }
    }

    @Override
    public void render(VertexConsumer out, Camera camera, float partial) {
        if (kind != Kind.RING) {
            super.render(out, camera, partial);
            return;
        }
        // Lies flat on the ground and spreads outwards
        float life = Math.min(1, (age + partial) / lifetime);
        float size = baseSize * (1 - (1 - life) * (1 - life) * (1 - life));
        float a = 1 - life * life;
        Vec3 cam = camera.getPosition();
        float px = (float) (x - cam.x), py = (float) (y - cam.y), pz = (float) (z - cam.z);
        float[][] corners = {
                {-1, -1, getU0(), getV0()}, {-1, 1, getU0(), getV1()},
                {1, 1, getU1(), getV1()}, {1, -1, getU1(), getV0()}};
        // Both windings, so it is visible from below as well
        for (int i = 0; i < 8; i++) {
            float[] c = corners[i < 4 ? i : 7 - i];
            out.vertex(px + c[0] * size, py, pz + c[1] * size).uv(c[2], c[3])
                    .color(1F, 1F, 1F, a).uv2(0xF000F0).endVertex();
        }
    }

    @Override
    protected int getLightColor(float partial) {
        return kind == Kind.GLOW || kind == Kind.SHARD || kind == Kind.SLASH ? 0xF000F0 : super.getLightColor(partial);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return kind == Kind.GLOW || kind == Kind.SLASH ? ADDITIVE : ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Mod.EventBusSubscriber(modid = ShadowClawsMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Providers {
        @SubscribeEvent
        public static void register(RegisterParticleProvidersEvent event) {
            event.registerSpriteSet(ShadowParticles.WISP.get(), s -> provider(s, Kind.WISP));
            event.registerSpriteSet(ShadowParticles.GLOW.get(), s -> provider(s, Kind.GLOW));
            event.registerSpriteSet(ShadowParticles.SHARD.get(), s -> provider(s, Kind.SHARD));
            event.registerSpriteSet(ShadowParticles.RING.get(), s -> provider(s, Kind.RING));
            event.registerSpriteSet(ShadowParticles.SLASH.get(), s -> provider(s, Kind.SLASH));
        }

        private static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites, Kind kind) {
            return (type, level, x, y, z, vx, vy, vz) ->
                    new ShadowParticle(level, x, y, z, vx, vy, vz, sprites, kind);
        }
    }
}
