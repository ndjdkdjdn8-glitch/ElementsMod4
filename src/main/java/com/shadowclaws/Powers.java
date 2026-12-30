package com.shadowclaws;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.*;

@Mod.EventBusSubscriber(modid = ShadowClawsMod.ID)
public class Powers {
    public static final String SHADOW_NAME = "entity.shadowclaws.shadow";
    private static final String OWNER = "sc_owner", LIFE = "sc_life";
    private static final String WINGS = "sc_wings", SLAM = "sc_slam", FORM_AT = "sc_form_at";
    private static final int FORM_TICKS = 400, MAX_SOULS = 5;

    private static final Map<UUID, Deque<EntityType<?>>> souls = new HashMap<>();

    static void use(ServerPlayer player, int id) {
        if (player.isSpectator() || !player.isAlive()) return;
        switch (id) {
            case 0 -> wings(player);
            case 1 -> dragon(player);
            case 2 -> form(player);
            case 3 -> arise(player);
            case 4 -> Fusion.cycle(player, true);
            case 5 -> Fusion.cycle(player, false);
            case 6 -> Fusion.use(player);
            case 7 -> Hybrid.browse(player);
            case 8 -> Hybrid.pick(player);
            case 9 -> Hybrid.create(player);
        }
    }

    private static void sound(ServerPlayer p, net.minecraft.sounds.SoundEvent s, float pitch) {
        p.serverLevel().playSound(null, p.blockPosition(), s, SoundSource.PLAYERS, 1.0F, pitch);
    }

    private static void burst(ServerLevel level, ParticleOptions type, Vec3 at, int count, double spread, double speed) {
        level.sendParticles(type, at.x, at.y, at.z, count, spread, spread, spread, speed);
    }

    private static void ring(ServerLevel level, Vec3 at, int count) {
        for (int i = 0; i < count; i++) {
            level.sendParticles(ShadowParticles.RING.get(), at.x, at.y + 0.05 + i * 0.03, at.z, 1, 0, 0, 0, 0);
        }
    }

    // ---- wings ----
    private static void wings(ServerPlayer p) {
        boolean on = p.getPersistentData().getBoolean(WINGS);
        setFlight(p, !on);
        if (on && !p.onGround()) {
            p.getPersistentData().putBoolean(SLAM, true);
            Vec3 look = p.getLookAngle();
            p.setDeltaMovement(look.x, -2.0, look.z);
            p.hurtMarked = true;
        }
        sound(p, SoundEvents.ENDER_DRAGON_FLAP, 1.0F);
    }

    private static void setFlight(ServerPlayer p, boolean on) {
        p.getPersistentData().putBoolean(WINGS, on);
        if (p.isCreative() || p.isSpectator()) return;
        p.getAbilities().mayfly = on;
        if (!on) p.getAbilities().flying = false;
        p.onUpdateAbilities();
    }

    private static void drawWings(ServerPlayer p, long time) {
        double yaw = Math.toRadians(p.yBodyRot);
        Vec3 back = new Vec3(Math.sin(yaw), 0, -Math.cos(yaw));
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        double flap = Math.sin(time * 0.3) * 0.35;
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 1; i <= 10; i++) {
                double t = i / 10.0;
                for (int feather = 0; feather < 4; feather++) {
                    Vec3 at = p.position().add(back.scale(0.45)).add(right.scale(side * t * 2.6))
                            .add(0, 1.3 + Math.sin(t * Math.PI * 0.7) * 0.8 + t * flap - feather * 0.22 * (1 - t * 0.5), 0);
                    burst(p.serverLevel(), feather == 0 ? ShadowParticles.GLOW.get() : ShadowParticles.WISP.get(),
                            at, 1, 0, 0);
                }
            }
        }
    }

    private static void slam(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(6, 2, 6),
                e -> e != p && !(e instanceof Player) && !(e instanceof ShadowDragon) && !isShadow(e))) {
            if (!p.isAlliedTo(e)) e.hurt(level.damageSources().playerAttack(p), 20);
        }
        for (int ray = 0; ray < 8; ray++) {
            double angle = ray * Math.PI / 4;
            for (double d = 0.5; d <= 6; d += 0.3) {
                double jitter = (p.getRandom().nextDouble() - 0.5) * 0.5;
                burst(level, ShadowParticles.GLOW.get(),
                        p.position().add(Math.cos(angle + jitter / d) * d, 0.15, Math.sin(angle + jitter / d) * d), 3, 0.05, 0);
            }
        }
        burst(level, ShadowParticles.WISP.get(), p.position(), 120, 1.5, 0.1);
        ring(level, p.position(), 3);
        sound(p, SoundEvents.GENERIC_EXPLODE, 0.7F);
    }

    // ---- dragon ----
    private static void dragon(ServerPlayer p) {
        if (p.getVehicle() instanceof ShadowDragon mount) {
            p.stopRiding();
            mount.discard();
            return;
        }
        ShadowDragon dragon = ShadowDragon.TYPE.get().create(p.serverLevel());
        if (dragon == null) return;
        dragon.moveTo(p.getX(), p.getY() + 1, p.getZ(), p.getYRot(), 0);
        dragon.setPhantomSize(14);
        p.serverLevel().addFreshEntity(dragon);
        p.stopRiding();
        p.startRiding(dragon, true);
        burst(p.serverLevel(), ShadowParticles.WISP.get(), dragon.position(), 150, 1.5, 0.05);
        ring(p.serverLevel(), p.position(), 1);
        sound(p, SoundEvents.ENDER_DRAGON_GROWL, 0.8F);
    }

    // ---- shadow form ----
    private static void form(ServerPlayer p) {
        long now = p.level().getGameTime();
        if (now - p.getPersistentData().getLong(FORM_AT) < FORM_TICKS * 2 && p.getPersistentData().contains(FORM_AT)) return;
        p.getPersistentData().putLong(FORM_AT, now);
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, FORM_TICKS, 1));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, FORM_TICKS, 1));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, FORM_TICKS, 1));
        p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, FORM_TICKS, 0));
        Network.CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p),
                new Network.Form(p.getId(), FORM_TICKS));
        burst(p.serverLevel(), ShadowParticles.WISP.get(), p.position().add(0, 1, 0), 100, 0.5, 0.05);
        ring(p.serverLevel(), p.position(), 1);
        sound(p, SoundEvents.WITHER_SPAWN, 1.6F);
    }

    // ---- arise ----
    @SubscribeEvent
    public static void kill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p)
                || !(event.getEntity() instanceof Mob victim)
                || victim instanceof ShadowDragon || victim instanceof EnderDragon || isShadow(victim)) return;
        Deque<EntityType<?>> list = souls.computeIfAbsent(p.getUUID(), k -> new ArrayDeque<>());
        list.add(victim.getType());
        if (list.size() > MAX_SOULS) list.removeFirst();
        Fusion.learn(p, victim.getType());
        Hybrid.collect(p, victim.getType());
        p.displayClientMessage(Component.literal("[X] ARISE  " + list.size() + "/" + MAX_SOULS), true);
    }

    private static void arise(ServerPlayer p) {
        Deque<EntityType<?>> list = souls.get(p.getUUID());
        if (list == null || list.isEmpty()) {
            p.displayClientMessage(Component.literal("..."), true);
            return;
        }
        ServerLevel level = p.serverLevel();
        int i = 0;
        for (EntityType<?> type : list) {
            if (!(type.create(level) instanceof Mob mob)) continue;
            double angle = Math.toRadians(p.getYRot() + 90 + (i++ - (list.size() - 1) / 2.0) * 30);
            mob.moveTo(p.getX() + Math.cos(angle) * 3, p.getY(), p.getZ() + Math.sin(angle) * 3, p.getYRot(), 0);
            prepare(mob, p, 1200);
            mob.setCustomName(Component.translatable(SHADOW_NAME));
            level.addFreshEntity(mob);
            burst(level, ShadowParticles.GLOW.get(), mob.position().add(0, 0.5, 0), 40, 0.4, 0.05);
            ring(level, mob.position(), 1);
        }
        list.clear();
        p.displayClientMessage(Component.literal("A R I S E"), true);
        sound(p, SoundEvents.SOUL_ESCAPE, 0.6F);
        sound(p, SoundEvents.WITHER_AMBIENT, 0.6F);
    }

    /** Turns a freshly created creature into a shadow that shadowTick controls. */
    static void prepare(Mob mob, ServerPlayer owner, int lifetime) {
        if (mob.position().equals(Vec3.ZERO)) mob.moveTo(owner.getX() + owner.getLookAngle().x * 3, owner.getY(),
                owner.getZ() + owner.getLookAngle().z * 3, owner.getYRot(), 0);
        mob.getPersistentData().putUUID(OWNER, owner.getUUID());
        mob.getPersistentData().putInt(LIFE, lifetime);
        // The game's own behaviour is switched off; shadowTick drives every kind of creature
        mob.setNoAi(true);
        mob.setSilent(true);
        mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 0, false, false));
    }

    /** Works on both sides because the custom name is synced. */
    public static boolean isShadow(Entity e) {
        Component name = e.getCustomName();
        return name != null && name.getContents() instanceof TranslatableContents t
                && (SHADOW_NAME.equals(t.getKey()) || Hybrid.NAME.equals(t.getKey()));
    }

    // ---- events ----
    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer p)) return;
        if (p.getPersistentData().getBoolean(SLAM) && (p.onGround() || p.isInWater())) {
            p.getPersistentData().remove(SLAM);
            p.fallDistance = 0;
            slam(p);
        }
        if (p.getPersistentData().getBoolean(WINGS) && p.tickCount % 3 == 0) drawWings(p, p.tickCount);
    }

    @SubscribeEvent
    public static void noFallDamage(LivingFallEvent event) {
        var data = event.getEntity().getPersistentData();
        if (data.getBoolean(WINGS) || data.getBoolean(SLAM)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) {
            p.getPersistentData().remove(FORM_AT);
            p.getPersistentData().remove(SLAM);
            if (p.getPersistentData().getBoolean(WINGS)) setFlight(p, false);
        }
    }

    @SubscribeEvent
    public static void shadowTick(LivingEvent.LivingTickEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide
                || !mob.getPersistentData().hasUUID(OWNER)) return;
        ServerLevel level = (ServerLevel) mob.level();
        Player owner = level.getPlayerByUUID(mob.getPersistentData().getUUID(OWNER));
        int life = mob.getPersistentData().getInt(LIFE) - 1;
        mob.getPersistentData().putInt(LIFE, life);
        if (owner == null || life <= 0) {
            burst(level, ShadowParticles.WISP.get(), mob.position().add(0, 1, 0), 30, 0.3, 0.02);
            mob.discard();
            return;
        }
        if (mob.tickCount % 4 == 0) burst(level, ShadowParticles.WISP.get(), mob.position().add(0, 1, 0), 3, 0.3, 0);
        if (mob.distanceToSqr(owner) > 576) mob.teleportTo(owner.getX(), owner.getY(), owner.getZ());

        // Who the owner is fighting comes first, then the closest hostile creature
        LivingEntity target = valid(mob, owner, owner.getLastHurtMob());
        if (target == null) target = valid(mob, owner, owner.getLastHurtByMob());
        if (target == null) {
            target = level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(12),
                            e -> e instanceof Enemy && valid(mob, owner, e) != null).stream()
                    .min(Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
        }

        boolean flies = mob instanceof FlyingMob || mob instanceof FlyingAnimal || mob instanceof Vex
                || mob instanceof Blaze || mob instanceof WitherBoss || mob instanceof Bat
                || mob instanceof WaterAnimal || mob instanceof Guardian
                || Hybrid.traits(mob).contains("FEATHER");
        Entity goal = target != null ? target : owner;
        Vec3 to = goal.position().subtract(mob.position());
        double reach = target != null ? mob.getBbWidth() / 2 + target.getBbWidth() / 2 + 1.0 : 3.5;
        Vec3 flat = new Vec3(to.x, 0, to.z);
        Vec3 step = flat.length() > reach ? flat.normalize().scale(0.28) : Vec3.ZERO;
        double fall = flies ? Math.max(-0.2, Math.min(0.2, to.y + 1)) : mob.onGround() ? -0.08 : Math.max(-0.8, mob.getDeltaMovement().y - 0.08);
        if (!flies && mob.horizontalCollision && step != Vec3.ZERO) fall = 0.42; // hop over blocks
        Vec3 motion = new Vec3(step.x, fall, step.z);
        mob.setDeltaMovement(motion);
        mob.move(MoverType.SELF, motion);
        mob.fallDistance = 0;

        if (flat.lengthSqr() > 0.01) {
            float yaw = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
            mob.setYRot(yaw);
            mob.yBodyRot = mob.yHeadRot = yaw;
        }
        if (target != null) Hybrid.fight(mob, target);
        if (target != null && mob.distanceTo(target) <= reach + 0.5 && mob.tickCount % 20 == 0) {
            mob.swing(InteractionHand.MAIN_HAND);
            float damage = Math.max(3, Math.min(15, mob.getMaxHealth() / 4));
            if (mob.getPersistentData().contains(Hybrid.DAMAGE)) damage = mob.getPersistentData().getFloat(Hybrid.DAMAGE);
            target.hurt(level.damageSources().mobAttack(mob), damage);
        }
    }

    private static LivingEntity valid(Mob shadow, Player owner, LivingEntity e) {
        return e != null && e != shadow && e.isAlive() && !(e instanceof Player) && !(e instanceof ShadowDragon)
                && !isShadow(e) && !owner.isAlliedTo(e) && shadow.distanceToSqr(e) < 400 ? e : null;
    }

    // Shadows saved with the world have lost their behaviour, so do not load them again
    @SubscribeEvent
    public static void join(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getPersistentData().hasUUID(OWNER)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void noDrops(LivingDropsEvent event) {
        if (isShadow(event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void noExperience(LivingExperienceDropEvent event) {
        if (isShadow(event.getEntity())) event.setCanceled(true);
    }
}
