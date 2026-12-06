package com.example.majesticraft.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.block.BlockState;
import net.minecraft.block.MapColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkStatus;
import org.joml.Matrix4f;

/**
 * Rectangular top-down minimap (GTA V style: it turns with the player, "N" shows north, blips for enemies).
 * The terrain is sampled from the loaded chunks into a 192x192 texture, a few rows per tick, and swapped in when a
 * full pass is done, so it is cheap and never shows half-updated frames.
 */
public final class MiniMap {
    private static final int TEX = 192;
    private static final int ROWS_PER_TICK = 12;
    private static final Identifier TEXTURE_ID = new Identifier("majesticraft", "minimap");

    /** Gui pixels per block. */
    public static float zoom = 1.25F;

    private static NativeImageBackedTexture texture;
    private static final int[] back = new int[TEX * TEX];
    private static final int[] heights = new int[TEX * TEX];
    private static int backX;
    private static int backZ;
    private static int shownX;
    private static int shownZ;
    private static int row;
    private static boolean ready;
    private static RegistryKey<World> dimension;

    private MiniMap() {
    }

    // ------------------------------------------------------------ sampling (every tick)

    public static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        ClientPlayerEntity player = client.player;
        if (world == null || player == null) {
            ready = false;
            row = 0;
            dimension = null;
            return;
        }
        if (dimension != world.getRegistryKey()) {
            dimension = world.getRegistryKey();
            ready = false;
            row = 0;
        }
        if (texture == null) {
            texture = new NativeImageBackedTexture(TEX, TEX, true);
            texture.setFilter(true, false);
            client.getTextureManager().registerTexture(TEXTURE_ID, texture);
        }
        if (row == 0) {
            backX = player.getBlockX() - TEX / 2;
            backZ = player.getBlockZ() - TEX / 2;
        }
        int playerY = player.getBlockY();
        for (int i = 0; i < ROWS_PER_TICK && row < TEX; i++, row++) {
            scanRow(world, row, playerY);
        }
        if (row >= TEX) {
            NativeImage image = texture.getImage();
            if (image != null) {
                for (int r = 0; r < TEX; r++) {
                    for (int c = 0; c < TEX; c++) {
                        image.setColor(c, r, back[r * TEX + c]);   // ABGR, same as what scanRow writes
                    }
                }
                texture.upload();
                shownX = backX;
                shownZ = backZ;
                ready = true;
            }
            row = 0;
        }
    }

    private static void scanRow(ClientWorld world, int r, int playerY) {
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int z = backZ + r;
        int lastChunkX = Integer.MIN_VALUE;
        Chunk chunk = null;
        boolean ceiling = world.getDimension().hasCeiling();
        int minY = world.getBottomY();
        for (int c = 0; c < TEX; c++) {
            int x = backX + c;
            int idx = r * TEX + c;
            int chunkX = x >> 4;
            if (chunkX != lastChunkX) {
                chunk = world.getChunk(chunkX, z >> 4, ChunkStatus.FULL, false);
                lastChunkX = chunkX;
            }
            if (chunk == null) {
                back[idx] = 0;
                heights[idx] = 0;
                continue;
            }
            int top = chunk.sampleHeightmap(Heightmap.Type.MOTION_BLOCKING, x, z);
            int startY = ceiling ? Math.min(top + 2, playerY + 6) : top + 2;
            int waterDepth = 0;
            int surfaceY = Integer.MIN_VALUE;
            MapColor found = null;
            int foundY = startY;
            for (int y = startY, steps = 0; y >= minY && steps < 48; y--, steps++) {
                pos.set(x, y, z);
                BlockState state = chunk.getBlockState(pos);
                if (state.isAir()) {
                    continue;
                }
                if (state.getFluidState().isIn(FluidTags.WATER)) {
                    if (surfaceY == Integer.MIN_VALUE) {
                        surfaceY = y;
                    }
                    waterDepth++;
                    continue;
                }
                MapColor color = state.getMapColor(world, pos);
                if (color == MapColor.CLEAR) {
                    continue;
                }
                found = color;
                foundY = y;
                break;
            }
            int h = waterDepth > 0 ? surfaceY : foundY;
            heights[idx] = h;
            if (found == null && waterDepth == 0) {
                back[idx] = 0;
                continue;
            }
            // relief shading from the height difference to the north and west neighbours
            float diff = 0.0F;
            if (r > 0 && c > 0 && waterDepth == 0) {
                diff = ((h - heights[idx - TEX]) + (h - heights[idx - 1])) * 0.5F;
            }
            float shade = MathHelper.clamp(0.92F + diff * 0.09F, 0.60F, 1.20F);
            int rgb;
            if (waterDepth > 0) {
                // dark blue-grey water, darker where it is deep
                float d = MathHelper.clamp(1.0F - waterDepth * 0.045F, 0.55F, 1.0F);
                rgb = scale(0x34485C, d);
            } else {
                // GPS style: terrain becomes light-to-dark grey, with a faint cool tint
                int cr = (found.color >> 16) & 255;
                int cg = (found.color >> 8) & 255;
                int cb = found.color & 255;
                float lum = (0.30F * cr + 0.59F * cg + 0.11F * cb) / 255.0F;
                float g = (0.20F + 0.60F * lum) * shade;
                int gr = MathHelper.clamp((int) (g * 238.0F), 0, 255);
                int gg = MathHelper.clamp((int) (g * 242.0F), 0, 255);
                int gb = MathHelper.clamp((int) (g * 250.0F), 0, 255);
                rgb = (gr << 16) | (gg << 8) | gb;
            }
            back[idx] = 0xFF000000 | ((rgb & 0xFF) << 16) | (rgb & 0xFF00) | ((rgb >> 16) & 0xFF);   // RGB -> ABGR
        }
    }

    private static int scale(int rgb, float f) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * f));
        int g = Math.min(255, (int) (((rgb >> 8) & 255) * f));
        int b = Math.min(255, (int) ((rgb & 255) * f));
        return (r << 16) | (g << 8) | b;
    }

    private static int mixRgb(int a, int b, float t) {
        int r = (int) MathHelper.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) MathHelper.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) MathHelper.lerp(t, a & 255, b & 255);
        return (r << 16) | (g << 8) | bl;
    }

    // ------------------------------------------------------------ drawing

    private static final float TILT = 0.80F;         // vertical squash of the tilted map
    private static final float DEPTH = 0.006F;       // perspective: farther ahead = smaller
    private static final int CELL = 8;               // texels per mesh cell

    /** A straight line made of small squares (used for the route). */
    static void line(DrawContext context, float x1, float y1, float x2, float y2, int color, int thick) {
        int steps = (int) Math.max(1.0F, Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1)));
        if (steps > 4000) {
            return;
        }
        int half = thick / 2;
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            int x = Math.round(x1 + (x2 - x1) * t);
            int y = Math.round(y1 + (y2 - y1) * t);
            context.fill(x - half, y - half, x - half + thick, y - half + thick, color);
        }
    }

    /** Draws the map frame and the tilted, rotating terrain. No icons: only the map, the north mark and the arrow. */
    public static void render(DrawContext context, MinecraftClient client, int x, int y, int w, int h,
                              float tickDelta) {
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null) {
            return;
        }
        // frame: dark outline, light inner line (like the reference)
        context.fill(x - 2, y - 2, x + w + 2, y + h + 2, 0xFF08090B);
        context.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF9CA3AD);
        context.fill(x, y, x + w, y + h, 0xFF171B21);

        float px = (float) MathHelper.lerp(tickDelta, player.prevX, player.getX());
        float pz = (float) MathHelper.lerp(tickDelta, player.prevZ, player.getZ());
        float playerYaw = player.getYaw(tickDelta);
        float yaw = CameraController.mapYaw(playerYaw);                 // the map follows the camera, not the head
        float rad = -(yaw + 180.0F) * MathHelper.RADIANS_PER_DEGREE;   // forward goes to the top
        float cos = MathHelper.cos(rad);
        float sin = MathHelper.sin(rad);
        float cx = x + w / 2.0F;
        float cyPlayer = y + h * 0.70F;                                 // the player stands in the lower part

        context.enableScissor(x, y, x + w, y + h);
        if (ready && texture != null) {
            drawTerrain(context, cx, cyPlayer, cos, sin, px - shownX, pz - shownZ);
        }
        // route to the marker (purple), through the same tilted projection as the terrain
        if (Waypoints.active && Waypoints.route.size() > 1) {
            float[] prev = null;
            for (double[] point : Waypoints.route) {
                float dx = (float) (point[0] - px);
                float dz = (float) (point[1] - pz);
                float ahead = -(dx * sin + dz * cos);
                float depth = Math.max(0.3F, 1.0F + DEPTH * ahead);
                float sx = cx + (dx * cos - dz * sin) * zoom / depth;
                float sy = cyPlayer - ahead * zoom * TILT / depth;
                float[] cur = {sx, sy};
                if (prev != null) {
                    line(context, prev[0], prev[1], cur[0], cur[1], 0xFF000000, 4);
                }
                prev = cur;
            }
            prev = null;
            for (double[] point : Waypoints.route) {
                float dx = (float) (point[0] - px);
                float dz = (float) (point[1] - pz);
                float ahead = -(dx * sin + dz * cos);
                float depth = Math.max(0.3F, 1.0F + DEPTH * ahead);
                float[] cur = {cx + (dx * cos - dz * sin) * zoom / depth, cyPlayer - ahead * zoom * TILT / depth};
                if (prev != null) {
                    line(context, prev[0], prev[1], cur[0], cur[1], 0xFFB066FF, 2);
                }
                prev = cur;
            }
        }
        // soft darkening at the far (top) edge, like a horizon
        for (int i = 0; i < 10; i++) {
            int alpha = (int) (150 * (1.0F - i / 10.0F) * (1.0F - i / 10.0F));
            context.fill(x, y + i * 2, x + w, y + i * 2 + 2, (alpha << 24) | 0x0B0D10);
        }

        // player arrow (white with a dark outline): points where the character faces, relative to the map, which is
        // turned with the camera. Without free look both are the same, so it points up like before.
        drawArrow(context, Math.round(cx), Math.round(cyPlayer), MathHelper.wrapDegrees(playerYaw - yaw));
        context.disableScissor();

        // rounded top corners
        int corner = 0xFF08090B;
        for (int k = 0; k < 3; k++) {
            int len = 3 - k;
            context.fill(x - 2, y - 2 + k, x - 2 + len, y - 1 + k, corner);
            context.fill(x + w + 2 - len, y - 2 + k, x + w + 2, y - 1 + k, corner);
        }

        // north mark: a small dark circle with "N" on the edge, moves around as you turn
        float nx = sin;
        float ny = -cos;
        float limit = Math.min((w / 2.0F - 9.0F) / Math.max(Math.abs(nx), 0.001F),
                (h * 0.5F - 9.0F) / Math.max(Math.abs(ny), 0.001F));
        int mx = Math.round(cx + nx * limit);
        int my = Math.round(y + h / 2.0F + ny * limit);
        context.fill(mx - 5, my - 4, mx + 6, my + 5, 0xFF000000);
        context.fill(mx - 4, my - 5, mx + 5, my + 6, 0xFF000000);
        context.fill(mx - 4, my - 4, mx + 5, my + 5, 0xFF2B3038);
        context.drawCenteredTextWithShadow(client.textRenderer, "N", mx, my - 4, 0xFFFFFF);
    }

    /** A filled triangle (tip, two back corners), turned clockwise by {@code degrees}, with a dark outline. */
    private static void drawArrow(DrawContext context, int ax, int ay, float degrees) {
        float rad = degrees * MathHelper.RADIANS_PER_DEGREE;
        float cos = MathHelper.cos(rad);
        float sin = MathHelper.sin(rad);
        // outline: the same triangle, a little bigger
        arrowShape(context, ax, ay, cos, sin, 1.45F, 0xFF000000);
        arrowShape(context, ax, ay, cos, sin, 1.0F, 0xFFFFFFFF);
    }

    private static void arrowShape(DrawContext context, int ax, int ay, float cos, float sin, float scale, int color) {
        // local corners (x right, y down), the tip is at the top
        float[][] local = {{0.0F, -6.5F}, {4.5F, 5.0F}, {0.0F, 2.5F}, {-4.5F, 5.0F}};
        float[] px = new float[4];
        float[] py = new float[4];
        for (int i = 0; i < 4; i++) {
            float lx = local[i][0] * scale;
            float ly = (local[i][1]) * scale;
            px[i] = lx * cos - ly * sin;
            py[i] = lx * sin + ly * cos;
        }
        for (int y = -11; y <= 11; y++) {
            for (int x = -11; x <= 11; x++) {
                float fx = x + 0.5F;
                float fy = y + 0.5F;
                // inside the arrow-head = inside triangle (tip, right, centre) or (tip, centre, left)
                if (inside(fx, fy, px[0], py[0], px[1], py[1], px[2], py[2])
                        || inside(fx, fy, px[0], py[0], px[2], py[2], px[3], py[3])) {
                    context.fill(ax + x, ay + y, ax + x + 1, ay + y + 1, color);
                }
            }
        }
    }

    private static boolean inside(float x, float y, float x1, float y1, float x2, float y2, float x3, float y3) {
        float d1 = (x - x2) * (y1 - y2) - (x1 - x2) * (y - y2);
        float d2 = (x - x3) * (y2 - y3) - (x2 - x3) * (y - y3);
        float d3 = (x - x1) * (y3 - y1) - (x3 - x1) * (y - y1);
        boolean neg = d1 < 0 || d2 < 0 || d3 < 0;
        boolean pos = d1 > 0 || d2 > 0 || d3 > 0;
        return !(neg && pos);
    }

    /** The terrain texture drawn as a grid of small quads put through a simple perspective, so the map looks tilted. */
    private static void drawTerrain(DrawContext context, float cx, float cyPlayer, float cos, float sin,
                                    float tx, float tz) {
        Matrix4f matrix = context.getMatrices().peek().getPositionMatrix();
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        RenderSystem.setShader(GameRenderer::getPositionTexProgram);
        RenderSystem.setShaderTexture(0, TEXTURE_ID);
        RenderSystem.enableBlend();
        buffer.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
        for (int r = 0; r < TEX; r += CELL) {
            for (int c = 0; c < TEX; c += CELL) {
                vertex(buffer, matrix, c, r, cx, cyPlayer, cos, sin, tx, tz);
                vertex(buffer, matrix, c, r + CELL, cx, cyPlayer, cos, sin, tx, tz);
                vertex(buffer, matrix, c + CELL, r + CELL, cx, cyPlayer, cos, sin, tx, tz);
                vertex(buffer, matrix, c + CELL, r, cx, cyPlayer, cos, sin, tx, tz);
            }
        }
        BufferRenderer.drawWithGlobalProgram(buffer.end());
    }

    private static void vertex(BufferBuilder buffer, Matrix4f matrix, int c, int r, float cx, float cyPlayer,
                               float cos, float sin, float tx, float tz) {
        float dx = c - tx;                       // blocks east of the player
        float dz = r - tz;                       // blocks south of the player
        float sx = dx * cos - dz * sin;          // rotated so that "forward" is up
        float sy = dx * sin + dz * cos;          // down on screen
        float ahead = -sy;
        float depth = Math.max(0.3F, 1.0F + DEPTH * ahead);
        float screenX = cx + sx * zoom / depth;
        float screenY = cyPlayer - ahead * zoom * TILT / depth;
        buffer.vertex(matrix, screenX, screenY, 0.0F).texture(c / (float) TEX, r / (float) TEX).next();
    }
}
