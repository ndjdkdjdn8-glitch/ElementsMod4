package com.shadowclaws.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.shadowclaws.ShadowClawsMod;
import com.shadowclaws.ShadowParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

@Mod.EventBusSubscriber(modid = ShadowClawsMod.ID, value = Dist.CLIENT)
public class SliceEffects {
    private static final int PIECES = 4;
    private static final int LIFETIME = 40;

    private static final List<Effect> effects = new ArrayList<>();
    private static final Set<Integer> hidden = new HashSet<>();
    private static boolean capturing;

    private record Polygon(RenderType type, List<Slicer.Vertex> vertices) {}

    private static class Piece {
        final List<Polygon> polygons = new ArrayList<>();
        float cx, cy, cz, minY = Float.MAX_VALUE;
    }

    private static class Effect {
        int entityId, age;
        Vec3 origin;
        float[] normal;
        final Piece[] pieces = new Piece[PIECES];
    }

    public static void add(int entityId, float attackerYaw) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (!(mc.level.getEntity(entityId) instanceof LivingEntity entity)) return;

        // Take a clean snapshot: no red hurt tint and no death tilt
        int hurt = entity.hurtTime, death = entity.deathTime;
        entity.hurtTime = 0;
        entity.deathTime = 0;
        Recorder recorder = new Recorder();
        capturing = true;
        try {
            EntityRenderer<? super LivingEntity> renderer = mc.getEntityRenderDispatcher().getRenderer(entity);
            renderer.render(entity, entity.getYRot(), 1.0F, new PoseStack(), recorder,
                    mc.getEntityRenderDispatcher().getPackedLightCoords(entity, 1.0F));
        } finally {
            capturing = false;
            entity.hurtTime = hurt;
            entity.deathTime = death;
        }

        Effect effect = new Effect();
        effect.entityId = entityId;
        effect.origin = entity.position();
        // Diagonal cuts, tilted relative to the attacker's view
        double yaw = Math.toRadians(attackerYaw);
        Vec3 n = new Vec3(-Math.cos(yaw) * 0.55, 0.83, -Math.sin(yaw) * 0.55).normalize();
        effect.normal = new float[]{(float) n.x, (float) n.y, (float) n.z};

        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (Recorder.Buffer buffer : recorder.buffers.values()) {
            for (Slicer.Vertex v : buffer.vertices) {
                float d = v.dot(effect.normal);
                min = Math.min(min, d);
                max = Math.max(max, d);
            }
        }
        if (min >= max) return;

        float band = (max - min) / PIECES;
        for (int i = 0; i < PIECES; i++) {
            Piece piece = new Piece();
            float low = i == 0 ? min - 1 : min + band * i;
            float high = i == PIECES - 1 ? max + 1 : min + band * (i + 1);
            int count = 0;
            for (Map.Entry<RenderType, Recorder.Buffer> entry : recorder.buffers.entrySet()) {
                if (entry.getKey().mode() != VertexFormat.Mode.QUADS) continue;
                List<Slicer.Vertex> all = entry.getValue().vertices;
                for (int q = 0; q + 3 < all.size(); q += 4) {
                    List<Slicer.Vertex> cut = Slicer.slab(all.subList(q, q + 4), effect.normal, low, high);
                    if (cut.size() < 3) continue;
                    piece.polygons.add(new Polygon(entry.getKey(), cut));
                    for (Slicer.Vertex v : cut) {
                        piece.cx += v.x(); piece.cy += v.y(); piece.cz += v.z();
                        piece.minY = Math.min(piece.minY, v.y());
                        count++;
                    }
                }
            }
            if (count > 0) { piece.cx /= count; piece.cy /= count; piece.cz /= count; }
            effect.pieces[i] = piece;
        }
        effects.add(effect);
        for (int i = 0; i < 24; i++) {
            var random = entity.getRandom();
            mc.level.addParticle(i % 2 == 0 ? ShadowParticles.SHARD.get() : ShadowParticles.GLOW.get(),
                    entity.getRandomX(0.7), entity.getRandomY(), entity.getRandomZ(0.7),
                    random.nextGaussian() * 0.15, random.nextDouble() * 0.25, random.nextGaussian() * 0.15);
        }
        hidden.add(entityId);
        if (mc.player != null && mc.player.distanceTo(entity) < 12) {
            ChaseCamera.shake(2.2F);
            PostFx.flash(16);
        }
    }

    @SubscribeEvent
    public static void hideOriginal(RenderLivingEvent.Pre<?, ?> event) {
        Entity entity = event.getEntity();
        if (!capturing && hidden.contains(entity.getId())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) return;
        effects.removeIf(e -> ++e.age > LIFETIME);
        // Keep the mob hidden until the game has removed it
        hidden.removeIf(id -> mc.level == null || mc.level.getEntity(id) == null);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            effects.clear();
            hidden.clear();
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || effects.isEmpty()) return;
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        Set<RenderType> used = new LinkedHashSet<>();

        for (Effect effect : effects) {
            float t = effect.age + event.getPartialTick();
            float fly = Math.max(0, t - 3); // a short freeze sells the cut
            float shrink = Math.min(1, (LIFETIME - t) / 8F);
            if (shrink <= 0) continue;

            for (int i = 0; i < PIECES; i++) {
                Piece piece = effect.pieces[i];
                float side = i - (PIECES - 1) / 2F;
                float spread = side * 0.45F * (1 - (float) Math.exp(-fly / 6F));
                // Pieces fall but stop at the mob's feet level
                float y = Math.max(-piece.minY, spread * effect.normal[1] - 0.012F * fly * fly);

                pose.pushPose();
                pose.translate(effect.origin.x - camera.x, effect.origin.y - camera.y, effect.origin.z - camera.z);
                pose.translate(piece.cx + spread * effect.normal[0], piece.cy + y,
                        piece.cz + spread * effect.normal[2]);
                pose.mulPose(Axis.XP.rotationDegrees(side * Math.min(fly, 14) * 1.4F));
                pose.scale(shrink, shrink, shrink);
                pose.translate(-piece.cx, -piece.cy, -piece.cz);
                for (Polygon polygon : piece.polygons) {
                    draw(buffers.getBuffer(polygon.type()), pose.last(), polygon.vertices());
                    used.add(polygon.type());
                }
                pose.popPose();
            }
        }
        used.forEach(buffers::endBatch);
    }

    // Clipped polygons can have up to 6 corners, so emit them as a fan of quads
    private static void draw(VertexConsumer out, PoseStack.Pose pose, List<Slicer.Vertex> polygon) {
        for (int i = 1; i + 1 < polygon.size(); i += 2) {
            emit(out, pose, polygon.get(0));
            emit(out, pose, polygon.get(i));
            emit(out, pose, polygon.get(i + 1));
            emit(out, pose, polygon.get(Math.min(i + 2, polygon.size() - 1)));
        }
    }

    private static void emit(VertexConsumer out, PoseStack.Pose pose, Slicer.Vertex v) {
        out.vertex(pose.pose(), v.x(), v.y(), v.z())
                .color(v.r(), v.g(), v.b(), v.a())
                .uv(v.u(), v.v())
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(v.light())
                .normal(pose.normal(), v.nx(), v.ny(), v.nz())
                .endVertex();
    }
}
