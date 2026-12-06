package com.example.majesticraft.entity;

import com.example.majesticraft.MajesticraftMod;
import net.minecraft.block.BlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.particle.BlockStateParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

/** A fast projectile without gravity. Its renderer draws it as a tracer. */
public class BulletEntity extends ProjectileEntity {
    private static final int LIFETIME = 30;
    private float damage = 4.0F;

    public BulletEntity(EntityType<? extends BulletEntity> type, World world) {
        super(type, world);
    }

    public BulletEntity(World world, LivingEntity owner, float damage) {
        this(MajesticraftMod.BULLET, world);
        this.setOwner(owner);
        this.damage = damage;
    }

    @Override
    protected void initDataTracker() {
    }

    @Override
    public void tick() {
        super.tick();
        HitResult hit = ProjectileUtil.getCollision(this, this::canHit);
        if (hit.getType() != HitResult.Type.MISS) {
            this.onCollision(hit);
        }
        if (this.isRemoved()) {
            return;
        }
        Vec3d velocity = this.getVelocity();
        this.setPosition(this.getX() + velocity.x, this.getY() + velocity.y, this.getZ() + velocity.z);
        if (!this.getWorld().isClient && this.age > LIFETIME) {
            this.discard();
        }
    }

    @Override
    protected void onEntityHit(EntityHitResult hit) {
        super.onEntityHit(hit);
        if (!this.getWorld().isClient) {
            Entity target = hit.getEntity();
            LivingEntity shooter = this.getOwner() instanceof LivingEntity living ? living : null;
            if (target instanceof LivingEntity) {
                target.timeUntilRegen = 0;   // otherwise automatic fire is mostly ignored
            }
            target.damage(this.getDamageSources().mobProjectile(this, shooter), this.damage);
        }
        this.discard();
    }

    @Override
    protected void onBlockHit(BlockHitResult hit) {
        super.onBlockHit(hit);
        if (this.getWorld() instanceof ServerWorld serverWorld) {
            BlockState state = serverWorld.getBlockState(hit.getBlockPos());
            Vec3d pos = hit.getPos();
            serverWorld.spawnParticles(new BlockStateParticleEffect(ParticleTypes.BLOCK, state),
                    pos.x, pos.y, pos.z, 8, 0.05, 0.05, 0.05, 0.02);
        }
        this.discard();
    }

    @Override
    public boolean shouldRender(double distance) {
        return distance < 128.0 * 128.0;
    }
}
