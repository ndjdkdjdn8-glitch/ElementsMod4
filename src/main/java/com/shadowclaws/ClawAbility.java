package com.shadowclaws;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public class ClawAbility {
    // Tune these to change the feel of the ability
    static final float DAMAGE = Float.MAX_VALUE; // one hit cuts any creature
    static final double RANGE = 4.5;
    static final int COOLDOWN_TICKS = 40;

    private static final String KEY = "shadowclaws_ready_at";

    public static void use(ServerPlayer player) {
        if (player.isSpectator() || !player.isAlive()) return;
        ServerLevel level = player.serverLevel();
        long now = level.getServer().getTickCount();
        long readyAt = player.getPersistentData().getLong(KEY);
        // readyAt far in the future means it was saved before a server restart
        if (now < readyAt && readyAt - now <= COOLDOWN_TICKS) return;
        player.getPersistentData().putLong(KEY, now + COOLDOWN_TICKS);

        player.swing(InteractionHand.MAIN_HAND, true);
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0F, 0.6F);
        level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_1, SoundSource.PLAYERS, 0.5F, 1.8F);
        drawSlashes(level, player);

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(RANGE), e -> e != player && e.isAlive() && !(e instanceof ArmorStand)
                        && !(e instanceof ShadowDragon) && !Powers.isShadow(e))) {
            Vec3 to = target.getBoundingBox().getCenter().subtract(eye);
            if (to.length() > RANGE || to.normalize().dot(look) < 0.5) continue;
            if (!player.hasLineOfSight(target) || player.isAlliedTo(target)) continue;
            if (target.hurt(level.damageSources().playerAttack(player), target instanceof Player ? 12.0F : DAMAGE)
                    && target.isDeadOrDying() && !(target instanceof Player)) {
                Network.sendSlice(target, player.getYRot());
            }
        }
    }

    private static void drawSlashes(ServerLevel level, ServerPlayer player) {
        Vec3 look = player.getLookAngle();
        double yaw = Math.toRadians(player.getYRot());
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 up = right.cross(look).normalize();
        Vec3 center = player.getEyePosition().add(look.scale(2.0)).add(0, -0.3, 0);
        for (int claw = -1; claw <= 1; claw++) {
            Vec3 arc = center.add(up.scale(claw * 0.45));
            level.sendParticles(ShadowParticles.SLASH.get(), arc.x, arc.y, arc.z, 1, 0, 0, 0, 0);
            for (int i = -8; i <= 8; i++) {
                double t = i / 8.0;
                Vec3 p = center.add(right.scale(t * 1.3))
                        .add(up.scale(-t * 0.8 + claw * 0.4))
                        .add(look.scale(-t * t * 0.5));
                level.sendParticles(ShadowParticles.WISP.get(), p.x, p.y, p.z, 1, 0, 0, 0, 0);
                if (i % 3 == 0) level.sendParticles(ShadowParticles.GLOW.get(), p.x, p.y, p.z, 1, 0, 0, 0, 0);
            }
        }
    }
}
