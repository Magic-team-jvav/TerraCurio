package org.confluence.terra_curio.api.event;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/** 服务端已执行饰品自主多段跳后发布；被取消的跳跃、飞行和滑翔均不触发。 */
public final class AccessoryJumpEvent extends LivingEvent {
    public AccessoryJumpEvent(ServerPlayer player) {
        super(player);
    }

    @Override
    public ServerPlayer getEntity() {
        return (ServerPlayer) super.getEntity();
    }
}
