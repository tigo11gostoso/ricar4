package com.rlcars;

import com.rlcars.entity.RocketCarEntity;
import com.rlcars.item.RocketCarItem;
import com.rlcars.net.CarStatePayload;
import com.rlcars.physics.Q4;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

public class RLCarsMod implements ModInitializer {
    public static final String MOD_ID = "rlcars";
    public static EntityType<RocketCarEntity> CAR;
    public static Item CAR_ITEM;

    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MOD_ID, path); }

    @Override
    public void onInitialize() {
        CAR = Registry.register(BuiltInRegistries.ENTITY_TYPE, id("rocket_car"),
            EntityType.Builder.<RocketCarEntity>of(RocketCarEntity::new, MobCategory.MISC)
                .sized(0.6f, 0.4f).clientTrackingRange(16).updateInterval(1).fireImmune().build("rocket_car"));
        CAR_ITEM = Registry.register(BuiltInRegistries.ITEM, id("rocket_car"), new RocketCarItem(new Item.Properties().stacksTo(1)));
        ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(e -> e.accept(CAR_ITEM));

        // /rlcar spawn  -> põe um carro à tua frente (útil para testar sem o item)
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(Commands.literal("rlcar").then(Commands.literal("spawn").executes(ctx -> {
                ServerPlayer p = ctx.getSource().getPlayerOrException();
                ServerLevel level = p.serverLevel();
                RocketCarEntity car = CAR.create(level);
                if (car == null) return 0;
                Vec3 look = p.getLookAngle();
                car.setPos(p.getX() + look.x * 3, p.getY() + 0.8, p.getZ() + look.z * 3);
                car.setOrientation(Q4.fromMinecraftYaw(p.getYRot()));
                level.addFreshEntity(car);
                ctx.getSource().sendSuccess(() -> Component.literal("Carro criado. Botao direito para entrar."), false);
                return 1;
            }))));

        PayloadTypeRegistry.playC2S().register(CarStatePayload.TYPE, CarStatePayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(CarStatePayload.TYPE, (payload, ctx) -> {
            Entity e = ctx.player().level().getEntity(payload.entityId());
            if (e instanceof RocketCarEntity car && car.getControllingPassenger() == ctx.player()) car.applyClientState(payload);
        });
    }
}
