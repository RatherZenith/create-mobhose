package io.github.ratherzenith.mobhose.network;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import io.github.ratherzenith.mobhose.client.ClientRuleSync;
import io.github.ratherzenith.mobhose.config.MobHoseConfig;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * Server to client snapshot of {@code mobhose.tmol}: the global {@code enabled} flag and every
 * rule as raw registry ids. Clients use it as the single source for their JEI recipes instead of
 * reading their own local config file.
 */
public final class RuleSyncPacket {

    /** Hard limit so a malformed packet cannot make the client allocate an unbounded list. */
    private static final int MAX_ENTRIES = 4096;

    public record Entry(ResourceLocation mob, ResourceLocation fluid, boolean dinnerbone) {}

    private final boolean enabled;
    private final List<Entry> entries;

    public RuleSyncPacket(boolean enabled, List<Entry> entries) {
        this.enabled = enabled;
        this.entries = List.copyOf(entries);
    }

    /** Snapshot of the current server side configuration. */
    public static RuleSyncPacket fromConfig() {
        List<Entry> entries = new ArrayList<>();
        for (MobHoseConfig.Rule rule : MobHoseConfig.rules())
            entries.add(new Entry(rule.mob(), rule.fluidId(), rule.dinnerbone()));
        return new RuleSyncPacket(MobHoseConfig.isEnabled(), entries);
    }

    public boolean enabled() {
        return enabled;
    }

    public List<Entry> entries() {
        return entries;
    }

    public static void encode(RuleSyncPacket packet, FriendlyByteBuf buf) {
        buf.writeBoolean(packet.enabled);
        buf.writeVarInt(packet.entries.size());
        for (Entry entry : packet.entries) {
            buf.writeResourceLocation(entry.mob);
            buf.writeResourceLocation(entry.fluid);
            buf.writeBoolean(entry.dinnerbone);
        }
    }

    public static RuleSyncPacket decode(FriendlyByteBuf buf) {
        boolean enabled = buf.readBoolean();
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_ENTRIES)
            throw new DecoderException("Invalid mobhose rule count: " + size);
        List<Entry> entries = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            entries.add(new Entry(buf.readResourceLocation(), buf.readResourceLocation(), buf.readBoolean()));
        }
        return new RuleSyncPacket(enabled, entries);
    }

    public static void handle(RuleSyncPacket packet, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.setPacketHandled(true);
        // Client-only call; DistExecutor keeps the dedicated server from ever touching the client class.
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
            () -> () -> ClientRuleSync.accept(packet.enabled, packet.entries)));
    }
}
