package org.confluence.terra_curio.client.model.accessory;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.confluence.terra_curio.TerraCurio;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.core.animatable.GeoAnimatable;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animatable.instance.SingletonAnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.util.RenderUtils;

public class AccessoryGeoModel extends GeoModel<AccessoryGeoModel> implements GeoAnimatable {
    protected static final ResourceLocation NOTHING_ANIMATION = TerraCurio.asResource("animations/accessory/nothing.animation.json");
    /// 模型资源缺失时使用的空白模型，保证渲染不会因为取不到模型而崩溃。
    public static final ResourceLocation EMPTY_MODEL = TerraCurio.asResource("geo/accessory/empty.geo.json");

    protected final ResourceLocation model;
    protected final ResourceLocation texture;

    protected final AnimatableInstanceCache cache = new SingletonAnimatableInstanceCache(this);
    protected boolean missingReported = false;
    protected Boolean negativeModel = null;

    public AccessoryGeoModel(ResourceLocation id) {
        this(createModelResource(id), createTextureResource(id));
    }

    public static ResourceLocation createTextureResource(ResourceLocation id) {
        return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "textures/accessory/" + id.getPath() + ".png");
    }

    public static ResourceLocation createModelResource(ResourceLocation id) {
        return ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "geo/accessory/" + id.getPath() + ".geo.json");
    }

    public AccessoryGeoModel(ResourceLocation model, ResourceLocation texture) {
        this.model = model;
        this.texture = texture;
    }

    @Override
    public ResourceLocation getModelResource(AccessoryGeoModel animatable) {
        return model;
    }

    @Override
    public ResourceLocation getTextureResource(AccessoryGeoModel animatable) {
        return texture;
    }

    @Override
    public ResourceLocation getAnimationResource(AccessoryGeoModel animatable) {
        return NOTHING_ANIMATION;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public double getTick(Object object) {
        return RenderUtils.getCurrentTick();
    }

    /// 取烘焙后的模型；模型资源缺失时退到空白模型，避免 GeckoLib 直接抛异常让客户端崩溃。
    ///
    /// @return 烘焙模型；连空白模型都取不到时返回 null，调用方需要判空
    @Nullable
    public BakedGeoModel getBakedModel() {
        if (!GeckoLibCache.getBakedModels().containsKey(model)) {
            if (!missingReported) {
                this.missingReported = true;
                TerraCurio.LOGGER.warn("Missing accessory geo model {}, falling back to {}", model, EMPTY_MODEL);
            }
            return GeckoLibCache.getBakedModels().get(EMPTY_MODEL);
        }
        return getBakedModel(model);
    }

    /// 该模型是否声明了自己的动画资源。
    ///
    /// 未声明动画的模型统一返回 {@link #NOTHING_ANIMATION}，渲染时不需要推进骨骼动画。
    public boolean isAnimated() {
        ResourceLocation animation = getAnimationResource(this);
        return !NOTHING_ANIMATION.equals(animation) && GeckoLibCache.getBakedAnimations().containsKey(animation);
    }

    /// 模型是否含负尺寸立方体：这类模型是里外翻转的「负模型」，渲染时要剔除外部。
    ///
    /// @return 含负尺寸立方体时为 true
    public boolean isNegativeModel() {
        if (negativeModel == null) {
            this.negativeModel = containsNegativeCube(getBakedModel());
        }
        return negativeModel;
    }

    protected static boolean containsNegativeCube(BakedGeoModel bakedModel) {
        if (bakedModel == null) return false;
        for (GeoBone bone : bakedModel.topLevelBones()) {
            if (containsNegativeCube(bone)) return true;
        }
        return false;
    }

    protected static boolean containsNegativeCube(GeoBone bone) {
        for (GeoCube cube : bone.getCubes()) {
            Vec3 size = cube.size();
            if (size.x < 0 || size.y < 0 || size.z < 0) return true;
        }
        for (GeoBone child : bone.getChildBones()) {
            if (containsNegativeCube(child)) return true;
        }
        return false;
    }

    public ResourceLocation getTexture() {
        return texture;
    }
}
