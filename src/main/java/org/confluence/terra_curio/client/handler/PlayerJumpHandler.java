package org.confluence.terra_curio.client.handler;

import it.unimi.dsi.fastutil.objects.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.apache.commons.lang3.mutable.MutableBoolean;
import org.apache.commons.lang3.mutable.MutableFloat;
import org.confluence.lib.client.handler.GravitationHandler;
import org.confluence.terra_curio.api.AccessoryMovementModifiers;
import org.confluence.terra_curio.api.AccessoryMovementModifiers.ExtraJumpType;
import org.confluence.terra_curio.api.primitive.MayFlyAbilityValue;
import org.confluence.terra_curio.client.sound.RocketBootsBoostSoundInstance;
import org.confluence.terra_curio.client.sound.RocketBootsStopSoundInstance;
import org.confluence.terra_curio.common.init.TCItems;
import org.confluence.terra_curio.common.init.TCSoundEvents;
import org.confluence.terra_curio.common.item.curio.combat.RamRune;
import org.confluence.terra_curio.integration.airhop.AirHopHelper;
import org.confluence.terra_curio.mixed.ITCLivingEntity;
import org.confluence.terra_curio.mixin.accessor.LivingEntityAccessor;
import org.confluence.terra_curio.network.c2s.PlayerJumpPacketC2S;
import org.confluence.terra_curio.network.c2s.RamRuneFallPacketC2S;
import org.confluence.terra_curio.util.CuriosUtils;
import org.confluence.terra_curio.util.JumpParticleState;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.Map;

import static org.confluence.terra_curio.network.c2s.PlayerJumpPacketC2S.*;

public final class PlayerJumpHandler {
    private static boolean jumpKeyDown = true;

    private static float fartSpeed = 0.0F;
    private static boolean fartFinished = false;

    private static float sandstormSpeed = 0.0F;
    private static int maxSandstormTicks = 0;
    private static int remainSandstormTicks = 0;
    private static boolean sandstormFinished = false;

    private static float blizzardSpeed = 0.0F;
    private static int maxBlizzardTicks = 0;
    private static int remainBlizzardTicks = 0;
    private static boolean blizzardFinished = false;

    private static float tsunamiSpeed = 0.0F;
    private static boolean tsunamiFinished = false;

    private static float cloudSpeed = 0.0F;
    private static boolean cloudFinished = false;

    private static final Reference2ObjectMap<ResourceKey<Item>, ObjectIntPair<MayFlyAbilityValue.FlyStack>> wingsFlyStacks = new Reference2ObjectOpenHashMap<>();
    private static final Reference2ObjectMap<ResourceKey<Item>, ObjectIntPair<MayFlyAbilityValue.FlyStack>> otherFlyStacks = new Reference2ObjectOpenHashMap<>();
    private static final Reference2IntMap<ResourceKey<Item>> flightCapacityOverrides = new Reference2IntOpenHashMap<>();
    /// 本次按键是否已经启动过"火箭靴及其它无滑翔能力的飞行饰品"。
    /// 这类饰品只能由一次按键启动，启动后按住持续生效；不能在离地瞬间自动接管。
    private static boolean otherFlightEngaged = false;
    private static boolean onFlight = false;
    private static boolean horizontalFlight = false;
    /// 本帧是否正在以横向飞行（悬停）方式移动，飞毯与天界星盘的显示条件用这个。
    private static boolean hoveringFlight = false;
    private static boolean infiniteFlight = false;
    private static float infiniteFlightSpeed = 0.0F;

    private static ResourceKey<Item> currentFlight;
    private static ResourceKey<Item> lastFlight;
    private static boolean onGlide = false;

    public static void handle(LocalPlayer localPlayer, boolean jumping) {
        if (StepStoolHandler.onStool()) return;

        hoveringFlight = false;

        if (lastFlight != currentFlight) {
            if (currentFlight == TCItems.ROCKET_BOOTS.getKey()) {
                Minecraft.getInstance().getSoundManager().play(new RocketBootsBoostSoundInstance(localPlayer));
                ITCLivingEntity.of(localPlayer).terra_curio$getJumpParticleState().rocketBoostPending = true;
            } else if (lastFlight == TCItems.ROCKET_BOOTS.getKey()) {
                Minecraft.getInstance().getSoundManager().play(new RocketBootsStopSoundInstance(localPlayer));
            }
            lastFlight = currentFlight;
        }

        if (localPlayer.onGround()) {
            reset(true);
            ITCLivingEntity.of(localPlayer).terra_curio$getJumpParticleState().clear();
        } else if (jumping) {
            if (!jumpKeyDown && !localPlayer.getAbilities().flying && localPlayer.isShiftKeyDown() && CuriosUtils.hasCurio(localPlayer, RamRune.class)) {
                Vec3 vec3 = localPlayer.getDeltaMovement();
                localPlayer.setDeltaMovement(vec3.x, RamRune.FALL_VELOCITY, vec3.z);
                localPlayer.hasImpulse = true;
                PacketDistributor.sendToServer(RamRuneFallPacketC2S.INSTANCE);
                jumpKeyDown = true;
                return;
            }
            if (AirHopHelper.LOADED && AirHopHelper.notFinishJump(localPlayer)) {
                jumpKeyDown = true;
                return;
            }

            // 本次按键是否是"新按下"：飞行饰品只认这个信号，悬空一直按住不算
            boolean freshPress = !jumpKeyDown;

            // 优先级：多段跳 -> 火箭靴 -> 翅膀
            // 1. 多段跳：一次按键只触发一次，并且必须优先于所有飞行饰品
            if (freshPress) {
                if (!fartFinished && fartSpeed > 0.0) {
                    fartFinished = true;
                    ITCLivingEntity.of(localPlayer).terra_curio$getJumpParticleState().fartPending = true;
                    jumpKeyDown = true;
                    multiJump(localPlayer, modifiedJumpStrength(localPlayer, ExtraJumpType.FART, fartSpeed), PlayerJumpPacketC2S.JUMP_FART);
                    localPlayer.playSound(TCSoundEvents.FART_SOUND.get());
                    return;
                } else if (!sandstormFinished && sandstormSpeed > 0.0) {
                    JumpParticleState jumpState = ITCLivingEntity.of(localPlayer).terra_curio$getJumpParticleState();
                    if (remainSandstormTicks-- > 0) {
                        oneTimeJump(localPlayer, modifiedJumpStrength(localPlayer, ExtraJumpType.SANDSTORM, sandstormSpeed), PlayerJumpPacketC2S.JUMP_SANDSTORM);
                        jumpState.sandstormTicks = 1;
                    } else {
                        // 跳跃次数已用尽：立刻标记完成，否则残留的多段跳会在整段按住期间拦住火箭靴与翅膀
                        sandstormFinished = true;
                        jumpKeyDown = true;
                        jumpState.sandstormTicks = 0;
                    }
                    return;
                } else if (!blizzardFinished && blizzardSpeed > 0.0) {
                    JumpParticleState jumpState = ITCLivingEntity.of(localPlayer).terra_curio$getJumpParticleState();
                    if (remainBlizzardTicks-- > 0) {
                        oneTimeJump(localPlayer, modifiedJumpStrength(localPlayer, ExtraJumpType.BLIZZARD, blizzardSpeed), PlayerJumpPacketC2S.JUMP_BLIZZARD);
                        jumpState.blizzardTicks = 1;
                    } else {
                        // 同沙暴瓶：用尽后立刻放行飞行饰品
                        blizzardFinished = true;
                        jumpKeyDown = true;
                        jumpState.blizzardTicks = 0;
                    }
                    return;
                } else if (!tsunamiFinished && tsunamiSpeed > 0.0) {
                    tsunamiFinished = true;
                    ITCLivingEntity.of(localPlayer).terra_curio$getJumpParticleState().tsunamiPending = true;
                    jumpKeyDown = true;
                    multiJump(localPlayer, modifiedJumpStrength(localPlayer, ExtraJumpType.TSUNAMI, tsunamiSpeed), PlayerJumpPacketC2S.JUMP_TSUNAMI);
                    localPlayer.playSound(TCSoundEvents.DOUBLE_JUMP.get());
                    return;
                } else if (!cloudFinished && cloudSpeed > 0.0) {
                    cloudFinished = true;
                    ITCLivingEntity.of(localPlayer).terra_curio$getJumpParticleState().cloudPending = true;
                    jumpKeyDown = true;
                    multiJump(localPlayer, modifiedJumpStrength(localPlayer, ExtraJumpType.CLOUD, cloudSpeed), PlayerJumpPacketC2S.JUMP_CLOUD);
                    localPlayer.playSound(TCSoundEvents.DOUBLE_JUMP.get());
                    return;
                }
            }
            // 多段跳还没用完时，火箭靴与翅膀都不生效
            if (hasMultiJump()) return;

            // 2. 火箭靴及其它无滑翔能力的飞行饰品：由一次按键启动，启动后按住持续生效。
            //    必须保留"只能由按键启动"这个条件：这类饰品的飞行会把竖直速度直接改写（飞毯是置 0），
            //    一旦在离地瞬间就自动接管，就会把起跳的上升速度清零——飞毯从"起跳数秒/一定高度后悬浮"
            //    退化成"起跳一小段就悬停"；同时它排在上面会把翅膀整个顶掉，翅膀永远进不了飞行态，
            //    于是动画（NormalWingsGeoModel 依赖 onFlight/onGlide）看起来"丢失"了。
            updateFlightCapacity(localPlayer, otherFlyStacks);
            updateFlightCapacity(localPlayer, wingsFlyStacks);
            for (Map.Entry<ResourceKey<Item>, ObjectIntPair<MayFlyAbilityValue.FlyStack>> entry : otherFlyStacks.entrySet()) {
                ObjectIntPair<MayFlyAbilityValue.FlyStack> pair = entry.getValue();
                int i = pair.rightInt();
                if ((infiniteFlight || i > 0) && (otherFlightEngaged || freshPress)) {
                    float flySpeed = infiniteFlight ? infiniteFlightSpeed : pair.key().flySpeed();
                    fly(pair.left().horizontalFlight(), localPlayer, flySpeed);
                    if (pair.left().horizontalFlight()) hoveringFlight = true;
                    otherFlightEngaged = true;
                    if (!infiniteFlight) currentFlight = entry.getKey();
                    pair.right(--i);
                    if (infiniteFlight || i > 0) return;
                }
            }
            // 燃料耗尽：本次按键不再重启，交给翅膀/滑翔
            otherFlightEngaged = false;
            currentFlight = null;

            // 3. 翅膀：飞行时间用尽后才会进入滑翔
            for (Map.Entry<ResourceKey<Item>, ObjectIntPair<MayFlyAbilityValue.FlyStack>> entry : wingsFlyStacks.entrySet()) {
                ObjectIntPair<MayFlyAbilityValue.FlyStack> pair = entry.getValue();
                int i = pair.rightInt();
                if (infiniteFlight || i > 0) {
                    float flySpeed = infiniteFlight ? infiniteFlightSpeed : pair.key().flySpeed();
                    boolean horizontal = pair.left().horizontalFlight();
                    onFlight = true;
                    onGlide = false;
                    fly(horizontal && localPlayer.isShiftKeyDown(), localPlayer, flySpeed);
                    if (!infiniteFlight) currentFlight = entry.getKey();
                    if (!horizontal || localPlayer.level().getGameTime() % 2 == 0) {
                        pair.right(--i);
                    }
                    if (infiniteFlight || i > 0) return;
                } else if (!localPlayer.getAbilities().flying && localPlayer.getDeltaMovement().y < -0.15) {
                    onFlight = false;
                    onGlide = true;
                    glide(localPlayer);
                }
            }
            currentFlight = null;
            jumpKeyDown = true;
        } else {
            jumpKeyDown = false;
            sandstormFinished = remainSandstormTicks < maxSandstormTicks;
            blizzardFinished = remainBlizzardTicks < maxBlizzardTicks;
            JumpParticleState jumpState = ITCLivingEntity.of(localPlayer).terra_curio$getJumpParticleState();
            jumpState.sandstormTicks = 0;
            jumpState.blizzardTicks = 0;
            otherFlightEngaged = false;
            onFlight = false;
            onGlide = false;
            currentFlight = null;
        }
    }

    /// 服务端广播"某玩家触发了跳跃"后，在客户端为对应的远程实体写入粒子状态。
    /// 本地玩家由 [#handle] 直接驱动，无需此路径。
    public static void handleJumpTriggered(int entityId, byte jumpType) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        Entity entity = minecraft.level.getEntity(entityId);
        if (!(entity instanceof LivingEntity living) || entity == minecraft.player) return;
        JumpParticleState jumpState = ITCLivingEntity.of(living).terra_curio$getJumpParticleState();
        if ((jumpType & PlayerJumpPacketC2S.JUMP_SANDSTORM) != 0) {
            jumpState.sandstormTicks = 3;
        }
        if ((jumpType & PlayerJumpPacketC2S.JUMP_BLIZZARD) != 0) {
            jumpState.blizzardTicks = 3;
        }
        if ((jumpType & PlayerJumpPacketC2S.JUMP_TSUNAMI) != 0) {
            jumpState.tsunamiPending = true;
        }
        if ((jumpType & PlayerJumpPacketC2S.JUMP_CLOUD) != 0) {
            jumpState.cloudPending = true;
        }
        if ((jumpType & PlayerJumpPacketC2S.JUMP_FART) != 0) {
            jumpState.fartPending = true;
        }
    }

    public static @Nullable ResourceKey<Item> getCurrentFlight() {
        return currentFlight;
    }

    private static void fly(boolean horizontalFlight, LocalPlayer localPlayer, float flySpeed) {
        if (horizontalFlight) {
            horizontalFlight(localPlayer, flySpeed);
        } else {
            fly(localPlayer, flySpeed);
        }
    }

    public static void reset(boolean jumpKey) {
        jumpKeyDown = jumpKey;
        fartFinished = false;
        remainSandstormTicks = maxSandstormTicks;
        sandstormFinished = false;
        remainBlizzardTicks = maxBlizzardTicks;
        blizzardFinished = false;
        tsunamiFinished = false;
        cloudFinished = false;
        setupRemainFlyTicks();
        otherFlightEngaged = false;
        currentFlight = null;
        lastFlight = null;
        onFlight = false;
        onGlide = false;
    }

    public static void multiJump(LocalPlayer localPlayer, float speed, byte jumpType) {
        Vec3 vec3 = localPlayer.getDeltaMovement();
        double motionY = ((LivingEntityAccessor) localPlayer).callGetJumpPower(GravitationHandler.getJumpDir()) * speed;
        localPlayer.setDeltaMovement(vec3.x, motionY, vec3.z);
        if (localPlayer.isSprinting()) {
            float f = localPlayer.getYRot() * Mth.DEG_TO_RAD;
            localPlayer.setDeltaMovement(localPlayer.getDeltaMovement().add(-Mth.sin(f) * 0.2, 0.0, Mth.cos(f) * 0.2));
        }
        localPlayer.hasImpulse = true;
        localPlayer.resetFallDistance();
        PacketDistributor.sendToServer(new PlayerJumpPacketC2S((byte) (JUMP_BY_SELF | RESET_FALL_DISTANCE), speed, jumpType));
    }

    private static void oneTimeJump(LocalPlayer localPlayer, float speed, byte jumpType) {
        speed *= GravitationHandler.getJumpDir();
        Vec3 vec3 = localPlayer.getDeltaMovement();
        localPlayer.setDeltaMovement(vec3.x, speed, vec3.z);
        localPlayer.hasImpulse = true;
        localPlayer.resetFallDistance();
        PacketDistributor.sendToServer(new PlayerJumpPacketC2S(RESET_FALL_DISTANCE, speed, jumpType));
    }

    private static void fly(LocalPlayer localPlayer, float speed) {
        float y = Math.abs((float) localPlayer.getDeltaMovement().y);
        if (y < speed) {
            y += speed / 2.5F;
        } else {
            y = speed;
        }
        airMove(localPlayer, y, localPlayer.getSpeed() + speed);
    }

    private static void glide(LocalPlayer localPlayer) {
        airMove(localPlayer, -0.3F, localPlayer.getSpeed() + 0.4F);
    }

    private static void horizontalFlight(LocalPlayer localPlayer, float speed) {
        airMove(localPlayer, 0.0F, Math.min(localPlayer.getSpeed() * 4.0F + speed - 0.5F, speed + speed));
    }

    private static void airMove(LocalPlayer localPlayer, float y, float h) {
        float jumpDir = GravitationHandler.getJumpDir();
        y *= jumpDir;
        h *= jumpDir;
        float rad = localPlayer.getYRot() * Mth.DEG_TO_RAD;
        float cos = Mth.cos(rad);
        float sin = Mth.sin(rad);
        float v = h * 0.15F;
        float x = localPlayer.xxa * v;
        float z = localPlayer.zza * v * jumpDir;
        double mx = x * cos + z * -sin;
        double mz = x * sin + z * cos;
        Vec3 motion = localPlayer.getDeltaMovement();
        localPlayer.setDeltaMovement(motion.x + mx, y, motion.z + mz);
        localPlayer.hasImpulse = true;
        localPlayer.resetFallDistance();
        PacketDistributor.sendToServer(new PlayerJumpPacketC2S(RESET_FALL_DISTANCE, y, JUMP_NONE));
    }

    public static void handleJumpPacket(
            float fartSpeed,
            float sandstormSpeed,
            int sandstormTicks,
            float blizzardSpeed,
            int blizzardTicks,
            float tsunamiSpeed,
            float cloudSpeed
    ) {
        if (fartSpeed > -1.5) {
            PlayerJumpHandler.fartSpeed = fartSpeed;
        }
        PlayerJumpHandler.sandstormSpeed = sandstormSpeed;
        PlayerJumpHandler.maxSandstormTicks = sandstormTicks;
        PlayerJumpHandler.blizzardSpeed = blizzardSpeed;
        PlayerJumpHandler.maxBlizzardTicks = blizzardTicks;
        if (tsunamiSpeed > -1.5) {
            PlayerJumpHandler.tsunamiSpeed = tsunamiSpeed;
        }
        PlayerJumpHandler.cloudSpeed = cloudSpeed;
    }

    public static void handleFlyPacket(Map<ResourceKey<Item>, MayFlyAbilityValue.FlyStack> map) {
        wingsFlyStacks.clear();
        otherFlyStacks.clear();
        MutableBoolean b2 = new MutableBoolean();
        MutableFloat f1 = new MutableFloat();
        map.entrySet().stream()
                .sorted(Comparator.comparingInt(entry -> entry.getValue().older()))
                .forEachOrdered(entry -> {
                    MayFlyAbilityValue.FlyStack value = entry.getValue();
                    ObjectIntMutablePair<MayFlyAbilityValue.FlyStack> pair = new ObjectIntMutablePair<>(value, value.flyTicks());
                    if (value.couldGlide()) {
                        wingsFlyStacks.put(entry.getKey(), pair);
                    } else {
                        otherFlyStacks.put(entry.getKey(), pair);
                    }
                    if (b2.isFalse() && value.horizontalFlight()) b2.setTrue();
                    f1.setValue(Math.max(value.flySpeed(), f1.floatValue()));
                });
        flightCapacityOverrides.clear();
        horizontalFlight = b2.isTrue();
        infiniteFlightSpeed = f1.floatValue();
    }

    /// 是否还有未用完的多段跳（多段跳优先于火箭靴与翅膀）。
    private static boolean hasMultiJump() {
        return (!fartFinished && fartSpeed > 0.0F)
                || (!sandstormFinished && sandstormSpeed > 0.0F)
                || (!blizzardFinished && blizzardSpeed > 0.0F)
                || (!tsunamiFinished && tsunamiSpeed > 0.0F)
                || (!cloudFinished && cloudSpeed > 0.0F);
    }

    private static void setupRemainFlyTicks() {
        flightCapacityOverrides.clear();
        wingsFlyStacks.values().forEach(pair -> pair.right(pair.left().flyTicks()));
        otherFlyStacks.values().forEach(pair -> pair.right(pair.left().flyTicks()));
    }

    public static void handleInfiniteFlight(boolean enable) {
        infiniteFlight = enable;
    }

    public static boolean isOnGlide() {
        return onGlide;
    }

    public static boolean isOnFlight() {
        return onFlight;
    }

    public static boolean isOnHorizontalFlight() {
        return onFlight && horizontalFlight;
    }

    /// 本帧是否正以横向飞行（悬停）方式移动，飞毯用这个状态。
    public static boolean isHoveringFlight() {
        return hoveringFlight;
    }

    public static boolean isInfiniteFlight() {
        return infiniteFlight;
    }

    private static float modifiedJumpStrength(LocalPlayer player, ExtraJumpType jumpType, float strength) {
        return (float) Math.min(Float.MAX_VALUE, strength * AccessoryMovementModifiers.getExtraJumpStrengthMultiplier(player, jumpType));
    }

    private static void updateFlightCapacity(LocalPlayer player, Map<ResourceKey<Item>, ObjectIntPair<MayFlyAbilityValue.FlyStack>> stacks) {
        stacks.forEach((item, pair) -> {
            int baseTicks = pair.left().flyTicks();
            int capacity = (int) Math.clamp(Math.round(baseTicks * AccessoryMovementModifiers.getFlightDurationMultiplier(player, item)), 0L, Integer.MAX_VALUE);
            int previousCapacity = flightCapacityOverrides.getOrDefault(item, baseTicks);
            if (capacity != previousCapacity) {
                // 调整容量时保留已消耗的飞行时间，避免切换倍率补回已用时间。
                pair.right(Math.clamp((long) pair.rightInt() + capacity - previousCapacity, Integer.MIN_VALUE, Integer.MAX_VALUE));
                if (capacity == baseTicks) {
                    flightCapacityOverrides.removeInt(item);
                } else {
                    flightCapacityOverrides.put(item, capacity);
                }
            }
        });
    }
}
