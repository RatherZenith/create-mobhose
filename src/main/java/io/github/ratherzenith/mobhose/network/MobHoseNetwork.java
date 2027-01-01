package io.github.ratherzenith.mobhose.network;

import java.util.Optional;

import io.github.ratherzenith.mobhose.MobHose;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.ConnectionData;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * Optional network channel used to push the server's rules to clients that have Mobhose installed.
 *
 * <p>The channel accepts connections where the other side does not have it ({@link
 * NetworkRegistry#acceptMissingOr(String)}), so a client without Mobhose can still join a server
 * running Mobhose (and a Mobhose client can still join a server without it). Packets are only sent
 * to players whose connection actually has the channel.
 */
@Mod.EventBusSubscriber(modid = MobHose.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MobHoseNetwork {

    /** Bump when {@link RuleSyncPacket}'s wire format changes. */
    public static final String PROTOCOL_VERSION = "1";
    private static final ResourceLocation CHANNEL_NAME = new ResourceLocation(MobHose.MOD_ID, "main");

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        CHANNEL_NAME,
        () -> PROTOCOL_VERSION,
        NetworkRegistry.acceptMissingOr(PROTOCOL_VERSION),
        NetworkRegistry.acceptMissingOr(PROTOCOL_VERSION));

    private MobHoseNetwork() {}

    /** Registers the packet handlers. Must run from the mod constructor, before the network registry locks. */
    public static void register() {
        CHANNEL.registerMessage(0, RuleSyncPacket.class,
            RuleSyncPacket::encode, RuleSyncPacket::decode, RuleSyncPacket::handle,
            Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    /**
     * Whether the given player's client has the Mobhose channel. Reads the channel list the client
     * sent during the Forge handshake, so clients without Mobhose are never sent any packet.
     */
    public static boolean isSupportedBy(ServerPlayer player) {
        if (player == null || player.connection == null)
            return false;
        ConnectionData data = NetworkHooks.getConnectionData(player.connection.connection);
        return data != null && data.getChannels().containsKey(CHANNEL_NAME);
    }

    /** Sends the current server rules to one player, if that player's client has Mobhose. */
    public static void syncTo(ServerPlayer player) {
        if (!isSupportedBy(player))
            return;
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), RuleSyncPacket.fromConfig());
    }

    /** Sends the current server rules to every online player that has Mobhose. */
    public static void broadcastRules() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null)
            return;
        for (ServerPlayer player : server.getPlayerList().getPlayers())
            syncTo(player);
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player)
            syncTo(player);
    }
}
