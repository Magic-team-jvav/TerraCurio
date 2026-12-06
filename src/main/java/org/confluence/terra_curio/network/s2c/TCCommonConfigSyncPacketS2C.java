package org.confluence.terra_curio.network.s2c;

import it.unimi.dsi.fastutil.objects.Reference2IntArrayMap;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.confluence.terra_curio.TerraCurio;
import org.confluence.terra_curio.common.TCCommonConfigs;
import org.mesdag.portlib.network.IPortPacket;
import org.mesdag.portlib.network.PortPacketDistributor;
import org.mesdag.portlib.network.PortRegistryFriendlyByteBuf;
import org.mesdag.portlib.network.codec.PortStreamCodec;

public record TCCommonConfigSyncPacketS2C(
        Reference2IntMap<BlockState> rareBlocks,
        Reference2IntMap<EntityType<?>> rareCreatures,
        byte maxAccessories
) implements IPortPacket.S2C {
    public static final ResourceLocation ID = TerraCurio.asResource("config_sync");
    public static final PortStreamCodec<PortRegistryFriendlyByteBuf, TCCommonConfigSyncPacketS2C> STREAM_CODEC = new PortStreamCodec<>() {
        @Override
        public TCCommonConfigSyncPacketS2C decode(PortRegistryFriendlyByteBuf buffer) {
            Reference2IntArrayMap<BlockState> blocks = buffer.readMap(Reference2IntArrayMap::new, b -> b.readJsonWithCodec(BlockState.CODEC), FriendlyByteBuf::readVarInt);
            Reference2IntArrayMap<EntityType<?>> creatures = buffer.readMap(Reference2IntArrayMap::new, b -> BuiltInRegistries.ENTITY_TYPE.get(b.readResourceLocation()), FriendlyByteBuf::readVarInt);
            return new TCCommonConfigSyncPacketS2C(blocks, creatures, buffer.readByte());
        }

        @Override
        public void encode(PortRegistryFriendlyByteBuf buffer, TCCommonConfigSyncPacketS2C value) {
            buffer.writeMap(value.rareBlocks, (b, k) -> b.writeJsonWithCodec(BlockState.CODEC, k), FriendlyByteBuf::writeVarInt);
            buffer.writeMap(value.rareCreatures, (b, k) -> b.writeResourceLocation(BuiltInRegistries.ENTITY_TYPE.getKey(k)), FriendlyByteBuf::writeVarInt);
            buffer.writeByte(value.maxAccessories);
        }
    };

    @Override
    public void work(Player player) {}

    @Override
    public void handle(Context context) {
        context.enqueueWork(() -> TCCommonConfigs.syncFromServer(rareBlocks, rareCreatures, maxAccessories));
    }

    @Override
    public ResourceLocation identifier() {
        return ID;
    }

    public static void sync(ServerPlayer player) {
        if (!player.server.isSingleplayerOwner(player.getGameProfile())) {
            PortPacketDistributor.sendToPlayer(player, new TCCommonConfigSyncPacketS2C(
                    TCCommonConfigs.getRareBlocks(),
                    TCCommonConfigs.getRareCreatures(),
                    (byte) TCCommonConfigs.getMaxAccessories()
            ));
        }
    }
}
