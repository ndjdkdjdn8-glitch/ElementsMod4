package com.shadowclaws.client;

import com.shadowclaws.ShadowClawsMod;
import com.shadowclaws.ShadowDragon;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.client.event.InputEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Field;

/** A smooth camera that trails behind the player while flying or riding the dragon. */
@Mod.EventBusSubscriber(modid = ShadowClawsMod.ID, value = Dist.CLIENT)
public class ChaseCamera {
    private static boolean manual, autoEnabled = true, active;
    private static CameraType previous;
    private static Vec3 offset;
    private static float roll;
    private static long lastFrame;
    private static float shake, speedBlend;
    private static double zoom = 1;

    static void shake(float strength) { shake = Math.max(shake, strength); }

    // Camera has exactly one Vec3 field (its position); found by type so it works obfuscated or not
    private static final Field POSITION = findPosition();

    private static Field findPosition() {
        for (Field field : Camera.class.getDeclaredFields()) {
            if (field.getType() == Vec3.class) {
                field.setAccessible(true);
                return field;
            }
        }
        return null;
    }

    private static boolean flying(LocalPlayer p) {
        return p.getVehicle() instanceof ShadowDragon
                || p.getAbilities().flying && !p.isCreative() && !p.isSpectator();
    }

    static void toggle() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        if (flying(p)) autoEnabled = !autoEnabled;
        else manual = !manual;
        boolean on = flying(p) ? autoEnabled : manual;
        p.displayClientMessage(Component.translatable("key.shadowclaws.camera")
                .append(on ? ": ON" : ": OFF"), true);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        shake *= 0.82F;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        boolean wanted = p != null && (flying(p) ? autoEnabled : manual);
        if (wanted == active) return;
        active = wanted;
        if (wanted) {
            previous = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            offset = null;
        } else if (previous != null) {
            mc.options.setCameraType(previous);
            previous = null;
        }
    }

    // Faster flight widens the view
    @SubscribeEvent
    public static void fov(ViewportEvent.ComputeFov event) {
        if (active) event.setFOV(event.getFOV() + speedBlend * 14);
    }

    // Alt + mouse wheel moves the camera closer or further
    @SubscribeEvent
    public static void scroll(InputEvent.MouseScrollingEvent event) {
        if (!active || !Screen.hasAltDown()) return;
        zoom = Mth.clamp(zoom - event.getScrollDelta() * 0.1, 0.5, 2);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void move(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        // Screen shake works in every view
        if (p != null && shake > 0.05F) {
            float time = (p.tickCount + (float) event.getPartialTick()) * 2.7F;
            event.setPitch(event.getPitch() + Mth.sin(time * 1.3F) * shake);
            event.setYaw(event.getYaw() + Mth.cos(time) * shake * 0.7F);
        }
        // Pressing F5 leaves the chase view until it is switched on again
        if (!active || p == null || POSITION == null
                || mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) return;

        float partial = (float) event.getPartialTick();
        long now = System.nanoTime();
        float seconds = Math.min(0.1F, (now - lastFrame) / 1.0e9F);
        lastFrame = now;

        boolean dragon = p.getVehicle() instanceof ShadowDragon;
        Entity moving = dragon ? p.getVehicle() : p;
        float speed = (float) Math.min(1, moving.position().subtract(moving.xOld, moving.yOld, moving.zOld).length());
        speedBlend = Mth.lerp(1 - (float) Math.exp(-4 * seconds), speedBlend, speed);
        double distance = ((dragon ? 11 : 6.5) + speedBlend * 3) * zoom;
        Vec3 focus = p.getEyePosition(partial);
        Vec3 look = p.getViewVector(partial);
        Vec3 goal = look.scale(-distance).add(0, dragon ? 3 : 1.4, 0);
        float follow = 1 - (float) Math.exp(-7 * seconds);
        offset = offset == null ? goal : offset.lerp(goal, follow);

        Vec3 target = focus.add(offset);
        HitResult hit = p.level().clip(new ClipContext(focus, target,
                ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
        if (hit.getType() != HitResult.Type.MISS) {
            target = focus.add(hit.getLocation().subtract(focus).scale(0.9));
        }
        try {
            POSITION.set(event.getCamera(), target);
        } catch (IllegalAccessException ignored) {
            return;
        }

        // Lean into turns
        float turn = Mth.wrapDegrees(p.getYRot() - p.yRotO);
        roll = Mth.lerp(follow, roll, Mth.clamp(turn * 0.8F, -12, 12));
        event.setRoll(event.getRoll() + roll);
    }
}
