package org.confluence.terra_curio.network.c2s;

import io.netty.buffer.ByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.confluence.terra_curio.TerraCurio;
import org.confluence.terra_curio.api.AccessoryJumpState;
import org.confluence.terra_curio.api.AccessoryMovementModifiers;
import org.confluence.terra_curio.common.item.curio.combat.RamRune;
import org.mesdag.portlib.network.IPortPacket;
import org.mesdag.portlib.network.PortPacketDistributor;
import org.mesdag.portlib.network.codec.PortByteBufCodecs;
import org.mesdag.portlib.network.codec.PortStreamCodec;

public record PlayerJumpPacketC2S(byte jumpState, float motionY, byte jumpType) implements IPortPacket.C2S {
    public static final byte JUMP_BY_SELF = 1;
    public static final byte RESET_FALL_DISTANCE = 2;
    /// 本刻消耗翅膀飞行时间，滑翔、火箭靴和钩爪牵引均不设置此位。
    public static final byte USING_WINGS = 4;

    /// 无跳跃粒子（飞行、攀爬等）
    public static final byte JUMP_NONE = 0;
    public static final byte JUMP_SANDSTORM = 1;
    public static final byte JUMP_BLIZZARD = 2;
    public static final byte JUMP_TSUNAMI = 4;
    public static final byte JUMP_CLOUD = 8;
    public static final byte JUMP_FART = 16;

    public static final ResourceLocation ID = TerraCurio.asResource("player_jump_c2s");
    public static final PortStreamCodec<ByteBuf, PlayerJumpPacketC2S> STREAM_CODEC = PortStreamCodec.composite(
            PortByteBufCodecs.BYTE, PlayerJumpPacketC2S::jumpState,
            PortByteBufCodecs.FLOAT, PlayerJumpPacketC2S::motionY,
            PortByteBufCodecs.BYTE, PlayerJumpPacketC2S::jumpType,
            PlayerJumpPacketC2S::new
    );

    @Override
    public ResourceLocation identifier() {
        return ID;
    }

    @Override
    public void work(ServerPlayer player) {
        // 接管移动的坐骑只接受按键，迟到的步行数据不能改变骑乘速度或重复扣除能力。
        if (AccessoryMovementModifiers.getMovementTarget(player) != player) {
            return;
        }
        if (jumpType != JUMP_NONE) {
            AccessoryJumpState.of(player).recordJump(jumpType);
        } else if ((jumpState & USING_WINGS) != 0) {
            AccessoryJumpState.of(player).recordWingUse(player);
        }
        player.hasImpulse = true;
        if ((jumpState & RESET_FALL_DISTANCE) != 0) {
            player.resetFallDistance();
        }
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x, motionY, motion.z);
        RamRune.cancelOnJump(player, motionY);
        AccessoryJumpState.triggerJump(player, jumpType, (jumpState & JUMP_BY_SELF) != 0);
    }

    public static void sendToServer(byte jumpState, float motionY, byte jumpType) {
        PortPacketDistributor.sendToServer(new PlayerJumpPacketC2S(jumpState, motionY, jumpType));
    }
}
