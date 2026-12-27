package org.confluence.terra_curio.client.handler;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.confluence.lib.client.handler.GravitationHandler;
import org.confluence.terra_curio.api.AccessoryJumpState;
import org.confluence.terra_curio.api.AccessoryMovementModifiers;
import org.confluence.terra_curio.api.AccessoryMovementModifiers.ExtraJumpType;
import org.confluence.terra_curio.client.sound.RocketBootsBoostSoundInstance;
import org.confluence.terra_curio.client.sound.RocketBootsStopSoundInstance;
import org.confluence.terra_curio.common.init.TCItems;
import org.confluence.terra_curio.common.init.TCSoundEvents;
import org.confluence.terra_curio.common.item.curio.combat.RamRune;
import org.confluence.terra_curio.integration.airhop.AirHopHelper;
import org.confluence.terra_curio.mixed.ITCLivingEntity;
import org.confluence.terra_curio.network.c2s.PlayerJumpPacketC2S;
import org.confluence.terra_curio.network.c2s.RamRuneFallPacketC2S;
import org.confluence.terra_curio.util.CuriosUtils;
import org.confluence.terra_curio.util.JumpParticleState;
import org.jetbrains.annotations.Nullable;

import static org.confluence.terra_curio.network.c2s.PlayerJumpPacketC2S.*;

public final class PlayerJumpHandler {
    private static @Nullable ResourceKey<Item> lastFlight;

    public static void handle(LocalPlayer player, boolean jumping) {
        if (StepStoolHandler.onStool()) return;

        AccessoryJumpState state = AccessoryJumpState.of(player);
        Entity mover = AccessoryMovementModifiers.getMovementTarget(player);
        if (mover.onGround()) {
            if (mover == player) state.reset(true);
            lastFlight = null;
            ITCLivingEntity.of(player).terra_curio$getJumpParticleState().clear();
            return;
        }

        // 接管移动的坐骑已在自己的 tick 中推进状态，骑手只播放音效和粒子。
        if (mover == player) {
            if (
                    jumping && !state.held() && !player.getAbilities().flying
                            && player.isShiftKeyDown() && CuriosUtils.hasCurio(player, RamRune.class)
            ) {
                Vec3 motion = player.getDeltaMovement();
                player.setDeltaMovement(motion.x, RamRune.FALL_VELOCITY, motion.z);
                player.hasImpulse = true;
                PacketDistributor.sendToServer(RamRuneFallPacketC2S.INSTANCE);
                state.suppressJump();
                return;
            }
            if (jumping && AirHopHelper.LOADED && AirHopHelper.notFinishJump(player)) {
                state.suppressJump();
                return;
            }
            if (state.advance(player, jumping, player.isShiftKeyDown(), GravitationHandler.getJumpDir())) {
                ExtraJumpType jump = state.jump();
                if (jump != null) {
                    jump(player, state.vertical(), jump.particle(), jump.isImpulse());
                } else {
                    airMove(player, state);
                }
            }
        }
        updateEffects(player, state);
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
        AccessoryJumpState state = current();
        return state == null ? null : state.flight();
    }

    public static void reset(boolean jumpKey) {
        AccessoryJumpState state = current();
        if (state != null) state.reset(jumpKey);
        lastFlight = null;
    }

    public static void multiJump(LocalPlayer player, float speed, byte jumpType) {
        jump(player, AccessoryJumpState.jumpPower(player, GravitationHandler.getJumpDir()) * speed, jumpType, true);
    }

    public static boolean isOnGlide() {
        AccessoryJumpState state = current();
        return state != null && state.gliding();
    }

    public static boolean isOnFlight() {
        AccessoryJumpState state = current();
        return state != null && state.flying();
    }

    public static boolean isOnHorizontalFlight() {
        AccessoryJumpState state = current();
        return state != null && state.horizontalFlight();
    }

    public static boolean isHoveringFlight() {
        AccessoryJumpState state = current();
        return state != null && state.hovering();
    }

    public static boolean isInfiniteFlight() {
        AccessoryJumpState state = current();
        return state != null && state.infiniteFlight();
    }

    private static @Nullable AccessoryJumpState current() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? null : AccessoryJumpState.of(player);
    }

    private static void updateEffects(LocalPlayer player, AccessoryJumpState state) {
        JumpParticleState particles = ITCLivingEntity.of(player).terra_curio$getJumpParticleState();
        ResourceKey<Item> flight = state.flight();
        if (lastFlight != flight) {
            if (TCItems.ROCKET_BOOTS.getKey().equals(flight)) {
                Minecraft.getInstance().getSoundManager().play(new RocketBootsBoostSoundInstance(player));
                particles.rocketBoostPending = true;
            } else if (TCItems.ROCKET_BOOTS.getKey().equals(lastFlight)) {
                Minecraft.getInstance().getSoundManager().play(new RocketBootsStopSoundInstance(player));
            }
            lastFlight = flight;
        }

        ExtraJumpType jump = state.jump();
        particles.sandstormTicks = jump == ExtraJumpType.SANDSTORM ? 1 : 0;
        particles.blizzardTicks = jump == ExtraJumpType.BLIZZARD ? 1 : 0;
        if (jump == ExtraJumpType.FART) {
            particles.fartPending = true;
            player.playSound(TCSoundEvents.FART_SOUND.get());
        } else if (jump == ExtraJumpType.TSUNAMI || jump == ExtraJumpType.CLOUD) {
            if (jump == ExtraJumpType.TSUNAMI) {
                particles.tsunamiPending = true;
            } else {
                particles.cloudPending = true;
            }
            player.playSound(TCSoundEvents.DOUBLE_JUMP.get());
        }
    }

    private static void jump(LocalPlayer player, float vertical, byte jumpType, boolean impulse) {
        Vec3 motion = player.getDeltaMovement();
        player.setDeltaMovement(motion.x, vertical, motion.z);
        if (impulse && player.isSprinting()) {
            float yaw = player.getYRot() * Mth.DEG_TO_RAD;
            player.setDeltaMovement(player.getDeltaMovement().add(-Mth.sin(yaw) * 0.2, 0.0, Mth.cos(yaw) * 0.2));
        }
        player.hasImpulse = true;
        player.resetFallDistance();
        byte flags = impulse ? (byte) (JUMP_BY_SELF | RESET_FALL_DISTANCE) : RESET_FALL_DISTANCE;
        PacketDistributor.sendToServer(new PlayerJumpPacketC2S(flags, vertical, jumpType));
    }

    private static void airMove(LocalPlayer localPlayer, AccessoryJumpState state) {
        float y = state.vertical();
        float h = state.horizontalSpeed(localPlayer);
        float jumpDir = GravitationHandler.getJumpDir();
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
        byte flags = state.flying() ? (byte) (RESET_FALL_DISTANCE | USING_WINGS) : RESET_FALL_DISTANCE;
        PacketDistributor.sendToServer(new PlayerJumpPacketC2S(flags, y, JUMP_NONE));
    }
}
