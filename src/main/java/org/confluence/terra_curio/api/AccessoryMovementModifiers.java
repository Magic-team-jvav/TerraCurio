package org.confluence.terra_curio.api;

import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import org.confluence.terra_curio.network.c2s.PlayerJumpPacketC2S;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.ToDoubleBiFunction;

public final class AccessoryMovementModifiers {
    private static final List<ToDoubleBiFunction<Player, ResourceKey<Item>>> FLIGHT_DURATION_MODIFIERS = new CopyOnWriteArrayList<>();
    private static final List<ToDoubleBiFunction<Player, ExtraJumpType>> EXTRA_JUMP_STRENGTH_MODIFIERS = new CopyOnWriteArrayList<>();

    private AccessoryMovementModifiers() {
    }

    /// 饰品移动所作用的实体。只有主动接管骑手移动且受其控制的坐骑才替代玩家。
    public static Entity getMovementTarget(Player player) {
        Entity vehicle = player.getControlledVehicle();
        return vehicle instanceof MovementMount ? vehicle : player;
    }

    /// 冲刺和撞击反弹都应作用在实际移动的实体上。
    public static Entity getDashTarget(Player player) {
        Entity vehicle = player.getControlledVehicle();
        return vehicle instanceof DashMount ? vehicle : player;
    }

    /// 根据玩家的移动输入和朝向计算冲刺方向，沿用各来源自己的地面和空中速度。
    public static void dash(Player player, double strafe, double forward, double groundSpeed, double airSpeed) {
        Entity target = getDashTarget(player);
        double speed = target.onGround() ? groundSpeed : airSpeed;
        float yaw = player.getYRot() * Mth.DEG_TO_RAD;
        double cos = Mth.cos(yaw);
        double sin = Mth.sin(yaw);
        double x = strafe * cos - forward * sin;
        double z = strafe * sin + forward * cos;
        if (target instanceof DashMount mount) {
            mount.dash(x, z, speed);
        } else {
            player.setDeltaMovement(player.getDeltaMovement().add(speed * x, 0, speed * z));
        }
    }

    /// 在通用初始化阶段注册飞行时间倍率。回调按玩家和飞行饰品查询，多个有效倍率相乘。
    public static void registerFlightDurationModifier(ToDoubleBiFunction<Player, ResourceKey<Item>> modifier) {
        FLIGHT_DURATION_MODIFIERS.add(modifier);
    }

    /// 在通用初始化阶段注册二段跳力度倍率。回调按玩家和跳跃类型查询，多个有效倍率相乘。
    public static void registerExtraJumpStrengthModifier(ToDoubleBiFunction<Player, ExtraJumpType> modifier) {
        EXTRA_JUMP_STRENGTH_MODIFIERS.add(modifier);
    }

    /// 飞行前读取倍率，回调应只读。返回 1 表示无修正，非正数和非有限值会被忽略。
    public static double getFlightDurationMultiplier(Player player, ResourceKey<Item> accessory) {
        return getMultiplier(FLIGHT_DURATION_MODIFIERS, player, accessory);
    }

    /// 二段跳触发时读取倍率，回调应只读。返回 1 表示无修正，非正数和非有限值会被忽略。
    public static double getExtraJumpStrengthMultiplier(Player player, ExtraJumpType jumpType) {
        return getMultiplier(EXTRA_JUMP_STRENGTH_MODIFIERS, player, jumpType);
    }

    private static <T> double getMultiplier(List<ToDoubleBiFunction<Player, T>> modifiers, Player player, T type) {
        double multiplier = 1.0;
        for (ToDoubleBiFunction<Player, T> modifier : modifiers) {
            double value = modifier.applyAsDouble(player, type);
            double combined = multiplier * value;
            if (combined > 0.0 && Double.isFinite(combined)) {
                multiplier = combined;
            }
        }
        return multiplier;
    }

    public enum ExtraJumpType {
        FART(PlayerJumpPacketC2S.JUMP_FART, true),
        SANDSTORM(PlayerJumpPacketC2S.JUMP_SANDSTORM, false),
        BLIZZARD(PlayerJumpPacketC2S.JUMP_BLIZZARD, false),
        TSUNAMI(PlayerJumpPacketC2S.JUMP_TSUNAMI, true),
        CLOUD(PlayerJumpPacketC2S.JUMP_CLOUD, true);

        private final byte particle;
        private final boolean impulse;

        ExtraJumpType(byte particle, boolean impulse) {
            this.particle = particle;
            this.impulse = impulse;
        }

        public byte particle() {
            return particle;
        }

        public boolean isImpulse() {
            return impulse;
        }
    }

    /// 由坐骑接管玩家的加速、空中移动和冲刺。其他坐骑保留各自独立的控制方式。
    public interface MovementMount extends DashMount {
        /// 只允许有滑翔能力的飞行源时返回 true。
        boolean wingsOnly();

        /// 返回坐骑同步的翅膀状态，供本地和远端玩家共用。
        WingState wingState();
    }

    public enum WingState {
        IDLE,
        FLYING,
        GLIDING
    }

    /// 允许骑手使用冲刺的坐骑自行处理水平速度，保留跳跃和轨道等移动规则。
    public interface DashMount {
        void dash(double x, double z, double speed);
    }
}
