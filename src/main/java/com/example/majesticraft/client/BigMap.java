package com.example.majesticraft.client;

import com.example.majesticraft.MajesticraftMod;
import net.minecraft.block.BlockState;
import net.minecraft.block.MapColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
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

import java.util.Arrays;

/**
 * The big map shown in the pause menu: a 1024x1024 block area around where you started. Everything that was ever
 * loaded while you walked around stays on the map (it is remembered for the game session), so it works like an
 * explored map. Look: dark land and light water, like the reference. The same data is used to find a route.
 */
public final class BigMap {
    public static final int N = 1024;
    public static final Identifier TEXTURE_ID = new Identifier(MajesticraftMod.MOD_ID, "bigmap");

    private static final int HALF = 256;           // the window around the player that is refreshed
    private static NativeImageBackedTexture texture;
    private static final int[] heights = new int[N * N];
    private static final byte[] kinds = new byte[N * N];   // 0 unknown, 1 land, 2 shallow water, 3 deep water
    private static boolean hasRegion;
    private static boolean dirty;
    private static int cursor;
    private static RegistryKey<World> dimension;
    public static int regionX;
    public static int regionZ;

    private BigMap() {
    }

    public static boolean ready() {
        return hasRegion && texture != null;
    }

    public static int kindAt(int idx) {
        return kinds[idx];
    }

    public static int heightAtIndex(int idx) {
        return heights[idx];
    }

    public static void upload() {
        if (dirty && texture != null) {
            texture.upload();
            dirty = false;
        }
    }

    private static void reset(MinecraftClient client, ClientPlayerEntity player) {
        if (texture == null) {
            texture = new NativeImageBackedTexture(N, N, true);
            texture.setFilter(true, false);
            client.getTextureManager().registerTexture(TEXTURE_ID, texture);
        }
        Arrays.fill(heights, 0);
        Arrays.fill(kinds, (byte) 0);
        NativeImage image = texture.getImage();
        if (image != null) {
            image.fillRect(0, 0, N, N, 0);
        }
        regionX = player.getBlockX() - N / 2;
        regionZ = player.getBlockZ() - N / 2;
        hasRegion = true;
        cursor = 0;
        dirty = true;
    }

    /** Every tick: refresh a few rows around the player (more while the menu is open). */
    public static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        ClientPlayerEntity player = client.player;
        if (world == null || player == null) {
            hasRegion = false;
            dimension = null;
            return;
        }
        if (dimension != world.getRegistryKey()) {
            dimension = world.getRegistryKey();
            hasRegion = false;
            Waypoints.clear();
        }
        int px = player.getBlockX();
        int pz = player.getBlockZ();
        if (!hasRegion || Math.abs(px - (regionX + N / 2)) > 400 || Math.abs(pz - (regionZ + N / 2)) > 400) {
            reset(client, player);
        }
        int rows = client.currentScreen instanceof PauseMenuScreen ? 28 : 3;
        int x0 = Math.max(regionX, px - HALF);
        int x1 = Math.min(regionX + N - 1, px + HALF);
        boolean ceiling = world.getDimension().hasCeiling();
        int minY = world.getBottomY();
        for (int i = 0; i < rows; i++) {
            int z = pz - HALF + cursor;
            cursor = (cursor + 1) % (2 * HALF + 1);
            if (z >= regionZ && z < regionZ + N) {
                scanRow(world, z, x0, x1, player.getBlockY(), ceiling, minY);
            }
        }
    }

    private static void scanRow(ClientWorld world, int z, int x0, int x1, int playerY, boolean ceiling, int minY) {
        NativeImage image = texture.getImage();
        if (image == null) {
            return;
        }
        BlockPos.Mutable pos = new BlockPos.Mutable();
        int lastChunkX = Integer.MIN_VALUE;
        Chunk chunk = null;
        for (int x = x0; x <= x1; x++) {
            int chunkX = x >> 4;
            if (chunkX != lastChunkX) {
                chunk = world.getChunk(chunkX, z >> 4, ChunkStatus.FULL, false);
                lastChunkX = chunkX;
            }
            if (chunk == null) {
                continue;                       // not loaded: keep what we remembered
            }
            int top = chunk.sampleHeightmap(Heightmap.Type.MOTION_BLOCKING, x, z);
            int startY = ceiling ? Math.min(top + 2, playerY + 6) : top + 2;
            int water = 0;
            int surface = Integer.MIN_VALUE;
            MapColor found = null;
            int foundY = startY;
            for (int y = startY, steps = 0; y >= minY && steps < 48; y--, steps++) {
                pos.set(x, y, z);
                BlockState state = chunk.getBlockState(pos);
                if (state.isAir()) {
                    continue;
                }
                if (state.getFluidState().isIn(FluidTags.WATER)) {
                    if (surface == Integer.MIN_VALUE) {
                        surface = y;
                    }
                    water++;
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
            int tx = x - regionX;
            int tz = z - regionZ;
            int idx = tz * N + tx;
            if (found == null && water == 0) {
                continue;
            }
            int h = water > 0 ? surface : foundY;
            heights[idx] = h;
            int rgb;
            if (water > 0) {
                kinds[idx] = (byte) (water > 3 ? 3 : 2);
                float depth = MathHelper.clamp(water / 14.0F, 0.0F, 1.0F);   // shallow = light, deep = darker
                rgb = mix(0xA5BFCB, 0x3E5A70, depth);
            } else {
                kinds[idx] = 1;
                float diff = 0.0F;
                if (tz > 0 && tx > 0 && kinds[idx - N] == 1 && kinds[idx - 1] == 1) {
                    diff = ((h - heights[idx - N]) + (h - heights[idx - 1])) * 0.5F;
                }
                float shade = MathHelper.clamp(0.95F + diff * 0.10F, 0.65F, 1.25F);
                float lum = (0.30F * ((found.color >> 16) & 255) + 0.59F * ((found.color >> 8) & 255)
                        + 0.11F * (found.color & 255)) / 255.0F;
                float g = (0.10F + 0.42F * lum) * shade;
                int v = MathHelper.clamp((int) (g * 255.0F), 0, 255);
                rgb = (v << 16) | (v << 8) | Math.min(255, v + 3);
            }
            image.setColor(tx, tz, 0xFF000000 | ((rgb & 0xFF) << 16) | (rgb & 0xFF00) | ((rgb >> 16) & 0xFF));
            dirty = true;
        }
    }

    private static int mix(int a, int b, float t) {
        int r = (int) MathHelper.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) MathHelper.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) MathHelper.lerp(t, a & 255, b & 255);
        return (r << 16) | (g << 8) | bl;
    }
}
