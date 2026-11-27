package com.rlcars.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.rlcars.RLCarsMod;
import com.rlcars.entity.RocketCarEntity;
import com.rlcars.physics.Q4;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;

public class CarRenderer extends EntityRenderer<RocketCarEntity> {
    private static final ResourceLocation TEXTURE = RLCarsMod.id("textures/entity/rocket_car.png");
    private final ModelPart model;

    public CarRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.model = ctx.bakeLayer(CarModel.LAYER);
        this.shadowRadius = 0.8f;
    }

    @Override
    public void render(RocketCarEntity car, float yaw, float partial, PoseStack ps, MultiBufferSource buf, int light) {
        ps.pushPose();
        Q4 q = car.getRenderRot(partial);                 // interpolação esférica entre ticks
        ps.mulPose(new Quaternionf((float) q.x, (float) q.y, (float) q.z, (float) q.w));
        VertexConsumer vc = buf.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        model.render(ps, vc, light, OverlayTexture.NO_OVERLAY);
        ps.popPose();
        super.render(car, yaw, partial, ps, buf, light);
    }

    @Override
    public ResourceLocation getTextureLocation(RocketCarEntity car) { return TEXTURE; }
}
