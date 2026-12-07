package com.example.majesticraft.client;

import com.example.majesticraft.MajesticraftMod;
import com.example.majesticraft.item.GunItem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.resource.ResourceType;
import org.lwjgl.glfw.GLFW;

public class MajesticraftClient implements ClientModInitializer {
    private static KeyBinding reloadKey;
    private static KeyBinding whistleKey;
    private static KeyBinding shoulderKey;
    /** F2: the main menu. The vanilla screenshot key (also F2) is moved to Print Screen once. */
    public static KeyBinding menuKey;

    @Override
    public void onInitializeClient() {
        CrosshairConfig.load();
        // knees and elbows that really bend (PlayerAnimator + Bendy-lib); harmless if Bendy-lib is not installed
        PlayerAnimBridge.init();
        // every world starts in third person
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                client.execute(() -> client.options.setPerspective(net.minecraft.client.option.Perspective.THIRD_PERSON_BACK)));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED
                .register(GtaMovement::migrateKeys);
        com.example.majesticraft.client.inv.InvLayout.load();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED
                .register(com.example.majesticraft.client.inv.QuickSlots::migrateInventoryKey);
        LoadingScreens.register();
        OptionsHook.register();
        EntityRendererRegistry.register(MajesticraftMod.BULLET, BulletRenderer::new);

        reloadKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.majesticraft.reload",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_R, "category.majesticraft"));
        whistleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.majesticraft.whistle",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, "category.majesticraft"));
        shoulderKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.majesticraft.shoulder",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_X, "category.majesticraft"));

        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.majesticraft.menu",
                InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F2, "category.majesticraft"));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STARTED
                .register(MajesticraftClient::moveScreenshotKey);

        ClientPlayNetworking.registerGlobalReceiver(com.example.majesticraft.economy.Economy.SYNC_PACKET,
                (client, handler, buf, responseSender) -> {
                    long cash = buf.readLong();
                    long bank = buf.readLong();
                    long coins = buf.readLong();
                    int kinds = buf.readVarInt();
                    java.util.Map<String, Integer> owned = new java.util.HashMap<>();
                    for (int i = 0; i < kinds; i++) {
                        String caseId = buf.readString(32);
                        owned.put(caseId, buf.readVarInt());
                    }
                    client.execute(() -> {
                        HudRenderer.cash = cash;
                        HudRenderer.bank = bank;
                        PauseMenuScreen.money = (int) Math.min(Integer.MAX_VALUE, cash);
                        CraftWallet.coins = coins;
                        CraftWallet.cases.clear();
                        CraftWallet.cases.putAll(owned);
                    });
                });

        // the prizes of the cases this player has just opened (the menu plays the roulette)
        ClientPlayNetworking.registerGlobalReceiver(com.example.majesticraft.economy.CaseSystem.CASE_RESULT_PACKET,
                (client, handler, buf, responseSender) -> {
                    String caseId = buf.readString(32);
                    int[] won = new int[Math.max(0, Math.min(16, buf.readVarInt()))];
                    for (int i = 0; i < won.length; i++) {
                        won[i] = buf.readVarInt();
                    }
                    client.execute(() -> MajesticMenuScreen.onCaseResult(caseId, won));
                });

        // everybody's drops, for the strip over the cases
        ClientPlayNetworking.registerGlobalReceiver(com.example.majesticraft.economy.CaseSystem.CASE_DROP_PACKET,
                (client, handler, buf, responseSender) -> {
                    String player = buf.readString(32);
                    String caseId = buf.readString(32);
                    int[] won = new int[Math.max(0, Math.min(16, buf.readVarInt()))];
                    for (int i = 0; i < won.length; i++) {
                        won[i] = buf.readVarInt();
                    }
                    client.execute(() -> {
                        for (int index : won) {
                            CraftWallet.addDrop(new CraftWallet.Drop(player, caseId, index));
                        }
                    });
                });

        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT
                .register((handler, client) -> CraftWallet.clear());

        GunItem.clientShotListener = WeaponAnimations::onShot;

        // Left click shoots: with a gun in the hand the vanilla attack / block breaking is cancelled.
        ClientPreAttackCallback.EVENT.register((client, player, clickCount) -> ShootInput.holdsGun(client));

        // The server tells every nearby client who whistles, so everybody sees the animation.
        ClientPlayNetworking.registerGlobalReceiver(MajesticraftMod.WHISTLE_ANIM_PACKET,
                (client, handler, buf, responseSender) -> {
                    int entityId = buf.readInt();
                    client.execute(() -> WeaponAnimations.onWhistle(entityId));
                });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            WeaponAnimations.tick(client);
            LocomotionAnimator.tick(client);
            CameraController.tick(client);
            MiniMap.tick(client);
            AimZoom.tick(client);
            BigMap.tick(client);
            Waypoints.tick(client);
            com.example.majesticraft.client.inv.QuickSlots.tick(client);
            // safety net: if the replacement in MinecraftClientMixin did not apply, swap the vanilla pause menu here
            if (PauseMenuScreen.enabled && client.currentScreen instanceof GameMenuScreen) {
                client.setScreen(new PauseMenuScreen());
            }
            if (MajesticTitleScreen.enabled && client.currentScreen != null
                    && client.currentScreen.getClass() == net.minecraft.client.gui.screen.TitleScreen.class) {
                client.setScreen(new MajesticTitleScreen());
            }
            ShootInput.tick(client);
            alignBodyWithAim(client);

            while (whistleKey.wasPressed()) {
                if (client.player != null && !client.player.isSpectator()) {
                    ClientPlayNetworking.send(MajesticraftMod.WHISTLE_PACKET, PacketByteBufs.empty());
                }
            }
            while (reloadKey.wasPressed()) {
                if (client.player != null && client.player.getMainHandStack().getItem() instanceof GunItem) {
                    ClientPlayNetworking.send(MajesticraftMod.RELOAD_PACKET, PacketByteBufs.empty());
                }
            }
            while (menuKey.wasPressed()) {
                if (MajesticMenuScreen.enabled && client.player != null && client.currentScreen == null) {
                    client.setScreen(new MajesticMenuScreen());
                }
            }
            while (shoulderKey.wasPressed()) {
                CameraController.swapShoulder();
            }
        });

        HudRenderCallback.EVENT.register(HudRenderer::render);
        HudRenderCallback.EVENT.register(com.example.majesticraft.client.inv.QuickSlots::render);
    }

    /** F2 opens the menu, so the screenshot key goes to Print Screen (only if it still is the default F2). */
    private static void moveScreenshotKey(MinecraftClient client) {
        try {
            java.nio.file.Path marker = CustomImages.folder().resolve("menu_f2.flag");
            if (java.nio.file.Files.exists(marker)) {
                return;
            }
            if (client.options.screenshotKey.isDefault()) {
                client.options.screenshotKey.setBoundKey(InputUtil.Type.KEYSYM.createFromCode(GLFW.GLFW_KEY_PRINT_SCREEN));
                KeyBinding.updateKeysByCode();
                client.options.write();
            }
            java.nio.file.Files.createDirectories(marker.getParent());
            java.nio.file.Files.writeString(marker, "1");
        } catch (java.io.IOException | RuntimeException e) {
            // not fatal: the key can be changed in the controls
        }
    }

    /** Third person with a gun: the body turns where the crosshair points, like in a shooter. */
    private static void alignBodyWithAim(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || !ShootInput.holdsGun(client) || !CameraController.isThirdPersonBack(client)
                || !CameraController.facingCamera(client)) {
            return;
        }
        player.prevBodyYaw = player.getYaw();
        player.bodyYaw = player.getYaw();
    }
}
