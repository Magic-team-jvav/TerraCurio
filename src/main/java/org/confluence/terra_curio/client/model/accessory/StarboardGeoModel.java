package org.confluence.terra_curio.client.model.accessory;

import net.minecraft.resources.ResourceLocation;
import org.confluence.terra_curio.TerraCurio;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;

/// 天界星盘的饰品模型：脚底位，自带一个绕 Y 轴旋转的循环动画。
public class StarboardGeoModel extends AccessoryGeoModel {
    public static final ResourceLocation ANIMATION = TerraCurio.asResource("animations/accessory/celestial_starboard.animation.json");
    protected static final RawAnimation SPIN = RawAnimation.begin().thenLoop("spin");

    public StarboardGeoModel(ResourceLocation id) {
        super(id);
    }

    @Override
    public ResourceLocation getAnimationResource(AccessoryGeoModel animatable) {
        return ANIMATION;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, state -> state.setAndContinue(SPIN)));
    }
}
