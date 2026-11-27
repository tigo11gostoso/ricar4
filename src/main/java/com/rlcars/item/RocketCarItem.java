package com.rlcars.item;

import com.rlcars.RLCarsMod;
import com.rlcars.entity.RocketCarEntity;
import com.rlcars.physics.Q4;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

public class RocketCarItem extends Item {
    public RocketCarItem(Properties props) { super(props); }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (ctx.getLevel().isClientSide) return InteractionResult.SUCCESS;
        RocketCarEntity car = RLCarsMod.CAR.create(ctx.getLevel());
        if (car == null) return InteractionResult.FAIL;
        Vec3 click = ctx.getClickLocation();
        car.setPos(click.x, click.y + 0.45, click.z);
        car.setOrientation(Q4.fromMinecraftYaw(ctx.getRotation()));
        ctx.getLevel().addFreshEntity(car);
        if (ctx.getPlayer() == null || !ctx.getPlayer().getAbilities().instabuild) ctx.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }
}
