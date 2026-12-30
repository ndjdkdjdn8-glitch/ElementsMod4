package com.shadowclaws.client;

import com.shadowclaws.ShadowClawsMod;
import com.shadowclaws.ShadowDragon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Bloom, violet grading and vignette while a shadow power is active. */
@Mod.EventBusSubscriber(modid = ShadowClawsMod.ID, value = Dist.CLIENT)
public class PostFx {
    private static final ResourceLocation EFFECT = new ResourceLocation(ShadowClawsMod.ID, "shaders/post/shadow.json");
    private static boolean enabled = true;
    private static int flash;

    /** Turns the effect on for a short moment, for example when something is sliced. */
    static void flash(int ticks) { flash = Math.max(flash, ticks); }

    static void toggle() {
        enabled = !enabled;
        if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.displayClientMessage(
                    Component.translatable("key.shadowclaws.postfx").append(enabled ? ": ON" : ": OFF"), true);
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.player == null || mc.isPaused()) return;
        if (flash > 0) flash--;
        boolean wanted = enabled && (flash > 0 || mc.player.getVehicle() instanceof ShadowDragon
                || ShadowTint.isTransformed(mc.player.getId()));
        PostChain current = mc.gameRenderer.currentEffect();
        boolean ours = current != null && current.getName().equals(EFFECT.toString());
        // Never replace an effect that belongs to the game or another mod
        if (wanted && current == null) mc.gameRenderer.loadEffect(EFFECT);
        else if (!wanted && ours) mc.gameRenderer.shutdownEffect();
    }
}
