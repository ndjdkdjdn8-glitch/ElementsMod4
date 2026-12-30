package com.shadowclaws.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.shadowclaws.Network;
import com.shadowclaws.ShadowClawsMod;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

public class Keys {
    static final KeyMapping CLAWS = new KeyMapping("key.shadowclaws.use", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "key.categories.shadowclaws");

    // Order matters: the index is the power id on the server
    static final KeyMapping[] POWERS = {
            key("wings", GLFW.GLFW_KEY_G), key("dragon", GLFW.GLFW_KEY_B),
            key("form", GLFW.GLFW_KEY_V), key("arise", GLFW.GLFW_KEY_X),
            key("first", GLFW.GLFW_KEY_Y), key("second", GLFW.GLFW_KEY_U), key("fuse", GLFW.GLFW_KEY_N),
            key("browse", GLFW.GLFW_KEY_Z), key("pick", GLFW.GLFW_KEY_C), key("hybrid", GLFW.GLFW_KEY_M)};

    static final KeyMapping CAMERA = key("camera", GLFW.GLFW_KEY_H);

    static final KeyMapping POSTFX = key("postfx", GLFW.GLFW_KEY_O);

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.shadowclaws." + name, KeyConflictContext.IN_GAME,
                InputConstants.Type.KEYSYM, code, "key.categories.shadowclaws");
    }

    @Mod.EventBusSubscriber(modid = ShadowClawsMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Registration {
        @SubscribeEvent
        public static void register(RegisterKeyMappingsEvent event) {
            event.register(CLAWS);
            event.register(CAMERA);
            event.register(POSTFX);
            for (KeyMapping key : POWERS) event.register(key);
        }
    }

    @Mod.EventBusSubscriber(modid = ShadowClawsMod.ID, value = Dist.CLIENT)
    public static class Input {
        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent event) {
            if (event.phase != TickEvent.Phase.END || Minecraft.getInstance().player == null) return;
            while (CLAWS.consumeClick()) Network.CHANNEL.sendToServer(new Network.UseClaws());
            while (CAMERA.consumeClick()) ChaseCamera.toggle();
            while (POSTFX.consumeClick()) PostFx.toggle();
            for (int i = 0; i < POWERS.length; i++) {
                while (POWERS[i].consumeClick()) Network.CHANNEL.sendToServer(new Network.Power(i));
            }
        }
    }
}
