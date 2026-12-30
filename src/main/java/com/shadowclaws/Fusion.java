package com.shadowclaws;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** Every creature you kill teaches one ability. Pick two and use them as one. */
@Mod.EventBusSubscriber(modid = ShadowClawsMod.ID)
public class Fusion {
    enum Trait {
        // Order matters: BLINK runs first so the second ability happens where you land
        BLINK("الانتقال"), BOOM("الانفجار"), ARROWS("السهام"), FIRE("النار"), POISON("السم"),
        FREEZE("التجميد"), SONIC("الصرخة"), LAUNCH("القذف"), JUMP("القفزة"), SPEED("السرعة"),
        FEATHER("الريشة"), VITALITY("الحيوية"), STRENGTH("القوة"), ARMOR("الدرع"), WATER("الماء"),
        INVISIBLE("الاختفاء"), HASTE("الحفر السريع"), CLEANSE("التطهير"), WITHER("الذبول"), FANGS("الأنياب");

        final String title;

        Trait(String title) { this.title = title; }
    }

    private static final String KNOWN = "sc_traits", FIRST = "sc_first", SECOND = "sc_second", READY = "sc_fuse_at";
    private static final int COOLDOWN = 60;

    static Trait traitOf(EntityType<?> t) {
        if (t == EntityType.ENDERMAN || t == EntityType.ENDERMITE || t == EntityType.SHULKER) return Trait.BLINK;
        if (t == EntityType.CREEPER || t == EntityType.WITHER) return Trait.BOOM;
        if (t == EntityType.SKELETON || t == EntityType.PILLAGER || t == EntityType.PIGLIN) return Trait.ARROWS;
        if (t == EntityType.BLAZE || t == EntityType.GHAST || t == EntityType.MAGMA_CUBE
                || t == EntityType.ZOMBIFIED_PIGLIN) return Trait.FIRE;
        if (t == EntityType.SPIDER || t == EntityType.CAVE_SPIDER || t == EntityType.WITCH
                || t == EntityType.BEE || t == EntityType.PUFFERFISH) return Trait.POISON;
        if (t == EntityType.STRAY || t == EntityType.SNOW_GOLEM || t == EntityType.POLAR_BEAR) return Trait.FREEZE;
        if (t == EntityType.WARDEN || t == EntityType.GUARDIAN || t == EntityType.ELDER_GUARDIAN) return Trait.SONIC;
        if (t == EntityType.IRON_GOLEM || t == EntityType.RAVAGER || t == EntityType.HOGLIN
                || t == EntityType.GOAT) return Trait.LAUNCH;
        if (t == EntityType.SLIME || t == EntityType.RABBIT || t == EntityType.FROG) return Trait.JUMP;
        if (t == EntityType.HORSE || t == EntityType.WOLF || t == EntityType.FOX || t == EntityType.OCELOT) return Trait.SPEED;
        if (t == EntityType.CHICKEN || t == EntityType.PHANTOM || t == EntityType.PARROT
                || t == EntityType.BAT || t == EntityType.VEX) return Trait.FEATHER;
        if (t == EntityType.ZOMBIE || t == EntityType.HUSK || t == EntityType.ZOMBIE_VILLAGER || t == EntityType.GIANT || t == EntityType.VINDICATOR || t == EntityType.PIGLIN_BRUTE || t == EntityType.ZOGLIN) return Trait.STRENGTH;
        if (t == EntityType.TURTLE) return Trait.ARMOR;
        if (t == EntityType.DROWNED || t == EntityType.COD || t == EntityType.SALMON || t == EntityType.TROPICAL_FISH || t == EntityType.TADPOLE || t == EntityType.DOLPHIN || t == EntityType.SQUID || t == EntityType.GLOW_SQUID || t == EntityType.AXOLOTL) return Trait.WATER;
        if (t == EntityType.CAT || t == EntityType.ILLUSIONER || t == EntityType.ALLAY) return Trait.INVISIBLE;
        if (t == EntityType.SILVERFISH || t == EntityType.VILLAGER || t == EntityType.WANDERING_TRADER || t == EntityType.SNIFFER) return Trait.HASTE;
        if (t == EntityType.COW || t == EntityType.MOOSHROOM) return Trait.CLEANSE;
        if (t == EntityType.WITHER_SKELETON) return Trait.WITHER;
        if (t == EntityType.EVOKER) return Trait.FANGS;
        if (t == EntityType.DONKEY || t == EntityType.MULE || t == EntityType.CAMEL || t == EntityType.SKELETON_HORSE || t == EntityType.ZOMBIE_HORSE) return Trait.SPEED;
        if (t == EntityType.STRIDER) return Trait.FIRE;
        if (t == EntityType.LLAMA || t == EntityType.TRADER_LLAMA || t == EntityType.PANDA) return Trait.LAUNCH;
        return Trait.VITALITY; // pig, sheep and creatures from other mods
    }

    static void learn(ServerPlayer p, EntityType<?> type) {
        Trait trait = traitOf(type);
        int known = p.getPersistentData().getInt(KNOWN);
        if ((known & 1 << trait.ordinal()) != 0) return;
        p.getPersistentData().putInt(KNOWN, known | 1 << trait.ordinal());
        p.sendSystemMessage(Component.literal("قدرة جديدة: " + trait.title));
    }

    private static List<Trait> known(ServerPlayer p) {
        List<Trait> list = new ArrayList<>();
        int bits = p.getPersistentData().getInt(KNOWN);
        for (Trait t : Trait.values()) if ((bits & 1 << t.ordinal()) != 0) list.add(t);
        return list;
    }

    private static Trait selected(ServerPlayer p, String slot) {
        List<Trait> list = known(p);
        return list.isEmpty() ? null : list.get(p.getPersistentData().getInt(slot) % list.size());
    }

    static void cycle(ServerPlayer p, boolean first) {
        String slot = first ? FIRST : SECOND;
        List<Trait> list = known(p);
        if (list.isEmpty()) {
            p.displayClientMessage(Component.literal("اقتل كائنًا لتأخذ قدرته"), true);
            return;
        }
        p.getPersistentData().putInt(slot, (p.getPersistentData().getInt(slot) + 1) % list.size());
        p.displayClientMessage(Component.literal(selected(p, FIRST).title + " + " + selected(p, SECOND).title), true);
    }

    static void use(ServerPlayer p) {
        Trait a = selected(p, FIRST), b = selected(p, SECOND);
        if (a == null) return;
        long now = p.level().getGameTime();
        long readyAt = p.getPersistentData().getLong(READY);
        if (now < readyAt && readyAt - now <= COOLDOWN) return;
        p.getPersistentData().putLong(READY, now + COOLDOWN);

        // Arrows absorb the other ability and carry it to the target
        if (a == Trait.ARROWS || b == Trait.ARROWS) {
            Trait other = a == Trait.ARROWS ? b : a;
            boolean carried = other == Trait.BOOM || other == Trait.FIRE || other == Trait.POISON || other == Trait.FREEZE
                    || other == Trait.WITHER;
            if (!carried && other != Trait.ARROWS) run(p, other);
            arrows(p, carried ? other : null);
        } else {
            Trait low = a.ordinal() <= b.ordinal() ? a : b;
            Trait high = low == a ? b : a;
            run(p, low);
            if (high != low) run(p, high);
        }
        p.serverLevel().sendParticles(ShadowParticles.RING.get(), p.getX(), p.getY() + 0.05, p.getZ(), 1, 0, 0, 0, 0);
        p.serverLevel().playSound(null, p.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1, 0.8F);
        p.displayClientMessage(Component.literal(a == b ? a.title : a.title + " + " + b.title), true);
    }

    private static void arrows(ServerPlayer p, Trait carried) {
        for (int i = -2; i <= 2; i++) {
            Arrow arrow = new Arrow(p.level(), p);
            arrow.shootFromRotation(p, p.getXRot(), p.getYRot() + i * 6, 0, 2.5F, 0.5F);
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            if (carried == Trait.FIRE) arrow.setSecondsOnFire(100);
            if (carried != null) arrow.getPersistentData().putString("sc_carry", carried.name());
            p.level().addFreshEntity(arrow);
        }
    }

    @SubscribeEvent
    public static void arrowHit(ProjectileImpactEvent event) {
        var shot = event.getProjectile();
        String carry = shot.getPersistentData().getString("sc_carry");
        if (carry.isEmpty() || shot.level().isClientSide || !(shot.getOwner() instanceof ServerPlayer p)) return;
        shot.getPersistentData().remove("sc_carry");
        Vec3 at = event.getRayTraceResult().getLocation();
        if (carry.equals("BOOM")) {
            shot.level().explode(p, at.x, at.y, at.z, 2.5F, Level.ExplosionInteraction.NONE);
        } else if (carry.equals("POISON")) {
            affect(p, at, 3, MobEffects.POISON);
        } else if (carry.equals("WITHER")) {
            affect(p, at, 3, MobEffects.WITHER);
        } else if (carry.equals("FREEZE")) {
            affect(p, at, 3, MobEffects.MOVEMENT_SLOWDOWN);
        }
    }

    private static List<LivingEntity> enemies(ServerPlayer p, AABB box) {
        return p.level().getEntitiesOfClass(LivingEntity.class, box, e -> e != p && e.isAlive()
                && !(e instanceof Player) && !(e instanceof ShadowDragon) && !Powers.isShadow(e) && !p.isAlliedTo(e));
    }

    private static void affect(ServerPlayer p, Vec3 at, double radius, MobEffect effect) {
        for (LivingEntity e : enemies(p, new AABB(at, at).inflate(radius))) {
            e.addEffect(new MobEffectInstance(effect, 160, effect == MobEffects.MOVEMENT_SLOWDOWN ? 4 : 1), p);
            if (effect == MobEffects.MOVEMENT_SLOWDOWN) e.setTicksFrozen(300);
        }
        ((ServerLevel) p.level()).sendParticles(ShadowParticles.GLOW.get(), at.x, at.y + 0.5, at.z, 60, radius / 3, 0.4, radius / 3, 0.02);
    }

    /** The point the player is looking at, up to a distance. */
    private static Vec3 aim(ServerPlayer p, double distance) {
        Vec3 from = p.getEyePosition();
        HitResult hit = p.level().clip(new ClipContext(from, from.add(p.getLookAngle().scale(distance)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
        return hit.getLocation();
    }

    private static void effect(ServerPlayer p, MobEffect effect, int ticks, int level) {
        p.addEffect(new MobEffectInstance(effect, ticks, level));
    }

    private static void run(ServerPlayer p, Trait trait) {
        ServerLevel level = p.serverLevel();
        Vec3 look = p.getLookAngle();
        switch (trait) {
            case BLINK -> {
                Vec3 to = aim(p, 16).subtract(look.scale(0.8));
                if (level.noCollision(p, p.getBoundingBox().move(to.subtract(p.position())))) {
                    p.teleportTo(to.x, to.y, to.z);
                    p.fallDistance = 0;
                }
            }
            case BOOM -> {
                Vec3 at = aim(p, 8);
                level.explode(p, at.x, at.y, at.z, 3F, Level.ExplosionInteraction.NONE);
            }
            case ARROWS -> arrows(p, null);
            case FIRE -> {
                for (int i = -1; i <= 1; i++) {
                    Vec3 dir = look.yRot(i * 0.12F);
                    SmallFireball ball = new SmallFireball(level, p, dir.x, dir.y, dir.z);
                    ball.setPos(p.getX() + dir.x, p.getEyeY() + dir.y, p.getZ() + dir.z);
                    level.addFreshEntity(ball);
                }
            }
            case POISON -> affect(p, aim(p, 10), 4, MobEffects.POISON);
            case FREEZE -> affect(p, aim(p, 10), 4, MobEffects.MOVEMENT_SLOWDOWN);
            case SONIC -> {
                for (int d = 1; d <= 12; d++) {
                    Vec3 at = p.getEyePosition().add(look.scale(d));
                    level.sendParticles(ParticleTypes.SONIC_BOOM, at.x, at.y, at.z, 1, 0, 0, 0, 0);
                    for (LivingEntity e : enemies(p, new AABB(at, at).inflate(1))) {
                        e.hurt(level.damageSources().sonicBoom(p), 14);
                    }
                }
            }
            case LAUNCH -> {
                for (LivingEntity e : enemies(p, p.getBoundingBox().inflate(5))) {
                    e.hurt(level.damageSources().playerAttack(p), 6);
                    e.push(0, 1.1, 0);
                    e.hurtMarked = true;
                }
            }
            case JUMP -> {
                p.setDeltaMovement(look.x, 1.3, look.z);
                p.hurtMarked = true;
                effect(p, MobEffects.SLOW_FALLING, 80, 0);
            }
            case SPEED -> effect(p, MobEffects.MOVEMENT_SPEED, 200, 3);
            case FEATHER -> effect(p, MobEffects.SLOW_FALLING, 300, 0);
            case STRENGTH -> effect(p, MobEffects.DAMAGE_BOOST, 300, 1);
            case ARMOR -> effect(p, MobEffects.DAMAGE_RESISTANCE, 300, 2);
            case WATER -> {
                effect(p, MobEffects.WATER_BREATHING, 1200, 0);
                effect(p, MobEffects.DOLPHINS_GRACE, 1200, 0);
                effect(p, MobEffects.NIGHT_VISION, 1200, 0);
            }
            case INVISIBLE -> effect(p, MobEffects.INVISIBILITY, 300, 0);
            case HASTE -> effect(p, MobEffects.DIG_SPEED, 600, 2);
            case CLEANSE -> {
                p.getActiveEffects().stream().map(MobEffectInstance::getEffect)
                        .filter(e -> !e.isBeneficial()).toList().forEach(p::removeEffect);
                p.clearFire();
                p.heal(4);
            }
            case WITHER -> affect(p, aim(p, 10), 4, MobEffects.WITHER);
            case FANGS -> {
                Vec3 flat = new Vec3(look.x, 0, look.z).normalize();
                float yaw = (float) Math.atan2(flat.z, flat.x);
                for (int d = 2; d <= 10; d++) {
                    Vec3 at = p.position().add(flat.scale(d * 1.1));
                    level.addFreshEntity(new EvokerFangs(level, at.x, at.y, at.z, yaw, d, p));
                }
            }
            case VITALITY -> {
                p.heal(8);
                effect(p, MobEffects.ABSORPTION, 400, 1);
            }
        }
    }

    // Keep learned abilities after dying
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        for (String key : new String[]{KNOWN, FIRST, SECOND}) {
            event.getEntity().getPersistentData().putInt(key, event.getOriginal().getPersistentData().getInt(key));
        }
    }
}
