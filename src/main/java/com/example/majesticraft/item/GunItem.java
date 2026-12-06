package com.example.majesticraft.item;

import com.example.majesticraft.MajesticraftMod;
import com.example.majesticraft.entity.BulletEntity;
import net.fabricmc.fabric.api.item.v1.FabricItem;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.UseAction;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.function.BiConsumer;

/** Left click shoots (hold it for automatic fire), R reloads. Shooting goes through a packet, see MajesticraftMod. */
public class GunItem extends Item implements FabricItem {
    /** Set by the client to apply recoil; does nothing on a dedicated server. */
    public static BiConsumer<LivingEntity, GunItem> clientShotListener = (user, gun) -> { };

    private static final String AMMO = "Ammo";
    private static final String RELOAD_END = "ReloadEnd";

    private final float damage;
    private final int fireInterval;
    private final int magazine;
    private final int reloadTicks;
    private final float bulletSpeed;
    private final float spread;
    private final float recoil;
    private final boolean automatic;
    private final Item ammoItem;
    private final SoundEvent shotSound;
    private final SoundEvent reloadSound;

    public GunItem(Settings settings, float damage, int fireInterval, int magazine, int reloadTicks,
                   float bulletSpeed, float spread, float recoil, boolean automatic,
                   Item ammoItem, SoundEvent shotSound, SoundEvent reloadSound) {
        super(settings);
        this.damage = damage;
        this.fireInterval = fireInterval;
        this.magazine = magazine;
        this.reloadTicks = reloadTicks;
        this.bulletSpeed = bulletSpeed;
        this.spread = spread;
        this.recoil = recoil;
        this.automatic = automatic;
        this.ammoItem = ammoItem;
        this.shotSound = shotSound;
        this.reloadSound = reloadSound;
    }

    /**
     * Where the barrel ends, relative to the eyes: right, down, forward (blocks). Bullets and smoke start here.
     * Must agree with the first-person gun position in FirstPersonWeaponRenderer, otherwise tracers leave
     * from the wrong place.
     */
    public Vec3d muzzleOffset() {
        return this.automatic ? new Vec3d(0.20, 0.27, 1.29) : new Vec3d(0.20, 0.23, 1.15);
    }

    public float getDamage() {
        return this.damage;
    }

    public Item getAmmoItem() {
        return this.ammoItem;
    }

    public float getRecoil() {
        return this.recoil;
    }

    public boolean isAutomatic() {
        return this.automatic;
    }

    public int getMagazine() {
        return this.magazine;
    }

    public int getReloadTicks() {
        return this.reloadTicks;
    }

    /** A gun without the tag is fully loaded. */
    public int getAmmo(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.contains(AMMO) ? nbt.getInt(AMMO) : this.magazine;
    }

    public static boolean isReloading(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.contains(RELOAD_END);
    }

    public static long getReloadEnd(ItemStack stack) {
        NbtCompound nbt = stack.getNbt();
        return nbt != null ? nbt.getLong(RELOAD_END) : 0L;
    }

    // ------------------------------------------------------------ firing

    /** Shooting is done with the LEFT mouse button through a packet (see ShootInput), so right click does nothing. */
    @Override
    public TypedActionResult<ItemStack> use(World world, PlayerEntity user, Hand hand) {
        return TypedActionResult.pass(user.getStackInHand(hand));
    }

    public int getFireInterval() {
        return this.fireInterval;
    }

    /**
     * Server only: the player pulled the trigger. {@code target} is the point under the crosshair (computed by the
     * client from the camera ray, so it is right for first person and for the over-the-shoulder camera).
     * Returns true if a bullet was fired.
     */
    public boolean tryShoot(PlayerEntity user, ItemStack stack, Vec3d target, boolean thirdPerson) {
        World world = user.getWorld();
        if (world.isClient || isReloading(stack)) {
            return false;
        }
        boolean cooling = user.getItemCooldownManager().isCoolingDown(this);
        if (getAmmo(stack) <= 0) {
            if (!cooling && !startReload(user, stack)) {
                playAt(world, user, MajesticraftMod.EMPTY, 0.8F, 1.0F);
                user.getItemCooldownManager().set(this, 8);
            }
            return false;
        }
        if (cooling) {
            return false;
        }
        fire(world, user, stack, target, thirdPerson);
        return true;
    }

    private void fire(World world, PlayerEntity user, ItemStack stack, Vec3d target, boolean thirdPerson) {
        Vec3d eye = user.getEyePos();
        Vec3d look = user.getRotationVec(1.0F);
        Vec3d right = look.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        right = right.lengthSquared() < 1.0E-4 ? new Vec3d(1.0, 0.0, 0.0) : right.normalize();
        Vec3d up = right.crossProduct(look).normalize();

        Vec3d muzzle;
        if (thirdPerson) {
            // the gun is in the hand next to the body
            double side = user.getMainArm() == Arm.RIGHT ? 1.0 : -1.0;
            muzzle = eye.add(look.multiply(0.85)).add(right.multiply(0.28 * side)).add(up.multiply(-0.32));
        } else {
            // The barrel end as seen in first person: right of, below and in front of the eyes.
            Vec3d offset = muzzleOffset();
            muzzle = eye.add(look.multiply(offset.z)).add(right.multiply(offset.x)).add(up.multiply(-offset.y));
        }
        HitResult blocked = world.raycast(new RaycastContext(eye, muzzle,
                RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.NONE, user));
        if (blocked.getType() != HitResult.Type.MISS) {
            muzzle = eye;   // gun is inside a wall: shoot from the eyes
        }
        Vec3d direction = aimDirection(eye, look, muzzle, target);

        BulletEntity bullet = new BulletEntity(world, user, this.damage);
        bullet.setPosition(muzzle.x, muzzle.y, muzzle.z);
        bullet.setVelocity(direction.x, direction.y, direction.z, this.bulletSpeed, this.spread);
        world.spawnEntity(bullet);

        if (world instanceof ServerWorld serverWorld) {
            serverWorld.spawnParticles(ParticleTypes.SMOKE, muzzle.x, muzzle.y, muzzle.z, 3, 0.03, 0.03, 0.03, 0.01);
        }
        playAt(world, user, this.shotSound, 2.5F, 0.95F + world.random.nextFloat() * 0.1F);

        if (!user.getAbilities().creativeMode) {
            stack.getOrCreateNbt().putInt(AMMO, getAmmo(stack) - 1);
        }
    }

    /** The shot goes through the point under the crosshair; anything odd falls back to "straight ahead". */
    private static Vec3d aimDirection(Vec3d eye, Vec3d look, Vec3d muzzle, Vec3d target) {
        Vec3d fallback = eye.add(look.multiply(40.0)).subtract(muzzle).normalize();
        if (target == null || !Double.isFinite(target.x) || !Double.isFinite(target.y) || !Double.isFinite(target.z)
                || target.squaredDistanceTo(eye) > 256.0 * 256.0) {
            return fallback;
        }
        Vec3d wanted = target.subtract(muzzle);
        if (wanted.lengthSquared() < 1.0 || wanted.normalize().dotProduct(look) < 0.6) {
            return fallback;
        }
        return wanted.normalize();
    }

    // ------------------------------------------------------------ reloading

    /** Server only. Returns false if there is nothing to reload. */
    public boolean startReload(PlayerEntity player, ItemStack stack) {
        World world = player.getWorld();
        if (world.isClient || isReloading(stack) || getAmmo(stack) >= this.magazine) {
            return false;
        }
        if (!player.getAbilities().creativeMode && player.getInventory().count(this.ammoItem) <= 0) {
            return false;
        }
        stack.getOrCreateNbt().putLong(RELOAD_END, world.getTime() + this.reloadTicks);
        player.getItemCooldownManager().set(this, this.reloadTicks);
        player.stopUsingItem();
        playAt(world, player, this.reloadSound, 1.0F, 1.0F);
        return true;
    }

    @Override
    public void inventoryTick(ItemStack stack, World world, Entity entity, int slot, boolean selected) {
        if (world.isClient || !isReloading(stack) || !(entity instanceof PlayerEntity player)) {
            return;
        }
        if (!selected) {
            stack.getOrCreateNbt().remove(RELOAD_END);   // switching weapons cancels the reload
            return;
        }
        if (world.getTime() < getReloadEnd(stack)) {
            return;
        }
        int ammo = getAmmo(stack);
        if (player.getAbilities().creativeMode) {
            ammo = this.magazine;
        } else {
            PlayerInventory inventory = player.getInventory();
            for (int i = 0; i < inventory.size() && ammo < this.magazine; i++) {
                ItemStack candidate = inventory.getStack(i);
                if (candidate.isOf(this.ammoItem)) {
                    int taken = Math.min(candidate.getCount(), this.magazine - ammo);
                    candidate.decrement(taken);
                    ammo += taken;
                }
            }
        }
        stack.getOrCreateNbt().putInt(AMMO, ammo);
        stack.getOrCreateNbt().remove(RELOAD_END);
    }

    private static void playAt(World world, Entity at, SoundEvent sound, float volume, float pitch) {
        world.playSound(null, at.getX(), at.getEyeY(), at.getZ(), sound, SoundCategory.PLAYERS, volume, pitch);
    }

    // ------------------------------------------------------------ item behaviour

    @Override
    public UseAction getUseAction(ItemStack stack) {
        return UseAction.NONE;
    }

    @Override
    public boolean canMine(BlockState state, World world, BlockPos pos, PlayerEntity miner) {
        return !miner.isCreative();
    }

    /** Fabric hook: do not replay the "equip" animation every time the ammo counter changes. */
    @Override
    public boolean allowNbtUpdateAnimation(PlayerEntity player, Hand hand, ItemStack oldStack, ItemStack newStack) {
        return false;
    }
}
