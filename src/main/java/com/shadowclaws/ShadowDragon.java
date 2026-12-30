package com.shadowclaws;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** A rideable giant winged shadow. Uses the phantom model until it gets its own. */
public class ShadowDragon extends Phantom {
    public static final DeferredRegister<EntityType<?>> TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ShadowClawsMod.ID);
    public static final RegistryObject<EntityType<ShadowDragon>> TYPE = TYPES.register("shadow_dragon",
            () -> EntityType.Builder.of(ShadowDragon::new, MobCategory.MISC)
                    .sized(0.9F, 0.5F).clientTrackingRange(10).noSave().build("shadow_dragon"));

    private int emptyTicks;

    public ShadowDragon(EntityType<? extends ShadowDragon> type, Level level) {
        super(type, level);
        this.moveControl = new MoveControl(this); // stop the phantom circling on its own
        setNoGravity(true);
    }

    @Override
    protected void registerGoals() {}

    @Override
    protected boolean isSunBurnTick() { return false; }

    @Override
    protected boolean shouldDespawnInPeaceful() { return false; }

    @Override
    public boolean removeWhenFarAway(double distance) { return false; }

    @Override
    public LivingEntity getControllingPassenger() {
        return getFirstPassenger() instanceof Player player ? player : null;
    }

    @Override
    public void travel(Vec3 input) {
        if (getControllingPassenger() instanceof Player rider) {
            setYRot(rider.getYRot());
            yRotO = getYRot();
            setXRot(rider.getXRot() * 0.5F);
            yBodyRot = yHeadRot = getYRot();
            if (isControlledByLocalInstance()) {
                Vec3 side = Vec3.directionFromRotation(0, rider.getYRot() - 90);
                Vec3 motion = rider.getLookAngle().scale(rider.zza * 0.9).add(side.scale(rider.xxa * 0.3));
                setDeltaMovement(motion);
                move(MoverType.SELF, motion);
            }
        } else {
            setDeltaMovement(Vec3.ZERO);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;
        if (getFirstPassenger() instanceof Player rider) {
            rider.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, false, false));
            emptyTicks = 0;
        } else if (++emptyTicks > 10) {
            discard();
        }
    }

    @Mod.EventBusSubscriber(modid = ShadowClawsMod.ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Attribute {
        @SubscribeEvent
        public static void create(EntityAttributeCreationEvent event) {
            event.put(TYPE.get(), Mob.createMobAttributes()
                    .add(Attributes.MAX_HEALTH, 100).add(Attributes.ATTACK_DAMAGE, 6).build());
        }
    }
}
