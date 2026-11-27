package com.rlcars.client;

import com.rlcars.RLCarsMod;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;

/**
 * GERADO por tools/gen_assets.py (não editar à mão: muda o script e volta a correr).
 * Carro estilo Octane centrado no centro de massa. Eixos do modelo = eixos do mundo com o carro virado
 * para +Z (frente), +Y cima, +X esquerda. Unidades: píxeis (1/16 de bloco).
 */
public final class CarModel {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(RLCarsMod.id("rocket_car"), "main");

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("chassis", CubeListBuilder.create().texOffs(0, 0).addBox(-12f, -2f, -19f, 24f, 4f, 38f), PartPose.ZERO);
        root.addOrReplaceChild("nose", CubeListBuilder.create().texOffs(0, 43).addBox(-11f, 2f, 6f, 22f, 2f, 13f), PartPose.ZERO);
        root.addOrReplaceChild("deck", CubeListBuilder.create().texOffs(0, 59).addBox(-11f, 2f, -19f, 22f, 2f, 11f), PartPose.ZERO);
        root.addOrReplaceChild("cabin", CubeListBuilder.create().texOffs(0, 73).addBox(-9f, 2f, -8f, 18f, 5f, 14f), PartPose.ZERO);
        root.addOrReplaceChild("roof", CubeListBuilder.create().texOffs(0, 93).addBox(-8f, 7f, -6f, 16f, 1f, 10f), PartPose.ZERO);
        root.addOrReplaceChild("wing", CubeListBuilder.create().texOffs(0, 105).addBox(-12f, 7f, -22f, 24f, 1f, 6f), PartPose.ZERO);
        root.addOrReplaceChild("splitter", CubeListBuilder.create().texOffs(0, 119).addBox(-12f, -2f, 19f, 24f, 1f, 2f), PartPose.ZERO);
        root.addOrReplaceChild("post_l", CubeListBuilder.create().texOffs(0, 113).addBox(6f, 4f, -20f, 2f, 3f, 2f), PartPose.ZERO);
        root.addOrReplaceChild("post_r", CubeListBuilder.create().texOffs(0, 113).addBox(-8f, 4f, -20f, 2f, 3f, 2f), PartPose.ZERO);
        root.addOrReplaceChild("exhaust_l", CubeListBuilder.create().texOffs(0, 123).addBox(3f, -1f, -21f, 3f, 2f, 2f), PartPose.ZERO);
        root.addOrReplaceChild("exhaust_r", CubeListBuilder.create().texOffs(0, 123).addBox(-6f, -1f, -21f, 3f, 2f, 2f), PartPose.ZERO);
        root.addOrReplaceChild("mirror_l", CubeListBuilder.create().texOffs(0, 128).addBox(10f, 4f, 3f, 2f, 1f, 2f), PartPose.ZERO);
        root.addOrReplaceChild("mirror_r", CubeListBuilder.create().texOffs(0, 128).addBox(-12f, 4f, 3f, 2f, 1f, 2f), PartPose.ZERO);
        root.addOrReplaceChild("wfl", CubeListBuilder.create().texOffs(0, 132).addBox(11f, -5.4f, 12.4f, 3f, 8f, 8f), PartPose.ZERO);
        root.addOrReplaceChild("wfr", CubeListBuilder.create().texOffs(0, 132).addBox(-14f, -5.4f, 12.4f, 3f, 8f, 8f), PartPose.ZERO);
        root.addOrReplaceChild("wrl", CubeListBuilder.create().texOffs(0, 149).addBox(11f, -5.4f, -15.3f, 3f, 9f, 9f), PartPose.ZERO);
        root.addOrReplaceChild("wrr", CubeListBuilder.create().texOffs(0, 149).addBox(-14f, -5.4f, -15.3f, 3f, 9f, 9f), PartPose.ZERO);
        root.addOrReplaceChild("rfl", CubeListBuilder.create().texOffs(0, 168).addBox(14f, -3.9f, 13.9f, 1f, 5f, 5f), PartPose.ZERO);
        root.addOrReplaceChild("rfr", CubeListBuilder.create().texOffs(0, 168).addBox(-15f, -3.9f, 13.9f, 1f, 5f, 5f), PartPose.ZERO);
        root.addOrReplaceChild("rrl", CubeListBuilder.create().texOffs(0, 179).addBox(14f, -3.9f, -13.8f, 1f, 6f, 6f), PartPose.ZERO);
        root.addOrReplaceChild("rrr", CubeListBuilder.create().texOffs(0, 179).addBox(-15f, -3.9f, -13.8f, 1f, 6f, 6f), PartPose.ZERO);
        return LayerDefinition.create(mesh, 128, 192);
    }
}
