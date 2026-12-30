package com.shadowclaws;

import com.shadowclaws.client.ShadowTint;
import com.shadowclaws.client.SliceEffects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Supplier;

public class Network {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ShadowClawsMod.ID, "main"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    public static void register() {
        CHANNEL.registerMessage(2, Power.class,
                (msg, buf) -> buf.writeByte(msg.id), buf -> new Power(buf.readByte()),
                Network::onPower, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(3, Form.class,
                (msg, buf) -> { buf.writeVarInt(msg.entityId); buf.writeVarInt(msg.ticks); },
                buf -> new Form(buf.readVarInt(), buf.readVarInt()),
                Network::onForm, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(0, UseClaws.class, (msg, buf) -> {}, buf -> new UseClaws(),
                Network::onUse, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, Slice.class,
                (msg, buf) -> { buf.writeVarInt(msg.entityId); buf.writeFloat(msg.yaw); },
                (FriendlyByteBuf buf) -> new Slice(buf.readVarInt(), buf.readFloat()),
                Network::onSlice, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public record UseClaws() {}

    public record Power(int id) {}

    public record Form(int entityId, int ticks) {}

    private static void onPower(Power msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) Powers.use(player, msg.id());
        });
        ctx.get().setPacketHandled(true);
    }

    private static void onForm(Form msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> ShadowTint.setForm(msg.entityId(), msg.ticks())));
        ctx.get().setPacketHandled(true);
    }

    public record Slice(int entityId, float yaw) {}

    private static void onUse(UseClaws msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player != null) ClawAbility.use(player);
        });
        ctx.get().setPacketHandled(true);
    }

    private static void onSlice(Slice msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> SliceEffects.add(msg.entityId(), msg.yaw())));
        ctx.get().setPacketHandled(true);
    }

    public static void sendSlice(Entity target, float yaw) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> target), new Slice(target.getId(), yaw));
    }
}
