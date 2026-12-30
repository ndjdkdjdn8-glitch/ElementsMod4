package com.shadowclaws;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/** Fuses two or three killed creatures into one strong shadow. */
@Mod.EventBusSubscriber(modid = ShadowClawsMod.ID)
public class Hybrid {
    public static final String NAME = "entity.shadowclaws.hybrid";
    static final String DAMAGE = "sc_damage";
    private static final String BODIES = "sc_bodies", CURSOR = "sc_cursor";
    private static final int LIFETIME = 2400;

    private static final Map<UUID, List<EntityType<?>>> picked = new HashMap<>();
    private static final Map<UUID, Mob> alive = new HashMap<>();

    /** The fused traits, readable on the client because they travel inside the name. */
    public static String traits(Entity e) {
        Component name = e.getCustomName();
        if (name != null && name.getContents() instanceof TranslatableContents t
                && NAME.equals(t.getKey()) && t.getArgs().length > 0) {
            Object arg = t.getArgs()[0];
            return arg instanceof Component c ? c.getString() : String.valueOf(arg);
        }
        return "";
    }

    private static List<String> bodies(ServerPlayer p) {
        String saved = p.getPersistentData().getString(BODIES);
        return saved.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(saved.split(",")));
    }

    static void collect(ServerPlayer p, EntityType<?> type) {
        List<String> list = bodies(p);
        String id = EntityType.getKey(type).toString();
        if (!list.contains(id)) {
            list.add(id);
            p.getPersistentData().putString(BODIES, String.join(",", list));
        }
    }

    private static EntityType<?> highlighted(ServerPlayer p) {
        List<String> list = bodies(p);
        if (list.isEmpty()) return null;
        return EntityType.byString(list.get(p.getPersistentData().getInt(CURSOR) % list.size())).orElse(null);
    }

    private static void say(ServerPlayer p, Component text) {
        p.displayClientMessage(text, true);
    }

    private static Component selection(ServerPlayer p) {
        var text = Component.literal("الدمج:");
        for (EntityType<?> t : picked.getOrDefault(p.getUUID(), List.of())) {
            text.append(" [").append(t.getDescription()).append("]");
        }
        return text;
    }

    static void browse(ServerPlayer p) {
        List<String> list = bodies(p);
        if (list.isEmpty()) {
            say(p, Component.literal("اقتل كائنًا أولًا"));
            return;
        }
        p.getPersistentData().putInt(CURSOR, (p.getPersistentData().getInt(CURSOR) + 1) % list.size());
        EntityType<?> type = highlighted(p);
        if (type != null) say(p, Component.literal("< ").append(type.getDescription()).append(" >  ").append(selection(p)));
    }

    static void pick(ServerPlayer p) {
        EntityType<?> type = highlighted(p);
        if (type == null) return;
        List<EntityType<?>> list = picked.computeIfAbsent(p.getUUID(), k -> new ArrayList<>());
        // Picking a chosen creature again removes it
        if (!list.remove(type)) {
            if (list.size() == 3) list.remove(0);
            list.add(type);
        }
        say(p, selection(p));
    }

    static void create(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        List<EntityType<?>> parts = picked.getOrDefault(p.getUUID(), List.of());
        Mob old = alive.get(p.getUUID());
        boolean oldAlive = old != null && old.isAlive() && old.level() == level;

        // Nothing new picked: send the existing fusion to where you are looking
        if (parts.size() < 2) {
            if (oldAlive && traits(old).contains("BLINK")) {
                Vec3 from = p.getEyePosition();
                Vec3 to = level.clip(new ClipContext(from, from.add(p.getLookAngle().scale(64)),
                        ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getLocation();
                blink(old, to);
            } else {
                say(p, Component.literal("اختر كائنين أو ثلاثة: Z ثم C"));
            }
            return;
        }

        // The toughest creature gives the body
        Mob body = null;
        double health = 0, damage = 0;
        Set<String> traits = new LinkedHashSet<>();
        for (EntityType<?> type : parts) {
            if (!(type.create(level) instanceof Mob mob)) continue;
            health += mob.getMaxHealth();
            AttributeInstance attack = mob.getAttribute(Attributes.ATTACK_DAMAGE);
            damage += attack != null ? attack.getValue() : 3;
            traits.add(Fusion.traitOf(type).name());
            if (body == null || mob.getMaxHealth() > body.getMaxHealth()) body = mob;
        }
        if (body == null) return;
        if (oldAlive) old.discard();

        Powers.prepare(body, p, LIFETIME);
        body.setCustomName(Component.translatable(NAME, String.join(",", traits)));
        AttributeInstance max = body.getAttribute(Attributes.MAX_HEALTH);
        if (max != null) max.setBaseValue(Math.min(500, health * 1.5));
        body.setHealth(body.getMaxHealth());
        body.getPersistentData().putFloat(DAMAGE, (float) Math.min(40, damage * 1.3));
        level.addFreshEntity(body);
        alive.put(p.getUUID(), body);
        picked.remove(p.getUUID());

        level.sendParticles(ShadowParticles.WISP.get(), body.getX(), body.getY() + 1, body.getZ(), 150, 0.8, 1, 0.8, 0.05);
        level.sendParticles(ShadowParticles.RING.get(), body.getX(), body.getY() + 0.05, body.getZ(), 1, 0, 0, 0, 0);
        level.playSound(null, body.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.7F, 1.4F);
        say(p, Component.literal("FUSION"));
    }

    private static void blink(Mob mob, Vec3 to) {
        ServerLevel level = (ServerLevel) mob.level();
        if (!level.noCollision(mob, mob.getBoundingBox().move(to.subtract(mob.position())))) return;
        level.sendParticles(ShadowParticles.WISP.get(), mob.getX(), mob.getY() + 1, mob.getZ(), 40, 0.4, 0.8, 0.4, 0.02);
        mob.teleportTo(to.x, to.y, to.z);
        level.sendParticles(ShadowParticles.WISP.get(), to.x, to.y + 1, to.z, 40, 0.4, 0.8, 0.4, 0.02);
        level.playSound(null, mob.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1, 1);
    }

    /** Extra powers of a fused shadow, called every tick while it has a target. */
    static void fight(Mob mob, LivingEntity target) {
        String traits = traits(mob);
        if (traits.isEmpty()) return;
        ServerLevel level = (ServerLevel) mob.level();
        double distance = mob.distanceTo(target);

        if (traits.contains("BLINK") && mob.tickCount % 30 == 0 && distance > 4) {
            blink(mob, target.position().add(target.getLookAngle().multiply(-1.5, 0, -1.5)));
        }
        if (traits.contains("ARROWS") && mob.tickCount % 30 == 10 && distance > 3) {
            Arrow arrow = new Arrow(level, mob);
            Vec3 aim = target.getEyePosition().subtract(arrow.position());
            arrow.shoot(aim.x, aim.y + aim.horizontalDistance() * 0.05, aim.z, 2.2F, 1);
            arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
            level.addFreshEntity(arrow);
        }
        if (traits.contains("BOOM") && mob.tickCount % 100 == 50 && distance < 6) {
            level.sendParticles(ShadowParticles.RING.get(), target.getX(), target.getY() + 0.1, target.getZ(), 1, 0, 0, 0, 0);
            level.playSound(null, target.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1, 1);
            target.hurt(level.damageSources().mobAttack(mob), 16);
        }
        if (traits.contains("SONIC") && mob.tickCount % 60 == 20) {
            target.hurt(level.damageSources().sonicBoom(mob), 12);
        }
        if (mob.tickCount % 20 == 0 && distance < 5) {
            if (traits.contains("FIRE")) target.setSecondsOnFire(5);
            if (traits.contains("POISON")) target.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1));
            if (traits.contains("FREEZE")) target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 3));
            if (traits.contains("LAUNCH")) {
                target.push(0, 0.9, 0);
                target.hurtMarked = true;
            }
        }
        if (traits.contains("VITALITY") && mob.tickCount % 20 == 0) mob.heal(3);
        if (mob.tickCount % 40 == 0) {
            if (traits.contains("ARMOR")) mob.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 2));
            if (traits.contains("INVISIBLE")) mob.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0));
            if (traits.contains("CLEANSE")) {
                mob.removeEffect(MobEffects.POISON);
                mob.removeEffect(MobEffects.WITHER);
                mob.clearFire();
            }
            if (traits.contains("WITHER") && distance < 5) target.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1));
        }
        if (traits.contains("STRENGTH") && mob.tickCount % 20 == 10 && distance < 4) {
            target.hurt(level.damageSources().mobAttack(mob), 8);
        }
        if (traits.contains("FANGS") && mob.tickCount % 50 == 25) {
            level.addFreshEntity(new EvokerFangs(level, target.getX(), target.getY(), target.getZ(), 0, 0, mob));
        }
    }

    // Keep the collection after dying
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        var from = event.getOriginal().getPersistentData();
        event.getEntity().getPersistentData().putString(BODIES, from.getString(BODIES));
    }
}
