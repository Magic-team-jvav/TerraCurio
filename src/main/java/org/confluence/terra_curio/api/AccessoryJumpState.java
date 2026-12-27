package org.confluence.terra_curio.api;

import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectLinkedOpenHashMap;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import org.confluence.terra_curio.api.AccessoryMovementModifiers.ExtraJumpType;
import org.confluence.terra_curio.api.AccessoryMovementModifiers.MovementMount;
import org.confluence.terra_curio.api.AccessoryMovementModifiers.WingState;
import org.confluence.terra_curio.api.primitive.MayFlyAbilityValue.FlyStack;
import org.confluence.terra_curio.common.attachment.AccessoriesAttachment;
import org.confluence.terra_curio.common.init.TCItems;
import org.confluence.terra_curio.mixin.accessor.LivingEntityAccessor;
import org.confluence.terra_curio.network.s2c.PlayerJumpTriggeredPacketS2C;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.Map;

/// 一名玩家本次腾空的跳跃次数和飞行消耗。切换移动实体不刷新次数，着地或挂钩时重置。
public final class AccessoryJumpState {
    private static final ExtraJumpType[] ORDER = ExtraJumpType.values();

    private final float[] strength = new float[ORDER.length];
    private final int[] duration = new int[ORDER.length];
    private final Reference2ObjectLinkedOpenHashMap<ResourceKey<Item>, FlyStack> flights = new Reference2ObjectLinkedOpenHashMap<>();
    private final Reference2IntMap<ResourceKey<Item>> spent = new Reference2IntOpenHashMap<>();
    private int nextJump;
    private int liftTicks;
    private int liftIndex;
    private boolean held = true;
    private boolean infiniteFlight;
    private float infiniteSpeed;
    private float wingSpeed;
    private boolean otherFlightEngaged;
    private boolean hovering;
    private WingState wingState = WingState.IDLE;
    private @Nullable ResourceKey<Item> flight;
    private @Nullable ExtraJumpType jump;
    private float vertical;

    /// 返回玩家本次腾空的状态，骑乘期间仍归骑手所有。
    public static AccessoryJumpState of(Player player) {
        return AccessoriesAttachment.of(player).jumpState();
    }

    /// 客户端替换玩家实体时继承已同步的装备能力，不复制上一条生命的飞行消耗。
    public void copyEquipmentFrom(AccessoryJumpState previous) {
        System.arraycopy(previous.strength, 0, strength, 0, strength.length);
        System.arraycopy(previous.duration, 0, duration, 0, duration.length);
        setFlights(previous.flights);
        setInfiniteFlight(previous.infiniteFlight);
        reset(true);
    }

    /// 装备变更后刷新能力，保留本次腾空已经消耗的次数与时间。
    public void refresh(AccessoriesAttachment equipment) {
        var sandstorm = equipment.getValue(TCItems.SAND$STORM);
        var blizzard = equipment.getValue(TCItems.BLIZZARD);
        setJumps(
                equipment.getValue(TCItems.FART), sandstorm.getA(), sandstorm.getB(), blizzard.getA(), blizzard.getB(),
                equipment.getValue(TCItems.TSUNAMI), equipment.getValue(TCItems.CLOUD)
        );
        setFlights(equipment.getValue(TCItems.MAY$FLY));
        setInfiniteFlight(equipment.contains(TCItems.INFINITE$FLIGHT));
    }

    /// 瓶中云、屁、海啸使用跳跃力度倍率。沙暴和暴雪使用每刻的竖直速度与持续刻数。
    public void setJumps(float fart, float sandstorm, int sandstormTicks, float blizzard, int blizzardTicks, float tsunami, float cloud) {
        if (fart > -1.5F) {
            strength[ExtraJumpType.FART.ordinal()] = fart;
        }
        strength[ExtraJumpType.SANDSTORM.ordinal()] = sandstorm;
        duration[ExtraJumpType.SANDSTORM.ordinal()] = sandstormTicks;
        strength[ExtraJumpType.BLIZZARD.ordinal()] = blizzard;
        duration[ExtraJumpType.BLIZZARD.ordinal()] = blizzardTicks;
        if (tsunami > -1.5F) {
            strength[ExtraJumpType.TSUNAMI.ordinal()] = tsunami;
        }
        strength[ExtraJumpType.CLOUD.ordinal()] = cloud;
    }

    /// 同优先级的飞行源按物品 ID 排序，避免客户端和服务端因映射遍历顺序不同选中不同翅膀。
    public void setFlights(Map<ResourceKey<Item>, FlyStack> equipment) {
        if (flights.equals(equipment)) return;
        flights.clear();
        this.infiniteSpeed = 0;
        this.wingSpeed = 0;
        equipment.entrySet().stream().sorted(Comparator
                .<Map.Entry<ResourceKey<Item>, FlyStack>>comparingInt(entry -> entry.getValue().older())
                .thenComparing(entry -> entry.getKey().location())
        ).forEachOrdered(entry -> {
            FlyStack value = entry.getValue();
            flights.put(entry.getKey(), value);
            this.infiniteSpeed = Math.max(infiniteSpeed, value.flySpeed());
            if (value.couldGlide()) {
                this.wingSpeed = Math.max(wingSpeed, value.flySpeed());
            }
        });
        if (flight != null && !flights.containsKey(flight)) {
            clearMotion();
        }
    }

    public void setInfiniteFlight(boolean infiniteFlight) {
        this.infiniteFlight = infiniteFlight;
    }

    /// 着地或挂钩后恢复全部能力。jumping 记录按键是否已按下，避免把持续按住当成又按一次。
    public void reset(boolean jumping) {
        this.held = jumping;
        this.nextJump = 0;
        this.liftTicks = 0;
        spent.clear();
        clearMotion();
    }

    /// 步行期间的额外跳跃由客户端触发。服务端只记录已经使用的段数，供空中换乘时继续结算。
    public void recordJump(byte jumpType) {
        for (ExtraJumpType type : ORDER) {
            if (type.particle() == jumpType && strength[type.ordinal()] > 0) {
                this.nextJump = Math.max(nextJump, type.ordinal() + 1);
                this.held = true;
                return;
            }
        }
    }

    /// 步行期间每次使用翅膀都按服务端的装备和时长扣减，不接收客户端提供的剩余时间。
    public void recordWingUse(Player player) {
        useFlight(player, true);
    }

    /// 步行和骑乘共用的服务端跳跃反馈。持续上升只播放粒子，瞬时跳跃还要计入统计和饥饿消耗。
    public static void triggerJump(ServerPlayer player, byte particle, boolean impulse) {
        if (impulse) {
            player.awardStat(Stats.JUMP);
            player.causeFoodExhaustion(player.isSprinting() ? 0.2F : 0.05F);
        }
        if (particle != 0) {
            PlayerJumpTriggeredPacketS2C.sendToTrackingPlayers(player, particle);
        }
    }

    /// 每刻由实际移动的一方推进一次，传入跳跃和悬停按键状态以及重力方向（正常为 1，倒置为 -1）。
    /// 返回 true 时用 vertical() 替换本刻的竖直速度，水平移动仍由玩家或坐骑处理。
    public boolean advance(Player player, boolean jumping, boolean hover, float gravityDirection) {
        boolean continuingFlight = otherFlightEngaged;
        clearMotion();
        if (!jumping) {
            this.held = false;
            this.liftTicks = 0;
            return false;
        }

        boolean pressed = !held;
        this.held = true;
        while (nextJump < ORDER.length && strength[nextJump] <= 0) {
            this.nextJump++;
        }
        if (pressed && nextJump < ORDER.length) {
            this.liftIndex = nextJump;
            this.liftTicks = Math.max(1, duration[nextJump]);
            this.nextJump++;
        }
        if (liftTicks > 0 && strength[liftIndex] > 0) {
            this.liftTicks--;
            ExtraJumpType type = ORDER[liftIndex];
            this.jump = type;
            double factor = AccessoryMovementModifiers.getExtraJumpStrengthMultiplier(player, type);
            float speed = (float) Math.min(Float.MAX_VALUE, strength[liftIndex] * factor);
            this.vertical = type.isImpulse() ? jumpPower(player, gravityDirection) * speed : gravityDirection * speed;
            if (player instanceof ServerPlayer rider) {
                triggerJump(rider, type.particle(), type.isImpulse());
            }
            return true;
        }
        if (nextJump < ORDER.length) return false;

        Entity mover = AccessoryMovementModifiers.getMovementTarget(player);
        boolean wingsOnly = mover instanceof MovementMount mount && mount.wingsOnly();
        // 火箭靴和飞毯只由新按键启动，避免跳离地面时立刻覆盖起跳速度。
        FlyStack value = null;
        if (!wingsOnly && (pressed || continuingFlight)) {
            value = useFlight(player, false);
            this.otherFlightEngaged = value != null;
        }
        if (value == null) {
            value = useFlight(player, true);
        }

        double velocityY = mover.getDeltaMovement().y;
        if (value != null) {
            this.wingState = value.couldGlide() ? WingState.FLYING : WingState.IDLE;
            this.hovering = value.horizontalFlight() && (!value.couldGlide() || hover);
            float speed = infiniteFlight ? (wingsOnly ? wingSpeed : infiniteSpeed) : value.flySpeed();
            float y = (float) Math.abs(velocityY);
            this.vertical = hovering ? 0 : (y < speed ? y + speed / 2.5F : speed) * gravityDirection;
            return true;
        }
        if (wingSpeed > 0 && !player.getAbilities().flying && velocityY * gravityDirection < -0.15) {
            this.wingState = WingState.GLIDING;
            this.vertical = -0.3F * gravityDirection;
            return true;
        }
        return false;
    }

    /// 使用玩家当前的基础跳跃力度，保留跳跃属性和重力方向。
    public static float jumpPower(Player player, float gravityDirection) {
        return ((LivingEntityAccessor) player).callGetJumpPower() * gravityDirection;
    }

    public void suppressJump() {
        this.held = true;
        this.liftTicks = 0;
        clearMotion();
    }

    public boolean held() {
        return held;
    }

    public boolean infiniteFlight() {
        return infiniteFlight;
    }

    public WingState wingState() {
        return wingState;
    }

    public boolean flying() {
        return wingState == WingState.FLYING;
    }

    public boolean gliding() {
        return wingState == WingState.GLIDING;
    }

    public boolean hovering() {
        return hovering;
    }

    public boolean horizontalFlight() {
        return flying() && flight != null && flights.get(flight).horizontalFlight();
    }

    /// 本刻实际提供升力的饰品。未使用或仅滑翔时返回 null。
    public @Nullable ResourceKey<Item> flight() {
        return flight;
    }

    /// 本刻触发的额外跳跃，未触发时返回 null。
    public @Nullable ExtraJumpType jump() {
        return jump;
    }

    public float vertical() {
        return vertical;
    }

    public float horizontalSpeed(Player player) {
        if (gliding()) return player.getSpeed() + 0.4F;
        if (flight == null) return player.getSpeed();
        float speed = infiniteFlight ? infiniteSpeed : flights.get(flight).flySpeed();
        return hovering ? Math.min(player.getSpeed() * 4.0F + speed - 0.5F, speed * 2) : player.getSpeed() + speed;
    }

    private void clearMotion() {
        this.jump = null;
        this.flight = null;
        this.otherFlightEngaged = false;
        this.wingState = WingState.IDLE;
        this.hovering = false;
        this.vertical = 0;
    }

    /// 从指定类别中扣除一刻可用时长。该类别没有可用的飞行源时返回 null。
    private @Nullable FlyStack useFlight(Player player, boolean wings) {
        for (var entry : flights.reference2ObjectEntrySet()) {
            FlyStack value = entry.getValue();
            if (value.couldGlide() != wings) continue;
            ResourceKey<Item> item = entry.getKey();
            if (!infiniteFlight) {
                long capacity = Math.round(value.flyTicks() * AccessoryMovementModifiers.getFlightDurationMultiplier(player, item));
                // 横向飞行翅膀每两刻消耗一刻时长。按实际使用刻数结算，避免两端因世界时间奇偶不同而错开。
                int used = spent.getInt(item);
                int rate = wings && value.horizontalFlight() ? 2 : 1;
                if (used / rate >= capacity) continue;
                spent.put(item, used + 1);
            }
            this.flight = item;
            return value;
        }
        return null;
    }
}
