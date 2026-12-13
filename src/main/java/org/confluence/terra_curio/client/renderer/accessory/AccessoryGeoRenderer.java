package org.confluence.terra_curio.client.renderer.accessory;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.confluence.terra_curio.client.model.accessory.AccessoryGeoModel;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.util.RenderUtils;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.ICurioRenderer;

public class AccessoryGeoRenderer implements ICurioRenderer {
    protected final AccessoryGeoModel geoModel;
    protected final RenderType renderType;
    /// 剔除外部渲染的类型，里外翻转的负模型用这个。
    protected final RenderType culledRenderType;
    protected ItemStack stack;

    public AccessoryGeoRenderer(AccessoryGeoModel model) {
        this.geoModel = model;
        this.renderType = RenderType.armorCutoutNoCull(model.getTexture());
        this.culledRenderType = RenderType.entityCutout(model.getTexture());
    }

    @Override
    public <T extends LivingEntity, M extends EntityModel<T>> void render(
            ItemStack stack,
            SlotContext slotContext,
            PoseStack poseStack,
            RenderLayerParent<T, M> renderLayerParent,
            MultiBufferSource bufferSource,
            int packedLight,
            float limbSwing,
            float limbSwingAmount,
            float partialTick,
            float ageInTicks,
            float netHeadYaw,
            float headPitch
    ) {
        if (shouldRender(stack, slotContext)) {
            this.stack = stack;
            defaultRender(slotContext, poseStack, bufferSource, packedLight, partialTick, ageInTicks);
        }
    }

    /// 负尺寸（里外翻转）的模型需要剔除外部渲染，普通模型不做背面剔除，避免薄片缺面。
    protected RenderType currentRenderType() {
        return geoModel.isNegativeModel() ? culledRenderType : renderType;
    }

    protected boolean shouldRender(ItemStack stack, SlotContext slotContext) {
        return slotContext.visible();
    }

    protected void defaultRender(SlotContext slotContext, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, float partialTick, float ageInTicks) {
        poseStack.pushPose();
        poseStack.scale(-1, -1, 1);
        poseStack.translate(0, -1.501F, 0);
        actuallyRender(slotContext.entity(), poseStack, bufferSource, packedLight, partialTick, ageInTicks, slotContext.index());
        poseStack.popPose();
    }

    protected void actuallyRender(LivingEntity living, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, float partialTick, float ageInTick, int slotIndex) {
        BakedGeoModel bakedModel = geoModel.getBakedModel();
        if (bakedModel == null) return;
        VertexConsumer buffer = bufferSource.getBuffer(currentRenderType());
        for (GeoBone bone : bakedModel.topLevelBones()) {
            renderRecursively(poseStack, bone, buffer, packedLight);
        }
    }

    protected void renderRecursively(PoseStack poseStack, GeoBone bone, VertexConsumer buffer, int packedLight) {
        poseStack.pushPose();
        RenderUtils.prepMatrixForBone(poseStack, bone);
        renderCubesOfBone(poseStack, bone, buffer, packedLight);
        renderChildBones(poseStack, bone, buffer, packedLight);
        poseStack.popPose();
    }

    protected void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer, int packedLight) {
        if (bone.isHidden()) return;
        for (GeoCube cube : bone.getCubes()) {
            poseStack.pushPose();
            renderCube(poseStack, cube, buffer, packedLight);
            poseStack.popPose();
        }
    }

    protected void renderChildBones(PoseStack poseStack, GeoBone bone, VertexConsumer buffer, int packedLight) {
        if (bone.isHidingChildren()) return;
        for (GeoBone childBone : bone.getChildBones()) {
            renderRecursively(poseStack, childBone, buffer, packedLight);
        }
    }

    protected void renderCube(PoseStack poseStack, GeoCube cube, VertexConsumer buffer, int packedLight) {
        RenderUtils.translateToPivotPoint(poseStack, cube);
        RenderUtils.rotateMatrixAroundCube(poseStack, cube);
        RenderUtils.translateAwayFromPivotPoint(poseStack, cube);

        Matrix3f normalisedPoseState = poseStack.last().normal();
        Matrix4f poseState = new Matrix4f(poseStack.last().pose());

        for (GeoQuad quad : cube.quads()) {
            if (quad == null) continue;
            Vector3f normal = normalisedPoseState.transform(new Vector3f(quad.normal()));
            RenderUtils.fixInvertedFlatCube(cube, normal);
            createVerticesOfQuad(quad, poseState, normal, buffer, packedLight);
        }
    }

    protected void createVerticesOfQuad(GeoQuad quad, Matrix4f poseState, Vector3f normal, VertexConsumer buffer, int packedLight) {
        for (GeoVertex vertex : quad.vertices()) {
            Vector3f position = vertex.position();
            Vector4f vector4f = poseState.transform(new Vector4f(position.x(), position.y(), position.z(), 1.0f));

            buffer.vertex(vector4f.x(), vector4f.y(), vector4f.z())
                    .color(-1)
                    .uv(vertex.texU(), vertex.texV())
                    .overlayCoords(OverlayTexture.NO_OVERLAY)
                    .uv2(packedLight)
                    .normal(normal.x(), normal.y(), normal.z())
                    .endVertex();
        }
    }
}
