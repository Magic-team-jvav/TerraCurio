package org.confluence.terra_curio.api.event;

import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;

/** 饰品飞行/多段跳的调整入口；取消时也阻止服务端接受对应移动请求。 */
public class AccessoryMovementModifiersEvent extends LivingEvent implements ICancellableEvent {
    private double flightTimeMultiplier = 1;
    private float extraJumpMultiplier = 1;

    public AccessoryMovementModifiersEvent(LivingEntity entity) { super(entity); }
    public double getFlightTimeMultiplier() { return flightTimeMultiplier; }
    public float getExtraJumpMultiplier() { return extraJumpMultiplier; }
    public void multiplyFlightTime(double value) { flightTimeMultiplier *= value; }
    public void multiplyExtraJump(float value) { extraJumpMultiplier *= value; }
}
