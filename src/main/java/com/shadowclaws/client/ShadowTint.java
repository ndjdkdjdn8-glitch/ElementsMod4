package com.shadowclaws.client;

import com.shadowclaws.ShadowParticles;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.shadowclaws.Hybrid;
import com.shadowclaws.Powers;
import net.minecraft.core.particles.DustParticleOptions;
import org.joml.Vector3f;
import com.shadowclaws.ShadowClawsMod;
import com.shadowclaws.ShadowDragon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.PhantomRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/** Draws shadows, the dragon and transformed players almost black with a blue tone. */
@Mod.EventBusSubscriber(modid = ShadowClawsMod.ID, value = Dist.CLIENT)
public class ShadowTint {
    private static final Map<Integer, Integer> forms = new HashMap<>();
    private static boolean drawing;

    static boolean isTransformed(int entityId) { return forms.containsKey(entityId); }

    public static void setForm(int entityId, int ticks) { forms.put(entityId, ticks); }

    @SuppressWarnings("unchecked")
    @SubscribeEvent
    public static void render(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity e = event.getEntity();
        if (drawing || !(e instanceof ShadowDragon || Powers.isShadow(e) || forms.containsKey(e.getId()))) return;
        event.setCanceled(true);
        MultiBufferSource source = event.getMultiBufferSource();
        // The fused golem's eyes keep their own colour
        MultiBufferSource dark = type -> type == HybridEyes.EYES || type == HybridEyes.ARMOR ? source.getBuffer(type) : new Dark(source.getBuffer(type));
        drawing = true;
        try {
            ((LivingEntityRenderer<LivingEntity, ?>) event.getRenderer()).render(e, e.getViewYRot(event.getPartialTick()),
                    event.getPartialTick(), event.getPoseStack(), dark, event.getPackedLight());
        } finally {
            drawing = false;
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        if (mc.level == null) {
            forms.clear();
            return;
        }
        // Purple eyes for any fusion that has the enderman's power
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof LivingEntity living) || e.tickCount % 2 != 0
                    || !Hybrid.traits(e).contains("BLINK")) continue;
            double yaw = Math.toRadians(living.yBodyRot);
            double front = e.getBbWidth() * 0.45, apart = 0.14;
            for (int side = -1; side <= 1; side += 2) {
                mc.level.addParticle(new DustParticleOptions(new Vector3f(0.7F, 0.1F, 1F), 0.6F),
                        e.getX() - Math.sin(yaw) * front + Math.cos(yaw) * apart * side, e.getEyeY(),
                        e.getZ() + Math.cos(yaw) * front + Math.sin(yaw) * apart * side, 0, 0, 0);
            }
        }
        forms.entrySet().removeIf(f -> f.setValue(f.getValue() - 1) <= 1);
        for (int id : forms.keySet()) {
            Entity e = mc.level.getEntity(id);
            if (e == null || e == mc.player && mc.options.getCameraType().isFirstPerson()) continue;
            mc.level.addParticle(ShadowParticles.WISP.get(), e.getRandomX(0.6), e.getRandomY(), e.getRandomZ(0.6), 0, 0.02, 0);
            mc.level.addParticle(ShadowParticles.GLOW.get(), e.getRandomX(0.6), e.getRandomY(), e.getRandomZ(0.6), 0, 0.01, 0);
        }
    }

    private record Dark(VertexConsumer out) implements VertexConsumer {
        public VertexConsumer vertex(double x, double y, double z) { out.vertex(x, y, z); return this; }
        public VertexConsumer color(int r, int g, int b, int a) { out.color(r / 10, g / 8, b / 4, a); return this; }
        public VertexConsumer uv(float u, float v) { out.uv(u, v); return this; }
        public VertexConsumer overlayCoords(int u, int v) { out.overlayCoords(u, v); return this; }
        public VertexConsumer uv2(int u, int v) { out.uv2(u, v); return this; }
        public VertexConsumer normal(float x, float y, float z) { out.normal(x, y, z); return this; }
        public void endVertex() { out.endVertex(); }
        public void defaultColor(int r, int g, int b, int a) { out.defaultColor(r, g, b, a); }
        public void unsetDefaultColor() { out.unsetDefaultColor(); }
    }

    @Mod.EventBusSubscriber(modid = ShadowClawsMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Renderers {
        @SubscribeEvent
        public static void register(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(ShadowDragon.TYPE.get(), PhantomRenderer::new);
        }
    }
}
