package org.confluence.terra_curio.api;

import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.ToDoubleBiFunction;

public final class AccessoryMovementModifiers {
    private static final List<ToDoubleBiFunction<Player, ResourceKey<Item>>> FLIGHT_DURATION_MODIFIERS = new CopyOnWriteArrayList<>();
    private static final List<ToDoubleBiFunction<Player, ExtraJumpType>> EXTRA_JUMP_STRENGTH_MODIFIERS = new CopyOnWriteArrayList<>();

    private AccessoryMovementModifiers() {}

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

    /// 在客户端初始化阶段注册飞行时间倍率。回调按玩家和飞行饰品查询，多个有效倍率相乘。
    public static void registerFlightDurationModifier(ToDoubleBiFunction<Player, ResourceKey<Item>> modifier) {
        FLIGHT_DURATION_MODIFIERS.add(modifier);
    }

    /// 在客户端初始化阶段注册二段跳力度倍率。回调按玩家和跳跃类型查询，多个有效倍率相乘。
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
        FART, SANDSTORM, BLIZZARD, TSUNAMI, CLOUD
    }

    /// 允许骑手使用冲刺的坐骑自行处理水平速度，保留跳跃和轨道等移动规则。
    public interface DashMount {
        void dash(double x, double z, double speed);
    }
}
