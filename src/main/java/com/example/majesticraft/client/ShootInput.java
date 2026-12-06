package com.example.majesticraft.client;

import com.example.majesticraft.MajesticraftMod;
import com.example.majesticraft.item.GunItem;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

/**
 * Shooting with the left mouse button. While a gun is in the main hand the vanilla attack / block breaking is
 * cancelled (see MajesticraftClient) and the button is turned into a "trigger" packet instead: a click for the
 * revolver, a packet every tick while the button is held for the Carbine Rifle (the server enforces the fire rate).
 */
public final class ShootInput {
    private static final double RANGE = 128.0;

    private static boolean previouslyDown;
    private static boolean tap;          // a press that started and ended between two ticks
    private static int localCooldown;    // for the recoil animation only; the server decides about real shots

    private ShootInput() {
    }

    /** Called from MouseMixin on every mouse button press. */
    public static void onMousePress(int button) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.currentScreen == null && client.options.attackKey.matchesMouse(button)) {
            tap = true;
        }
    }

    public static boolean holdsGun(MinecraftClient client) {
        return client.player != null && client.player.getMainHandStack().getItem() instanceof GunItem;
    }

    public static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (localCooldown > 0) {
            localCooldown--;
        }
        boolean down = client.options.attackKey.isPressed();
        boolean active = player != null && client.world != null && client.currentScreen == null
                && client.mouse.isCursorLocked() && !player.isSpectator();
        ItemStack stack = active ? player.getMainHandStack() : ItemStack.EMPTY;
        if (!(stack.getItem() instanceof GunItem gun)) {
            previouslyDown = down;
            tap = false;
            return;
        }
        if (down && client.interactionManager != null) {
            client.interactionManager.cancelBlockBreaking();   // the gun never breaks blocks
        }
        boolean click = tap || (down && !previouslyDown);
        boolean want = gun.isAutomatic() ? (down || click) : click;
        previouslyDown = down;
        tap = false;
        if (!want) {
            return;
        }

        Vec3d target = aimPoint(client, player);
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeDouble(target.x);
        buf.writeDouble(target.y);
        buf.writeDouble(target.z);
        buf.writeBoolean(!client.options.getPerspective().isFirstPerson());
        ClientPlayNetworking.send(MajesticraftMod.SHOOT_PACKET, buf);

        // local recoil / animation, in step with what the server will accept
        if (localCooldown <= 0 && !GunItem.isReloading(stack) && gun.getAmmo(stack) > 0) {
            GunItem.clientShotListener.accept(player, gun);
            localCooldown = gun.getFireInterval();
        }
    }

    /**
     * The point under the crosshair: a ray from the camera (the eyes in first person, the shoulder camera in third
     * person) through the screen centre, stopped by blocks and by the first entity it meets.
     */
    private static Vec3d aimPoint(MinecraftClient client, ClientPlayerEntity player) {
        Vec3d from = client.gameRenderer.getCamera().getPos();
        Vec3d direction = CameraController.cameraLook() != null ? CameraController.cameraLook() : player.getRotationVec(1.0F);
        Vec3d end = from.add(direction.multiply(RANGE));

        HitResult blocks = client.world.raycast(new RaycastContext(from, end, RaycastContext.ShapeType.COLLIDER,
                RaycastContext.FluidHandling.NONE, player));
        Vec3d stop = blocks.getType() == HitResult.Type.MISS ? end : blocks.getPos();

        Box box = new Box(from, stop).expand(1.0);
        EntityHitResult entity = ProjectileUtil.raycast(player, from, stop, box,
                e -> !e.isSpectator() && e.canHit(), from.squaredDistanceTo(stop));
        if (entity != null) {
            Entity hit = entity.getEntity();
            if (hit != player) {
                return entity.getPos();
            }
        }
        return stop;
    }
}
