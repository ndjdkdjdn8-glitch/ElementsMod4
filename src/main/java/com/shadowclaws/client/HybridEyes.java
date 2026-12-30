package com.shadowclaws.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.shadowclaws.Hybrid;
import com.shadowclaws.ShadowClawsMod;
import net.minecraft.client.model.IronGolemModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Glowing purple eyes on an iron golem fused with an enderman. */
public class HybridEyes extends RenderLayer<IronGolem, IronGolemModel<IronGolem>> {
    static final RenderType EYES = RenderType.eyes(
            new ResourceLocation(ShadowClawsMod.ID, "textures/entity/golem_eyes.png"));

    static final RenderType ARMOR = RenderType.entityCutoutNoCull(
            new ResourceLocation(ShadowClawsMod.ID, "textures/entity/golem_armor.png"));

    HybridEyes(RenderLayerParent<IronGolem, IronGolemModel<IronGolem>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, IronGolem golem, float limbSwing,
                       float limbAmount, float partial, float age, float headYaw, float headPitch) {
        if (Hybrid.traits(golem).isEmpty()) return;
        getParentModel().renderToBuffer(pose, buffers.getBuffer(ARMOR), light, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
        if (!Hybrid.traits(golem).contains("BLINK")) return;
        getParentModel().renderToBuffer(pose, buffers.getBuffer(EYES), 0xF000F0, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
    }

    @Mod.EventBusSubscriber(modid = ShadowClawsMod.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static class Layers {
        @SubscribeEvent
        public static void add(EntityRenderersEvent.AddLayers event) {
            LivingEntityRenderer<IronGolem, IronGolemModel<IronGolem>> renderer = event.getRenderer(EntityType.IRON_GOLEM);
            if (renderer != null) renderer.addLayer(new HybridEyes(renderer));
        }
    }
}
