package org.confluence.terra_curio.client.renderer.accessory;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.objects.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.confluence.terra_curio.TerraCurio;
import org.confluence.terra_curio.api.AccessoryMovementModifiers.MovementMount;
import org.confluence.terra_curio.api.AccessoryMovementModifiers.WingState;
import org.confluence.terra_curio.client.handler.PlayerJumpHandler;
import org.confluence.terra_curio.client.model.accessory.AccessoryGeoModel;
import org.confluence.terra_curio.client.model.accessory.StarboardGeoModel;
import org.confluence.terra_curio.common.init.TCItems;
import org.mesdag.portlib.registries.PortDeferredItem;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.util.RenderUtils;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/// 把饰品 geo 模型的几何挂到玩家对应身体部件上的渲染器。
///
/// 模型约定与 GeckoLib 盔甲一致：几何放在 `armorHead`、`armorBody`、`armorLeftArm`、`armorRightArm`、
/// `armorLeftLeg`、`armorRightLeg`、`armorLeftBoot`、`armorRightBoot` 这些骨骼下。
/// 本类按图层把骨骼吸附到 {@link HumanoidModel} 的对应部件，使模型跟随头、身、手、腿、脚运动。
public class LayeredGeoRenderer extends AccessoryGeoRenderer {
    protected static final Reference2ObjectMap<Item, ObjectIntPair<Layer>> RENDER_LAYERS = new Reference2ObjectOpenHashMap<>();
    protected static final Object2ObjectMap<UUID, Object2ObjectMap<Layer, Item>> RENDERED_LAYERS = new Object2ObjectOpenHashMap<>();

    /// 怀表共用模型，贴图按物品 id 区分。
    public static final ResourceLocation WATCH_MODEL = model("watch");
    /// 马掌共用模型，贴图按物品 id 区分。
    public static final ResourceLocation HORSESHOE_MODEL = model("horseshoe");
    /// 靴类共用模型：所有普通靴子共用同一套几何，只有贴图不同。
    public static final ResourceLocation BOOTS_MODEL = model("boots");
    /// 强力手套共用模型：烈火手套、机械手套、强力手套。
    public static final ResourceLocation POWER_GLOVE_MODEL = model("power_glove");
    /// 泰坦手套专用模型。
    public static final ResourceLocation TITAN_GLOVE_MODEL = model("titan_glove");
    /// 手环共用模型：镣铐、魔法手铐、天界手铐。
    public static final ResourceLocation SHACKLE_MODEL = model("shackle");
    /// 爪类共用模型：狂爪手套、青蛙蹼、泰坦手套。
    public static final ResourceLocation CLAW_MODEL = model("claw");
    /// 手套共用模型：骨头手套、强力手套、机械手套、烈火手套。
    public static final ResourceLocation GLOVE_MODEL = model("glove");
    /// 盾牌共用模型：钴护盾、黑曜石盾、十字章盾。
    public static final ResourceLocation SHIELD_MODEL = model("shield");
    /// 斗篷共用模型：星星斗篷、炫彩斗篷、蜜蜂斗篷、魔力斗篷。
    public static final ResourceLocation CLOAK_MODEL = model("cloak");
    /// 箭袋共用模型：魔法箭袋、潜行者箭袋、熔火箭袋。
    public static final ResourceLocation QUIVER_MODEL = model("quiver");
    /// 腰带共用模型：黑腰带、蠕虫围巾。
    public static final ResourceLocation BELT_MODEL = model("belt");
    /// 项链共用模型：鲨牙项链、毒刺项链。
    public static final ResourceLocation NECKLACE_MODEL = model("necklace");
    /// 护符共用模型：熔火护符、矮人项链。
    public static final ResourceLocation CHARM_MODEL = model("charm");

    protected final Layer layer;
    /// 该饰品要显示的所有部位模型，普通饰品只有一个。
    protected final List<Attachment> attachments;
    /// 是否只在飞行状态下渲染，脚底位的飞毯与天界星盘用这个。
    protected final Visibility visibility;
    protected ResourceKey<Level> currentLevel;

    public LayeredGeoRenderer(Layer layer, AccessoryGeoModel model) {
        this(layer, model, Visibility.ALWAYS);
    }

    /// @param flyingOnly 为 true 时只在目标处于飞行或滑翔状态时渲染
    public LayeredGeoRenderer(Layer layer, AccessoryGeoModel model, Visibility visibility) {
        this(List.of(new Attachment(layer, model)), visibility);
    }

    /// @param attachments 组合饰品的各部位模型，第一个作为该饰品的图层归属
    public LayeredGeoRenderer(List<Attachment> attachments, Visibility visibility) {
        super(attachments.get(0).model());
        this.layer = attachments.get(0).layer();
        this.attachments = attachments;
        this.visibility = visibility;
    }

    public static void registerAll() {
        // 头部：全包裹
        register(TCItems.BLINDFOLD, Layer.HEAD_ALL, 0);
        register(TCItems.BONE_HELM, Layer.HEAD_ALL, 100);
        register(TCItems.DIVING_GEAR, Layer.HEAD_ALL, 200);
        register(TCItems.JELLYFISH_DIVING_GEAR, Layer.HEAD_ALL, 300);
        register(TCItems.ARCTIC_DIVING_GEAR, Layer.HEAD_ALL, 400);
        // 头部：头顶
        register(TCItems.OBSIDIAN_ROSE, Layer.HEAD_TOP, 100);
        // 手部：双手位
        register(TCItems.SHACKLE, Layer.DOUBLE_HAND, 0, SHACKLE_MODEL);
        register(TCItems.CLIMBING_CLAWS, Layer.DOUBLE_HAND, 100);
        register(TCItems.HAND_WARMER, Layer.DOUBLE_HAND, 200);
        register(TCItems.FROG_WEBBING, Layer.DOUBLE_HAND, 300, CLAW_MODEL);
        register(TCItems.FERAL_CLAWS, Layer.DOUBLE_HAND, 400, CLAW_MODEL);
        register(TCItems.BONE_GLOVE, Layer.DOUBLE_HAND, 500, GLOVE_MODEL);
        register(TCItems.POWER_GLOVE, Layer.DOUBLE_HAND, 600, POWER_GLOVE_MODEL);
        register(TCItems.TITAN_GLOVE, Layer.DOUBLE_HAND, 700, TITAN_GLOVE_MODEL);
        register(TCItems.MECHANICAL_GLOVE, Layer.DOUBLE_HAND, 800, POWER_GLOVE_MODEL);
        register(TCItems.FIRE_GAUNTLET, Layer.DOUBLE_HAND, 900, POWER_GLOVE_MODEL);
        register(TCItems.BERSERKERS_GLOVE, Layer.DOUBLE_HAND, 1000);
        // 组合饰品：同时显示各部件模型
        registerMulti(TCItems.TIGER_CLIMBING_GEAR, 400,
                attachment(Layer.DOUBLE_HAND, TCItems.CLIMBING_CLAWS),
                attachment(Layer.SHOE, TCItems.SHOE_SPIKES));
        registerMulti(TCItems.MASTER_NINJA_GEAR, 1000,
                attachment(Layer.DOUBLE_HAND, TCItems.CLIMBING_CLAWS),
                attachment(Layer.SHOE, TCItems.TABI),
                attachment(Layer.BOTTOM, BELT_MODEL, TCItems.BLACK_BELT.getId()));
        registerMulti(TCItems.FROG_GEAR, 200,
                attachment(Layer.SHOE, TCItems.FROG_FLIPPER),
                attachment(Layer.DOUBLE_HAND, CLAW_MODEL, TCItems.FROG_WEBBING.getId()));
        // 手部：右手手环
        register(TCItems.COPPER_WATCH, Layer.RIGHT_HAND, 0, WATCH_MODEL);
        register(TCItems.TIN_WATCH, Layer.RIGHT_HAND, 10, WATCH_MODEL);
        register(TCItems.SILVER_WATCH, Layer.RIGHT_HAND, 20, WATCH_MODEL);
        register(TCItems.TUNGSTEN_WATCH, Layer.RIGHT_HAND, 30, WATCH_MODEL);
        register(TCItems.GOLD_WATCH, Layer.RIGHT_HAND, 40, WATCH_MODEL);
        register(TCItems.PLATINUM_WATCH, Layer.RIGHT_HAND, 50, WATCH_MODEL);
        register(TCItems.BAND_OF_REGENERATION, Layer.RIGHT_HAND, 100);
        // 手部：右手臂环
        register(TCItems.LAVA_CHARM, Layer.RIGHT_ARM, 0);
        register(TCItems.MOON_STONE, Layer.RIGHT_ARM, 100);
        register(TCItems.SUN_STONE, Layer.RIGHT_ARM, 200);
        // 手部：盾位，克苏鲁之盾本次未导入 geo，仍使用旧模型
        register(TCItems.COBALT_SHIELD, Layer.SHIELD, 0, SHIELD_MODEL);
        register(TCItems.OBSIDIAN_SHIELD, Layer.SHIELD, 100, SHIELD_MODEL);
        register(TCItems.PALADINS_SHIELD, Layer.SHIELD, 200);
        register(TCItems.HERO_SHIELD, Layer.SHIELD, 300);
        register(TCItems.FROZEN_SHIELD, Layer.SHIELD, 400);
        register(TCItems.ANKH_SHIELD, Layer.SHIELD, 500, SHIELD_MODEL);
        // 脚部：脚底位
        registerWhileHovering(TCItems.FLYING_CARPET, Layer.FOOT_BOTTOM, 0);
        registerCustomWhileFlying(TCItems.CELESTIAL_STARBOARD, Layer.FOOT_BOTTOM, 100, () -> new StarboardGeoModel(TCItems.CELESTIAL_STARBOARD.getId()));
        // 脚部：靴子位
        register(TCItems.SHOE_SPIKES, Layer.SHOE, 0);
        register(TCItems.FLIPPER, Layer.SHOE, 100);
        register(TCItems.FROG_FLIPPER, Layer.SHOE, 200);
        register(TCItems.AMBHIPIAN_BOOTS, Layer.SHOE, 300);
        /// 靴类：顺序即贴图顺序，靠下的贴图优先
        registerBoots(TCItems.SAILFISH_BOOTS, 400);
        registerBoots(TCItems.HERMES_BOOTS, 401);
        registerBoots(TCItems.DUNERIDER_BOOTS, 402);
        registerBoots(TCItems.FLURRY_BOOTS, 403);
        registerBoots(TCItems.WATER_WALKING_BOOTS, 404);
        registerBoots(TCItems.ROCKET_BOOTS, 405);
        registerBoots(TCItems.LIGHTNING_BOOTS, 406);
        registerBoots(TCItems.SPECTRE_BOOTS, 407);
        registerBoots(TCItems.FROSTSPARK_BOOTS, 408);
        registerBoots(TCItems.FLOWER_BOOTS, 409);
        registerBoots(TCItems.FAIRY_BOOTS, 410);
        registerBoots(TCItems.OBSIDIAN_WATER_WALKING_BOOTS, 411);
        registerBoots(TCItems.FLAME_WAKER_BOOTS, 412);
        registerBoots(TCItems.LAVA_WADERS, 413);
        registerBoots(TCItems.HELLFIRE_TREADS, 414);
        register(TCItems.ICE_SKATES, Layer.SHOE, 415);
        register(TCItems.TABI, Layer.SHOE, 500);
        register(TCItems.TERRASPARK_BOOTS, Layer.SHOE, 600);
        // 身体：斗篷位
        register(TCItems.STAR_CLOAK, Layer.CLOAK, 0, CLOAK_MODEL);
        register(TCItems.BEE_CLOAK, Layer.CLOAK, 200, CLOAK_MODEL);
        // 身体：本位加背后位
        register(TCItems.HIVE_PACK, Layer.BODY_AND_BACK, 500);
        // 身体：游泳圈位
        register(TCItems.INNER_TUBE, Layer.INNER_TUBE, 0);
        // 身体：瓶位
        register(TCItems.TSUNAMI_IN_A_BOTTLE, Layer.BOTTLE, 0);
        register(TCItems.CLOUD_IN_A_BOTTLE, Layer.BOTTLE, 100);
        register(TCItems.BLIZZARD_IN_A_BOTTLE, Layer.BOTTLE, 200);
        register(TCItems.SANDSTORM_IN_A_BOTTLE, Layer.BOTTLE, 300);
        // 身体：背后位
        register(TCItems.ARCHITECT_GIZMO_PACK, Layer.BACK, 100);
        register(TCItems.MAGIC_QUIVER, Layer.BACK, 400, QUIVER_MODEL);
        register(TCItems.STALKERS_QUIVER, Layer.BACK, 410, QUIVER_MODEL);
        register(TCItems.MOLTEN_QUIVER, Layer.BACK, 420, QUIVER_MODEL);
        // 身体：背后加双手位
        register(TCItems.HAND_OF_CREATION, Layer.BACK_AND_DOUBLE_HAND, 0);
        // 身体：身体本位
        register(TCItems.TOOLBELT, Layer.BOTTOM, 0);
        register(TCItems.BLACK_BELT, Layer.BOTTOM, 100, BELT_MODEL);
        register(TCItems.WORM_SCARF, Layer.BOTTOM, 200, BELT_MODEL);
        // 身体：项链位
        register(TCItems.SHARK_TOOTH_NECKLACE, Layer.NECKLACE, 0, NECKLACE_MODEL);
        register(TCItems.STINGER_NECKLACE, Layer.NECKLACE, 100, NECKLACE_MODEL);
        register(TCItems.MAGILUMINESCENCE, Layer.NECKLACE, 200);
        register(TCItems.MOLTEN_CHARM, Layer.NECKLACE, 300, CHARM_MODEL);
        register(TCItems.PANIC_NECKLACE, Layer.NECKLACE, 400);
        register(TCItems.SWEETHEART_NECKLACE, Layer.NECKLACE, 500);
        register(TCItems.JELLYFISH_NECKLACE, Layer.NECKLACE, 600);
        register(TCItems.CROSS_NECKLACE, Layer.NECKLACE, 700);
        register(TCItems.STAR_VEIL, Layer.NECKLACE, 800);
        // 身体：马掌位，顺序同贴图顺序
        register(TCItems.OBSIDIAN_HORSESHOE, Layer.HORSESHOE, 400, HORSESHOE_MODEL);
        register(TCItems.LUCKY_HORSESHOE, Layer.HORSESHOE, 404, HORSESHOE_MODEL);
    }

    /// 登记一个使用同名模型与贴图的饰品。
    ///
    /// @param item  饰品物品，模型取 `geo/accessory/<物品id>.geo.json`，贴图取 `textures/accessory/<物品id>.png`
    /// @param layer 该饰品占据的身体部位图层
    /// @param order 同图层内的优先级，数值大的遮挡数值小的
    public static void register(PortDeferredItem<?> item, Layer layer, int order) {
        RENDER_LAYERS.put(item.get(), new ObjectIntImmutablePair<>(layer, order));
        CuriosRendererRegistry.register(item.get(), () -> new LayeredGeoRenderer(layer, new AccessoryGeoModel(item.getId())));
    }

    /// 登记一个使用共用模型的饰品，贴图仍按物品 id 区分。
    ///
    /// @param model 共用模型路径，来自本类的 `*_MODEL` 常量
    public static void register(PortDeferredItem<?> item, Layer layer, int order, ResourceLocation model) {
        RENDER_LAYERS.put(item.get(), new ObjectIntImmutablePair<>(layer, order));
        CuriosRendererRegistry.register(item.get(), () -> new LayeredGeoRenderer(layer, new AccessoryGeoModel(model, AccessoryGeoModel.createTextureResource(item.getId()))));
    }

    /// 登记一个需要自定义模型实例（例如带动画）的饰品。
    ///
    /// @param model 模型实例工厂，注册时才创建，避免提前加载资源
    public static void registerCustom(PortDeferredItem<?> item, Layer layer, int order, Supplier<AccessoryGeoModel> model) {
        RENDER_LAYERS.put(item.get(), new ObjectIntImmutablePair<>(layer, order));
        CuriosRendererRegistry.register(item.get(), () -> new LayeredGeoRenderer(layer, model.get()));
    }

    /// 登记一个只在飞行状态下渲染的饰品，例如脚底位的飞毯。
    public static void registerWhileFlying(PortDeferredItem<?> item, Layer layer, int order) {
        RENDER_LAYERS.put(item.get(), new ObjectIntImmutablePair<>(layer, order));
        CuriosRendererRegistry.register(item.get(), () -> new LayeredGeoRenderer(layer, new AccessoryGeoModel(item.getId()), Visibility.FLYING));
    }

    /// 登记一个只在飞行状态下渲染、且使用自定义模型实例的饰品。
    ///
    /// @param model 模型实例工厂，注册时才创建
    public static void registerCustomWhileFlying(PortDeferredItem<?> item, Layer layer, int order, Supplier<AccessoryGeoModel> model) {
        RENDER_LAYERS.put(item.get(), new ObjectIntImmutablePair<>(layer, order));
        CuriosRendererRegistry.register(item.get(), () -> new LayeredGeoRenderer(layer, model.get(), Visibility.FLYING));
    }

    /// 登记一个只在横向悬停时渲染的饰品，例如脚底位的飞毯。
    public static void registerWhileHovering(PortDeferredItem<?> item, Layer layer, int order) {
        RENDER_LAYERS.put(item.get(), new ObjectIntImmutablePair<>(layer, order));
        CuriosRendererRegistry.register(item.get(), () -> new LayeredGeoRenderer(layer, new AccessoryGeoModel(item.getId()), Visibility.HOVERING));
    }

    /// 登记一个只在横向悬停时渲染、且使用自定义模型实例的饰品。
    ///
    /// @param model 模型实例工厂，注册时才创建
    public static void registerCustomWhileHovering(PortDeferredItem<?> item, Layer layer, int order, Supplier<AccessoryGeoModel> model) {
        RENDER_LAYERS.put(item.get(), new ObjectIntImmutablePair<>(layer, order));
        CuriosRendererRegistry.register(item.get(), () -> new LayeredGeoRenderer(layer, model.get(), Visibility.HOVERING));
    }

    /// 用物品自身的模型与贴图构造一个部位模型。
    public static Attachment attachment(Layer layer, PortDeferredItem<?> item) {
        return new Attachment(layer, new AccessoryGeoModel(item.getId()));
    }

    /// 用共用模型 + 指定物品的贴图构造一个部位模型。
    public static Attachment attachment(Layer layer, ResourceLocation model, ResourceLocation textureId) {
        return new Attachment(layer, new AccessoryGeoModel(model, AccessoryGeoModel.createTextureResource(textureId)));
    }

    /// 登记一个组合饰品：同一件饰品按多个部位各显示一份模型，例如忍者大师装备。
    ///
    /// @param attachments 各部位模型，第一个作为该饰品的图层归属
    public static void registerMulti(PortDeferredItem<?> item, int order, Attachment... attachments) {
        RENDER_LAYERS.put(item.get(), new ObjectIntImmutablePair<>(attachments[0].layer(), order));
        List<Attachment> list = List.of(attachments);
        CuriosRendererRegistry.register(item.get(), () -> new LayeredGeoRenderer(list, Visibility.ALWAYS));
    }

    /// 按模型自身的翻转情况选择 RenderType：负模型剔除外部渲染。
    protected static RenderType renderTypeOf(AccessoryGeoModel model) {
        return model.isNegativeModel()
                ? RenderType.entityCutout(model.getTexture())
                : RenderType.armorCutoutNoCull(model.getTexture());
    }

    /// 靴类共用同一套几何，只有贴图不同。
    protected static void registerBoots(PortDeferredItem<?> item, int order) {
        register(item, Layer.SHOE, order, BOOTS_MODEL);
    }

    protected static ResourceLocation model(String path) {
        return AccessoryGeoModel.createModelResource(TerraCurio.asResource(path));
    }

    @Override
    protected boolean shouldRender(ItemStack stack, SlotContext slotContext) {
        LivingEntity living = slotContext.entity();
        if (living.level().dimension() != currentLevel) {
            this.currentLevel = living.level().dimension();
            RENDERED_LAYERS.clear();
        }
        if (super.shouldRender(stack, slotContext)) {
            Object2ObjectMap<Layer, Item> layers = RENDERED_LAYERS.get(living.getUUID());
            return layers != null && layers.get(layer) == stack.getItem();
        }
        return false;
    }

    @Override
    public <T extends LivingEntity, M extends EntityModel<T>> void render(ItemStack stack, SlotContext slotContext, PoseStack poseStack, RenderLayerParent<T, M> renderLayerParent, MultiBufferSource bufferSource, int packedLight, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (!shouldRender(stack, slotContext)) return;
        LivingEntity living = slotContext.entity();
        if (!visibility.visible(living)) return;
        tickAnimations(living, slotContext.index(), partialTick);
        poseStack.pushPose();
        if (renderLayerParent.getModel() instanceof HumanoidModel<?> baseModel) {
            for (Attachment attachment : attachments) {
                BakedGeoModel bakedModel = attachment.model().getBakedModel();
                if (bakedModel == null) continue;
                attachment.layer().transform(baseModel, bakedModel);
                poseStack.pushPose();
                poseStack.scale(-1, -1, 1);
                poseStack.translate(0, -1.501F, 0);
                VertexConsumer buffer = bufferSource.getBuffer(renderTypeOf(attachment.model()));
                for (GeoBone bone : bakedModel.topLevelBones()) {
                    renderRecursively(poseStack, bone, buffer, packedLight);
                }
                poseStack.popPose();
            }
        }
        poseStack.popPose();
    }

    /// 只有声明了自定义动画的模型才需要每帧推进骨骼动画。
    protected void tickAnimations(LivingEntity living, int slotIndex, float partialTick) {
        if (!geoModel.isAnimated()) return;
        AnimationState<AccessoryGeoModel> animationState = new AnimationState<>(geoModel, 0, 0, partialTick, false);
        animationState.setData(DataTickets.TICK, (double) living.tickCount + partialTick);
        geoModel.handleAnimations(geoModel, living.getId() + slotIndex, animationState);
    }

    /// 判断目标是否正处在飞行或滑翔状态。
    ///
    /// 本地玩家取跳跃处理器里的真实状态；其他玩家没有同步该状态，用「离地且没有掉落」近似。
    protected static boolean airborne(LivingEntity living) {
        return !living.onGround() && !living.isInWater() && !living.isPassenger() && living.getDeltaMovement().y > -0.6;
    }

    public static void handlePacket(Player player, int entityId) {
        Entity entity = player.level().getEntity(entityId);
        if (!(entity instanceof LivingEntity living)) return;
        Optional<ICuriosItemHandler> curiosInventory = CuriosApi.getCuriosInventory(living).resolve();
        if (curiosInventory.isEmpty()) return;
        Object2ObjectMap<Layer, Item> layers = RENDERED_LAYERS.computeIfAbsent(living.getUUID(), id -> new Object2ObjectOpenHashMap<>());
        // 每次重算前必须清空：否则被取下的饰品仍占着图层，同层其它饰品会一直不显示
        layers.clear();
        for (ICurioStacksHandler curioStacksHandler : curiosInventory.get().getCurios().values()) {
            IDynamicStackHandler stackHandler = curioStacksHandler.getStacks();
            for (int i = 0; i < stackHandler.getSlots(); i++) {
                ItemStack stack = stackHandler.getStackInSlot(i);
                if (stack.isEmpty()) continue;
                Item item = stack.getItem();
                ObjectIntPair<Layer> current = RENDER_LAYERS.get(item);
                if (current == null) continue;
                for (Layer layer : current.left().occupied()) {
                    ObjectIntPair<Layer> previous = RENDER_LAYERS.get(layers.get(layer));
                    if (previous == null || current.rightInt() >= previous.rightInt()) {
                        layers.put(layer, item);
                    }
                }
            }
        }
    }

    /// 图层：一个饰品可以同时占据多个图层，同图层内的遮挡由 `order` 决定。
    /// 组合饰品的一个部位模型。
    public record Attachment(Layer layer, AccessoryGeoModel model) {}

    /// 饰品模型的显示条件。
    public enum Visibility {
        /// 一直显示
        ALWAYS,
        /// 飞行或滑翔时显示，天界星盘用这个
        FLYING,
        /// 横向悬停时显示，飞毯用这个
        HOVERING;

        /// 判断目标当前是否满足显示条件。
        ///
        /// 接管移动的坐骑同步骑手姿态。步行玩家使用本地跳跃状态，远端步行玩家按离地情况判断。
        public boolean visible(LivingEntity living) {
            if (this == ALWAYS) return true;
            if (living.getControlledVehicle() instanceof MovementMount mount) {
                return this == FLYING && mount.wingState() != WingState.IDLE;
            }
            if (living != Minecraft.getInstance().player) return airborne(living);
            return switch (this) {
                case FLYING -> PlayerJumpHandler.isOnFlight() || PlayerJumpHandler.isOnGlide();
                case HOVERING -> PlayerJumpHandler.isHoveringFlight();
                default -> true;
            };
        }
    }

    public enum Layer {
        /// 头部全包裹，例如面罩、潜水头盔
        HEAD_ALL(Part.HEAD),
        /// 头顶挂件
        HEAD_TOP(Part.HEAD),
        /// 双手位
        DOUBLE_HAND(Part.LEFT_ARM, Part.RIGHT_ARM),
        /// 右手手环
        RIGHT_HAND(Part.RIGHT_ARM),
        /// 右手臂环
        RIGHT_ARM(Part.RIGHT_ARM),
        /// 盾位
        SHIELD(Part.RIGHT_ARM),
        /// 脚底位
        /// 脚底位：挂在身体上，避免踩踏时随单侧腿摆动
        FOOT_BOTTOM(Part.BODY),
        /// 靴子位
        SHOE(Part.LEFT_BOOT, Part.RIGHT_BOOT),
        /// 斗篷位
        CLOAK(Part.BODY),
        /// 身体本位加背后位
        BODY_AND_BACK(Part.BODY),
        /// 游泳圈位
        INNER_TUBE(Part.BODY),
        /// 瓶位
        BOTTLE(Part.BODY),
        /// 背后位
        BACK(Part.BODY),
        /// 背后位加双手位
        BACK_AND_DOUBLE_HAND(Part.BODY, Part.LEFT_ARM, Part.RIGHT_ARM),
        /// 身体本位，例如腰带、围巾
        BOTTOM(Part.BODY),
        /// 项链位
        NECKLACE(Part.BODY),
        /// 马掌位
        HORSESHOE(Part.BODY);

        private final Part[] parts;

        Layer(Part... parts) {
            this.parts = parts;
        }

        /// 把模型骨骼吸附到玩家身体部件。
        public void transform(HumanoidModel<?> baseModel, BakedGeoModel bakedModel) {
            for (Part part : parts) {
                part.apply(baseModel, bakedModel);
            }
        }

        /// 该图层会额外占据的图层，用于让一个饰品顶掉另一个部位的饰品。
        public Layer[] occupied() {
            return switch (this) {
                case HEAD_ALL -> new Layer[]{this, HEAD_TOP};
                case DOUBLE_HAND -> new Layer[]{this, RIGHT_HAND};
                case CLOAK, BODY_AND_BACK -> new Layer[]{this, BACK};
                case BACK_AND_DOUBLE_HAND -> new Layer[]{this, BACK, DOUBLE_HAND};
                default -> new Layer[]{this};
            };
        }
    }

    /// 玩家身体部件与模型骨骼的对应关系，锚点数值与 GeckoLib 的 `GeoArmorRenderer` 保持一致。
    private enum Part {
        HEAD("armorHead", 0, 0) {
            @Override
            ModelPart partOf(HumanoidModel<?> baseModel) {
                return baseModel.head;
            }
        },
        BODY("armorBody", 0, 0) {
            @Override
            ModelPart partOf(HumanoidModel<?> baseModel) {
                return baseModel.body;
            }
        },
        LEFT_ARM("armorLeftArm", -5, 2) {
            @Override
            ModelPart partOf(HumanoidModel<?> baseModel) {
                return baseModel.leftArm;
            }
        },
        RIGHT_ARM("armorRightArm", 5, 2) {
            @Override
            ModelPart partOf(HumanoidModel<?> baseModel) {
                return baseModel.rightArm;
            }
        },
        LEFT_LEG("armorLeftLeg", -2, 12) {
            @Override
            ModelPart partOf(HumanoidModel<?> baseModel) {
                return baseModel.leftLeg;
            }
        },
        RIGHT_LEG("armorRightLeg", 2, 12) {
            @Override
            ModelPart partOf(HumanoidModel<?> baseModel) {
                return baseModel.rightLeg;
            }
        },
        LEFT_BOOT("armorLeftBoot", -2, 12) {
            @Override
            ModelPart partOf(HumanoidModel<?> baseModel) {
                return baseModel.leftLeg;
            }
        },
        RIGHT_BOOT("armorRightBoot", 2, 12) {
            @Override
            ModelPart partOf(HumanoidModel<?> baseModel) {
                return baseModel.rightLeg;
            }
        };

        private final String boneName;
        private final float xOffset;
        private final float yOffset;

        Part(String boneName, float xOffset, float yOffset) {
            this.boneName = boneName;
            this.xOffset = xOffset;
            this.yOffset = yOffset;
        }

        abstract ModelPart partOf(HumanoidModel<?> baseModel);

        void apply(HumanoidModel<?> baseModel, BakedGeoModel bakedModel) {
            bakedModel.getBone(boneName).ifPresent(bone -> {
                ModelPart part = partOf(baseModel);
                RenderUtils.matchModelPartRot(part, bone);
                bone.updatePosition(part.x + xOffset, yOffset - part.y, part.z);
            });
        }
    }
}
