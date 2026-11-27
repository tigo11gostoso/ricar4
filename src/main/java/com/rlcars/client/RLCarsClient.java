package com.rlcars.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.rlcars.RLCarsMod;
import com.rlcars.entity.RocketCarEntity;
import com.rlcars.physics.CarInput;
import com.rlcars.physics.RL;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

public class RLCarsClient implements ClientModInitializer {
    static final String CAT = "key.categories.rlcars";
    static KeyMapping BOOST, AIR_ROLL, ROLL_L, ROLL_R;

    @Override
    public void onInitializeClient() {
        EntityModelLayerRegistry.registerModelLayer(CarModel.LAYER, CarModel::createBodyLayer);
        EntityRendererRegistry.register(RLCarsMod.CAR, CarRenderer::new);

        BOOST = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.rlcars.boost", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_CONTROL, CAT));
        AIR_ROLL = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.rlcars.air_roll", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, CAT));
        ROLL_L = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.rlcars.roll_left", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, CAT));
        ROLL_R = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.rlcars.roll_right", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CAT));

        RocketCarEntity.INPUT = RLCarsClient::poll;
        RocketCarEntity.SENDER = ClientPlayNetworking::send;
        RocketCarEntity.ON_LOCAL_MOUNT = () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            if (mc.player != null) mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("rlcars.hint"), true);
        };

        // Fora do carro, esvazia os "cliques" do salto para não haver saltos fantasma ao entrar.
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player == null || !(mc.player.getVehicle() instanceof RocketCarEntity))
                while (mc.options.keyJump.consumeClick()) { /* drain */ }
        });

        HudRenderCallback.EVENT.register(RLCarsClient::hud);
    }

    /** Lê o teclado. Os cliques do salto são contados por tick para não perder double-taps rápidos. */
    static CarInput poll() {
        Options o = Minecraft.getInstance().options;
        double thr = (o.keyUp.isDown() ? 1 : 0) - (o.keyDown.isDown() ? 1 : 0);
        double steer = (o.keyRight.isDown() ? 1 : 0) - (o.keyLeft.isDown() ? 1 : 0);
        int presses = 0;
        while (o.keyJump.consumeClick()) presses++;
        boolean held = o.keyJump.isDown() || presses > 0;
        return new CarInput(thr, steer, held, Math.min(presses, 3),
            BOOST.isDown(), AIR_ROLL.isDown(), ROLL_L.isDown(), ROLL_R.isDown());
    }

    private static void hud(GuiGraphics g, net.minecraft.client.DeltaTracker dt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !(mc.player.getVehicle() instanceof RocketCarEntity car)) return;
        int w = g.guiWidth(), h = g.guiHeight();
        int bw = 120, bh = 8, x = w / 2 - bw / 2, y = h - 52;
        double boost = car.getBoostForHud();
        g.fill(x - 1, y - 1, x + bw + 1, y + bh + 1, 0xAA000000);
        g.fill(x, y, x + (int) (bw * boost / 100.0), y + bh, car.sim.supersonic ? 0xFFFFE066 : 0xFFFF8A00);
        g.drawCenteredString(mc.font, String.format("BOOST %d", (int) Math.round(boost)), w / 2, y - 11, 0xFFFFFF);
        double v = car.isLocalDriver() ? car.sim.speed() : car.getDeltaMovement().length() * 20;
        g.drawCenteredString(mc.font, String.format("%d uu/s  (%.1f blocos/s)%s", Math.round(v / RL.U), v,
            car.sim.supersonic ? "  SUPERSONIC" : ""), w / 2, y + 12, 0xFFFFFF);
    }
}
