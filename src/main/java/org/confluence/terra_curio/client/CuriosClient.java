package org.confluence.terra_curio.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.registries.DeferredItem;
import org.confluence.lib.util.LibUtils;
import org.confluence.terra_curio.TerraCurio;
import org.confluence.terra_curio.client.model.accessory.AccessoryGeoModel;
import org.confluence.terra_curio.client.model.accessory.MagmaSkullModel;
import org.confluence.terra_curio.client.model.accessory.MermanModel;
import org.confluence.terra_curio.client.model.accessory.NormalWingsGeoModel;
import org.confluence.terra_curio.client.model.accessory.ShieldOfCthulhuModel;
import org.confluence.terra_curio.client.model.accessory.WerewolfModel;
import org.confluence.terra_curio.client.renderer.accessory.LayeredGeoRenderer;
import org.confluence.terra_curio.client.renderer.accessory.MagmaSkullRenderer;
import org.confluence.terra_curio.client.renderer.accessory.MermanRenderer;
import org.confluence.terra_curio.client.renderer.accessory.MoonShellRenderer;
import org.confluence.terra_curio.client.renderer.accessory.NormalBalloonGeoRenderer;
import org.confluence.terra_curio.client.renderer.accessory.ShieldOfCthulhuRenderer;
import org.confluence.terra_curio.client.renderer.accessory.WerewolfRenderer;
import org.confluence.terra_curio.client.renderer.accessory.WingsGeoRenderer;
import org.confluence.terra_curio.common.init.TCItems;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;

import java.util.function.BiConsumer;
import java.util.function.Supplier;

public final class CuriosClient {
    public static final ResourceLocation DUMMY_ID = TerraCurio.asResource("");

    public static void registerRenderers() {
        EntityModelSet entityModels = Minecraft.getInstance().getEntityModels();
        CuriosRendererRegistry.register(TCItems.MAGMA_SKULL.get(), () -> new MagmaSkullRenderer(entityModels));
        CuriosRendererRegistry.register(TCItems.SHIELD_OF_CTHULHU.get(), () -> new ShieldOfCthulhuRenderer(entityModels));
        CuriosRendererRegistry.register(TCItems.NEPTUNES_SHELL.get(), () -> new MermanRenderer(entityModels));
        CuriosRendererRegistry.register(TCItems.MOON_CHARM.get(), () -> new WerewolfRenderer(entityModels));
        CuriosRendererRegistry.register(TCItems.MOON_SHELL.get(), () -> new MoonShellRenderer(entityModels));
        CuriosRendererRegistry.register(TCItems.CELESTIAL_SHELL.get(), () -> new MoonShellRenderer(entityModels));
        normalWings(TCItems.FLEDGLING_WINGS);

        // geo 分层饰品：按头、身、手、脚等部位把模型挂到玩家骨骼上
        LayeredGeoRenderer.registerAll();

        if (LibUtils.isDev()) {
            normalBalloon(TCItems.BLIZZARD_IN_A_BALLOON);
            normalBalloon(TCItems.CLOUD_IN_A_BALLOON);
            normalBalloon(TCItems.FART_IN_A_BALLOON);
            normalBalloon(TCItems.HONEY_BALLOON);
            normalBalloon(TCItems.SANDSTORM_IN_A_BALLOON);
            normalBalloon(TCItems.SHINY_RED_BALLOON);
            CuriosRendererRegistry.register(TCItems.BALLOON_PUFFERFISH.get(), () -> new NormalBalloonGeoRenderer(new AccessoryGeoModel(TCItems.BALLOON_PUFFERFISH.getId())));
            CuriosRendererRegistry.register(TCItems.SHARKRON_BALLOON.get(), () -> new NormalBalloonGeoRenderer(new AccessoryGeoModel(TCItems.SHARKRON_BALLOON.getId())));
            normalBalloon(TCItems.BUNDLE_OF_BALLOONS);

            // Horseshoe balloons: same balloon model + base balloon texture + horseshoe overlay
            horseshoeBalloon(TCItems.BUNDLE_OF_HORSESHOE_BALLOONS, TerraCurio.asResource("horseshoe"));
            horseshoeBalloon(TCItems.BLUE_HORSESHOE_BALLOON, TerraCurio.asResource("blue_horseshoe"));
            horseshoeBalloon(TCItems.YELLOW_HORSESHOE_BALLOON, TerraCurio.asResource("horseshoe"));
            horseshoeBalloon(TCItems.GREEN_HORSESHOE_BALLOON, TerraCurio.asResource("green_horseshoe"));
            horseshoeBalloon(TCItems.AMBER_HORSESHOE_BALLOON, TerraCurio.asResource("horseshoe"));
            // Pink and white have their own model
            CuriosRendererRegistry.register(TCItems.PINK_HORSESHOE_BALLOON.get(), () -> new NormalBalloonGeoRenderer(new AccessoryGeoModel(TCItems.PINK_HORSESHOE_BALLOON.getId())).setHorseshoe(TerraCurio.asResource("pink_horseshoe")));
            CuriosRendererRegistry.register(TCItems.WHITE_HORSESHOE_BALLOON.get(), () -> new NormalBalloonGeoRenderer(new AccessoryGeoModel(TCItems.WHITE_HORSESHOE_BALLOON.getId())).setHorseshoe(TerraCurio.asResource("white_horseshoe")));

            NormalBalloonGeoRenderer.registerAll();
        }
    }

    private static void normalWings(DeferredItem<?> item) {
        CuriosRendererRegistry.register(item.get(), () -> new WingsGeoRenderer(new NormalWingsGeoModel(item.getId())));
    }

    private static void normalBalloon(DeferredItem<?> item) {
        CuriosRendererRegistry.register(item.get(), () -> new NormalBalloonGeoRenderer(item.getId()));
    }

    private static void horseshoeBalloon(DeferredItem<?> item, ResourceLocation horseshoeTextureId) {
        CuriosRendererRegistry.register(item.get(), () -> new NormalBalloonGeoRenderer(DUMMY_ID).setHorseshoe(horseshoeTextureId));
    }

    public static void registerLayers(BiConsumer<ModelLayerLocation, Supplier<LayerDefinition>> layerDefinition) {
        layerDefinition.accept(MagmaSkullModel.LAYER_LOCATION, MagmaSkullModel::createBodyLayer);
        layerDefinition.accept(ShieldOfCthulhuModel.LAYER_LOCATION, ShieldOfCthulhuModel::createBodyLayer);
        layerDefinition.accept(MermanModel.LAYER_LOCATION, MermanModel::createBodyLayer);
        layerDefinition.accept(WerewolfModel.LAYER_LOCATION, WerewolfModel::createBodyLayer);
    }

    public static void onlyFollowMainBody(LivingEntity livingEntity, ModelPart... renderers) {
        EntityRenderer<? super LivingEntity> render = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(livingEntity);
        if (render instanceof LivingEntityRenderer<?, ?> livingRenderer && livingRenderer.getModel() instanceof HumanoidModel<?> humanoidModel) {
            for (ModelPart renderer : renderers) {
                renderer.copyFrom(humanoidModel.body);
            }
        }
    }
}
