package com.example.majesticraft.client;

import com.example.majesticraft.entity.BulletEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

/** Draws a glowing streak behind the bullet. */
public class BulletRenderer extends EntityRenderer<BulletEntity> {
    private static final Identifier UNUSED = new Identifier("minecraft", "textures/misc/white.png");
    private static final double LENGTH = 2.8;

    public BulletRenderer(EntityRendererFactory.Context context) {
        super(context);
    }

    @Override
    public void render(BulletEntity entity, float yaw, float tickDelta, MatrixStack matrices,
                       VertexConsumerProvider vertexConsumers, int light) {
        Vec3d velocity = entity.getVelocity();
        double speed = velocity.length();
        if (speed < 0.01) {
            return;
        }
        double length = Math.min(LENGTH, (entity.age + tickDelta) * speed);
        Vec3d direction = velocity.multiply(1.0 / speed);
        Vec3d tail = direction.multiply(-length);

        Vec3d side = direction.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        side = side.lengthSquared() < 1.0E-4 ? new Vec3d(1.0, 0.0, 0.0) : side.normalize();
        Vec3d up = side.crossProduct(direction).normalize();

        VertexConsumer buffer = vertexConsumers.getBuffer(RenderLayer.getLightning());
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        // outer glow and a bright core, each as two crossed strips
        streak(buffer, matrix, tail, side.multiply(0.035), 1.0F, 0.55F, 0.1F, 0.55F);
        streak(buffer, matrix, tail, up.multiply(0.035), 1.0F, 0.55F, 0.1F, 0.55F);
        streak(buffer, matrix, tail, side.multiply(0.012), 1.0F, 0.95F, 0.7F, 1.0F);
        streak(buffer, matrix, tail, up.multiply(0.012), 1.0F, 0.95F, 0.7F, 1.0F);

        super.render(entity, yaw, tickDelta, matrices, vertexConsumers, light);
    }

    private static void streak(VertexConsumer buffer, Matrix4f matrix, Vec3d tail, Vec3d width,
                               float r, float g, float b, float a) {
        Vec3d head = Vec3d.ZERO;
        // both windings, so the strip is visible from either side
        point(buffer, matrix, head.add(width), r, g, b, a);
        point(buffer, matrix, head.subtract(width), r, g, b, a);
        point(buffer, matrix, tail, r, g, b, 0.0F);
        point(buffer, matrix, tail, r, g, b, 0.0F);

        point(buffer, matrix, tail, r, g, b, 0.0F);
        point(buffer, matrix, tail, r, g, b, 0.0F);
        point(buffer, matrix, head.subtract(width), r, g, b, a);
        point(buffer, matrix, head.add(width), r, g, b, a);
    }

    private static void point(VertexConsumer buffer, Matrix4f matrix, Vec3d p, float r, float g, float b, float a) {
        buffer.vertex(matrix, (float) p.x, (float) p.y, (float) p.z).color(r, g, b, a).next();
    }

    @Override
    public Identifier getTexture(BulletEntity entity) {
        return UNUSED;
    }
}
