package com.example.majesticraft.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;

/**
 * The map marker and the route to it. The route is found with A* over a coarse grid (4x4 blocks) of the remembered
 * map: it avoids water and cliffs where it knows them and goes straight through places it has not seen yet.
 */
public final class Waypoints {
    public static boolean active;
    public static double x;
    public static double z;
    /** Route points {x, z} in world coordinates, from the player to the marker. */
    public static List<double[]> route = new ArrayList<>();

    private static double fromX;
    private static double fromZ;
    private static int age;

    private Waypoints() {
    }

    public static void set(double wx, double wz) {
        active = true;
        x = wx;
        z = wz;
        route = new ArrayList<>();
        age = 1000;       // compute on the next tick
    }

    public static void clear() {
        active = false;
        route = new ArrayList<>();
    }

    public static double distanceTo(ClientPlayerEntity player) {
        return Math.hypot(x - player.getX(), z - player.getZ());
    }

    public static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (!active || player == null) {
            return;
        }
        if (distanceTo(player) < 4.0) {
            clear();                              // arrived
            return;
        }
        age++;
        if (route.isEmpty() || age > 100 || Math.hypot(player.getX() - fromX, player.getZ() - fromZ) > 12.0) {
            recompute(player);
        }
    }

    private static final int CELL = 4;
    private static final int G = BigMap.N / CELL;

    private static void recompute(ClientPlayerEntity player) {
        age = 0;
        fromX = player.getX();
        fromZ = player.getZ();
        List<double[]> straight = new ArrayList<>();
        straight.add(new double[]{fromX, fromZ});
        straight.add(new double[]{x, z});
        if (!BigMap.ready()) {
            route = straight;
            return;
        }
        int sx = (int) Math.floor((fromX - BigMap.regionX) / CELL);
        int sz = (int) Math.floor((fromZ - BigMap.regionZ) / CELL);
        int gx = (int) Math.floor((x - BigMap.regionX) / CELL);
        int gz = (int) Math.floor((z - BigMap.regionZ) / CELL);
        if (!inGrid(sx, sz) || !inGrid(gx, gz)) {
            route = straight;
            return;
        }
        int start = sz * G + sx;
        int goal = gz * G + gx;
        float[] cost = new float[G * G];
        int[] parent = new int[G * G];
        boolean[] closed = new boolean[G * G];
        java.util.Arrays.fill(cost, Float.MAX_VALUE);
        java.util.Arrays.fill(parent, -1);
        PriorityQueue<float[]> open = new PriorityQueue<>((a, b) -> Float.compare(a[0], b[0]));
        cost[start] = 0.0F;
        open.add(new float[]{heuristic(sx, sz, gx, gz), start});
        int expansions = 0;
        boolean found = false;
        while (!open.isEmpty() && expansions < 80000) {
            int cur = (int) open.poll()[1];
            if (closed[cur]) {
                continue;
            }
            closed[cur] = true;
            expansions++;
            if (cur == goal) {
                found = true;
                break;
            }
            int cx = cur % G;
            int cz = cur / G;
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dz == 0) {
                        continue;
                    }
                    int nx = cx + dx;
                    int nz = cz + dz;
                    if (!inGrid(nx, nz)) {
                        continue;
                    }
                    int next = nz * G + nx;
                    if (closed[next]) {
                        continue;
                    }
                    float step = stepCost(cur, next, dx != 0 && dz != 0);
                    if (step < 0.0F) {
                        continue;
                    }
                    float total = cost[cur] + step;
                    if (total < cost[next]) {
                        cost[next] = total;
                        parent[next] = cur;
                        open.add(new float[]{total + heuristic(nx, nz, gx, gz), next});
                    }
                }
            }
        }
        if (!found) {
            route = straight;
            return;
        }
        List<double[]> cells = new ArrayList<>();
        for (int c = goal; c != -1; c = parent[c]) {
            cells.add(0, new double[]{BigMap.regionX + (c % G) * CELL + CELL / 2.0,
                    BigMap.regionZ + (c / G) * CELL + CELL / 2.0});
        }
        List<double[]> pts = new ArrayList<>();
        pts.add(new double[]{fromX, fromZ});
        for (int i = 1; i < cells.size() - 1; i++) {
            pts.add(cells.get(i));
        }
        pts.add(new double[]{x, z});
        // smooth the staircase a little (ends stay where they are)
        for (int pass = 0; pass < 2; pass++) {
            List<double[]> smooth = new ArrayList<>();
            smooth.add(pts.get(0));
            for (int i = 1; i < pts.size() - 1; i++) {
                double[] a = pts.get(i - 1);
                double[] b = pts.get(i);
                double[] c = pts.get(i + 1);
                smooth.add(new double[]{(a[0] + 2 * b[0] + c[0]) / 4.0, (a[1] + 2 * b[1] + c[1]) / 4.0});
            }
            smooth.add(pts.get(pts.size() - 1));
            pts = smooth;
        }
        route = pts;
    }

    private static boolean inGrid(int cx, int cz) {
        return cx >= 0 && cz >= 0 && cx < G && cz < G;
    }

    private static float heuristic(int ax, int az, int bx, int bz) {
        return (float) Math.hypot(ax - bx, az - bz);
    }

    /** Cost of walking into the cell, or -1 if impossible (a cliff). */
    private static float stepCost(int from, int to, boolean diagonal) {
        int fi = centerIndex(from);
        int ti = centerIndex(to);
        float base;
        switch (BigMap.kindAt(ti)) {
            case 1 -> base = 1.0F;
            case 2 -> base = 3.5F;
            case 3 -> base = 10.0F;
            default -> base = 1.3F;      // not explored yet
        }
        float penalty = 0.0F;
        if (BigMap.kindAt(fi) != 0 && BigMap.kindAt(ti) != 0) {
            int dh = Math.abs(BigMap.heightAtIndex(ti) - BigMap.heightAtIndex(fi));
            if (dh > 8) {
                return -1.0F;
            }
            penalty = 0.35F * dh;
        }
        return (diagonal ? 1.414F : 1.0F) * base + penalty;
    }

    private static int centerIndex(int cell) {
        int tx = (cell % G) * CELL + CELL / 2;
        int tz = (cell / G) * CELL + CELL / 2;
        return tz * BigMap.N + tx;
    }
}
