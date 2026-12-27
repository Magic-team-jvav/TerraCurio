package org.confluence.terra_curio.client.event;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.common.Tags;
import net.minecraftforge.event.TickEvent;
import org.confluence.terra_curio.api.AccessoryJumpState;
import org.confluence.terra_curio.api.AccessoryMovementModifiers;
import org.confluence.terra_curio.client.TCClientConfigs;
import org.confluence.terra_curio.client.TCKeyBindings;
import org.confluence.terra_curio.client.handler.*;
import org.confluence.terra_curio.client.renderer.tooltip.MultiFunctionTooltip;
import org.confluence.terra_curio.mixin.client.accessor.MinecraftAccessor;
import org.confluence.terra_curio.network.c2s.ShootXBonePacketC2S;
import org.confluence.terra_curio.util.TCUtils;
import org.mesdag.portlib.event.PortEventBusSubscriber;
import org.mesdag.portlib.event.PortSubscribeEvent;
import org.mesdag.portlib.event.client.PortInputEvent;
import org.mesdag.portlib.event.client.PortScreenEvent;
import org.mesdag.portlib.network.PortPacketDistributor;
import org.mesdag.portlib.wrapper.PortEnvironment;

@PortEventBusSubscriber(value = PortEnvironment.CLIENT)
public final class TCGameClientEvents {
    @PortSubscribeEvent
    private static void clientTick$Post(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player != null) {
            StepStoolHandler.handle(player);
            TCClientPacketHandler.handle(minecraft, player);
            InformationHandler.handle(player);
            ScopeFovHandler.handle(player);
            TCUtils.applyCthulhuSprinting(TCKeyBindings.CTHULHU_SPRINTING.get().isDown(), player);
        }
    }

    @PortSubscribeEvent
    private static void clientPlayerNetwork$LoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        StepStoolHandler.reset();
        TCClientPacketHandler.reset();
        InformationHandler.reset();
        PlayerJumpHandler.reset(true);
        PlayerClimbHandler.reset();
        PlayerSprintingHandler.reset();
        ScopeFovHandler.reset();
    }

    /// 客户端重生或切换维度时，新玩家实体应沿用已收到的装备能力。
    @PortSubscribeEvent
    private static void clientPlayerNetwork$Clone(ClientPlayerNetworkEvent.Clone event) {
        AccessoryJumpState.of(event.getNewPlayer()).copyEquipmentFrom(AccessoryJumpState.of(event.getOldPlayer()));
    }

    @PortSubscribeEvent
    private static void movementInputUpdate(MovementInputUpdateEvent event) {
        LocalPlayer player = (LocalPlayer) event.getEntity();
        Input input = event.getInput();
        boolean jumping = input.jumping;

        PlayerJumpHandler.handle(player, jumping);
        if (AccessoryMovementModifiers.getMovementTarget(player) == player) {
            PlayerClimbHandler.handle(player, input.getMoveVector(), jumping);
        }

        if (TCClientPacketHandler.isHasTabi()) {
            PlayerSprintingHandler.handle(player, input);
        }
    }

    @PortSubscribeEvent
    private static void computeFovModifier(ComputeFovModifierEvent event) {
        if (ScopeFovHandler.isScoping()) {
            event.setNewFovModifier(ScopeFovHandler.getFovModifier());
        }
    }

    @PortSubscribeEvent
    private static void input$InteractionKeyMappingTriggered(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return;
        if (TCClientConfigs.rightClickDelay && event.isUseItem() && player.getItemInHand(event.getHand()).getItem() instanceof BlockItem) {
            MinecraftAccessor instance = (MinecraftAccessor) Minecraft.getInstance();
            int delay = instance.getRightClickDelay() - TCClientPacketHandler.getRightClickSubtractor();
            instance.setRightClickDelay(Math.max(0, delay));
        }
        if (TCClientPacketHandler.isBoneGlove() && player.getMainHandItem().is(Tags.Items.TOOLS)) {
            PortPacketDistributor.sendToServer(ShootXBonePacketC2S.INSTANCE);
        }
    }

    @PortSubscribeEvent
    private static void input$MouseScrolling(PortInputEvent.MouseScrollingEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null && ScopeFovHandler.isScoping()) {
            ScopeFovHandler.handleScroll(player, event.getScrollDeltaY());
            event.setCanceled(true);
        }
    }

    @PortSubscribeEvent
    private static void screen$MouseScrolled$Pre(PortScreenEvent.MouseScrolled.Pre event) {
        if (MultiFunctionTooltip.isShowing) {
            MultiFunctionTooltip.mouseScrollY -= (int) event.getScrollDeltaY();
        } else {
            MultiFunctionTooltip.mouseScrollY = 0;
        }
    }
}
