package com.example.majesticraft.client.inv;

import com.example.majesticraft.MajesticraftMod;
import com.example.majesticraft.inventory.InventoryActions;
import com.example.majesticraft.item.GunItem;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;

import static net.minecraft.client.resource.language.I18n.translate;

/**
 * The grid inventory (key I): "Surroundings" (items lying nearby) on the left, the character with equipment, bars,
 * the held item and three quick slots in the middle, the backpack grid on the right.
 * <ul>
 *   <li>Left mouse button: hold and drag an item, Space turns it while it is held;</li>
 *   <li>right mouse button: menu (use / split / drop);</li>
 *   <li>hover: description, figures and weight;</li>
 *   <li>1 / 2 / 3 over an item: put it into that quick slot.</li>
 * </ul>
 * The stacks stay in the vanilla inventory; the screen is built on the vanilla slot clicks, so the server needs no
 * extra code for moving, splitting and dropping. Positions in the grid are kept by {@link InvLayout}.
 */
public final class GridInventoryScreen extends HandledScreen<PlayerScreenHandler> {
    /** Set to false to get the vanilla inventory back. */
    public static boolean enabled = true;

    private static final int VIS_ROWS = 15;
    private static final int COLS = InvLayout.COLS;
    private static final Identifier ICONS = new Identifier("textures/gui/icons.png");

    private static final int C_DIM = 0xB2101010;
    private static final int C_PANEL = 0xF0262626;
    private static final int C_CELL = 0xFF2D2D2D;
    private static final int C_ITEM = 0xFF383838;
    private static final int C_HOVER = 0xFF4A4A4A;
    private static final int C_SLOT = 0xFF303030;
    private static final int C_TEXT = 0xFFFFFFFF;
    private static final int C_MUTED = 0xFF9A9A9A;
    private static final int C_GOOD = 0x6040D060;
    private static final int C_BAD = 0x60D04040;
    private static final int[] EQUIP_ORDER = {Slots.HEAD, Slots.CHEST, Slots.LEGS, Slots.FEET, Slots.OFFHAND};

    private enum Zone { GRID, EQUIP, QUICK, ENV }

    private record Target(Zone zone, int ref) {
    }

    private record EnvItem(ItemEntity entity, InvLayout.Placement place) {
    }

    private record MenuEntry(String label, Runnable action) {
    }

    private static final class Drag {
        final Zone zone;
        final int ref;
        final ItemStack stack;
        final double startX;
        final double startY;
        boolean rot;
        boolean moved;

        Drag(Zone zone, int ref, ItemStack stack, boolean rot, double x, double y) {
            this.zone = zone;
            this.ref = ref;
            this.stack = stack;
            this.rot = rot;
            this.startX = x;
            this.startY = y;
        }
    }

    private static final class Menu {
        final int x;
        final int y;
        final int w;
        final int rowH;
        final List<MenuEntry> entries;

        Menu(int x, int y, int w, int rowH, List<MenuEntry> entries) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.rowH = rowH;
            this.entries = entries;
        }
    }

    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final ClientPlayerEntity me;
    private final PlayerInventory inv;

    // layout (screen pixels)
    private int c;
    private int pad;
    private int headerH;
    private int wx;
    private int wy;
    private int ww;
    private int wh;
    private int leftX;
    private int rightX;
    private int centerX;
    private int centerW;
    private int gridY;
    private int eSize;
    private int eGap;

    private int scroll;
    private int lastMx;
    private int lastMy;
    private boolean opened;
    private boolean spaceDown;
    private Drag drag;
    private Menu menu;
    private final List<EnvItem> env = new ArrayList<>();

    public GridInventoryScreen(ClientPlayerEntity player) {
        super(player.playerScreenHandler, player.getInventory(), Text.empty());
        this.me = player;
        this.inv = player.getInventory();
    }

    // ------------------------------------------------------------ setup

    @Override
    protected void init() {
        super.init();
        c = (int) Math.floor(Math.min(width * 0.96 / 21.0, height * 0.94 / (VIS_ROWS + 1.9)));
        c = Math.max(c, 10);
        pad = Math.max(4, c / 2);
        headerH = (int) (c * 1.4);
        centerW = 7 * c;
        ww = pad + 6 * c + pad + centerW + pad + 6 * c + pad;
        wh = headerH + VIS_ROWS * c + pad;
        wx = (width - ww) / 2;
        wy = (height - wh) / 2;
        leftX = wx + pad;
        centerX = leftX + 6 * c + pad;
        rightX = centerX + centerW + pad;
        gridY = wy + headerH;
        eSize = (int) (c * 1.35);
        eGap = Math.max(2, c / 10);
        if (!opened) {
            opened = true;
            play(MajesticraftMod.INV_OPEN);
        }
    }

    @Override
    public void removed() {
        super.removed();
        InvLayout.saveIfDirty();
        play(MajesticraftMod.INV_CLOSE);
    }

    @Override
    protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
        // everything is drawn in render()
    }

    private void play(SoundEvent sound) {
        mc.getSoundManager().play(PositionedSoundInstance.master(sound, 1.0F));
    }

    // ------------------------------------------------------------ geometry of the parts

    private int[] equipRect(int invIdx) {
        int row = switch (invIdx) {
            case Slots.HEAD -> 0;
            case Slots.CHEST -> 1;
            case Slots.LEGS -> 2;
            case Slots.FEET -> 3;
            default -> 0;
        };
        int x = invIdx == Slots.OFFHAND ? centerX + centerW - eSize : centerX;
        return new int[]{x, gridY + row * (eSize + eGap), eSize, eSize};
    }

    private int quickSel() {
        return MathHelper.clamp(inv.selectedSlot, 0, Slots.QUICK_COUNT - 1);
    }

    private int[] quickRect(int i) {
        int gap = Math.max(3, c / 4);
        int w = (centerW - 2 * gap) / 3;
        return new int[]{centerX + i * (w + gap), gridY + (int) (c * 11.9), w, (int) (c * 2.4)};
    }

    private int[] activeRect() {
        return new int[]{centerX, gridY + (int) (c * 7.9), centerW, (int) (c * 3.6)};
    }

    private static boolean in(int[] r, double x, double y) {
        return x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3];
    }

    private boolean inRightGrid(double x, double y) {
        return x >= rightX && x < rightX + COLS * c && y >= gridY && y < gridY + VIS_ROWS * c;
    }

    private boolean inLeftGrid(double x, double y) {
        return x >= leftX && x < leftX + COLS * c && y >= gridY && y < gridY + VIS_ROWS * c;
    }

    private boolean inWindow(double x, double y) {
        return x >= wx && x < wx + ww && y >= wy && y < wy + wh;
    }

    // ------------------------------------------------------------ surroundings

    private void buildEnv() {
        env.clear();
        if (mc.world == null) {
            return;
        }
        List<ItemEntity> nearby = mc.world.getEntitiesByClass(ItemEntity.class, me.getBoundingBox().expand(3.5),
                e -> e.isAlive() && !e.getStack().isEmpty());
        nearby.sort(Comparator.comparingInt(Entity::getId));
        BitSet occupied = new BitSet();
        for (ItemEntity entity : nearby) {
            InvLayout.Placement p = InvLayout.autoPlace(occupied, entity.getStack());
            int[] d = ItemInfo.dims(entity.getStack(), p.rot());
            if (p.y() + d[1] > VIS_ROWS) {
                continue;
            }
            InvLayout.mark(occupied, p, entity.getStack());
            env.add(new EnvItem(entity, p));
        }
    }

    private EnvItem envById(int id) {
        for (EnvItem e : env) {
            if (e.entity().getId() == id) {
                return e;
            }
        }
        return null;
    }

    // ------------------------------------------------------------ hit testing

    private ItemStack stackOf(Target t) {
        if (t == null) {
            return ItemStack.EMPTY;
        }
        if (t.zone() == Zone.ENV) {
            EnvItem e = envById(t.ref());
            return e == null ? ItemStack.EMPTY : e.entity().getStack();
        }
        return inv.getStack(t.ref());
    }

    /** Equipment, quick slots and the held-item box: they count as targets even when empty. */
    private Target slotTarget(double mx, double my) {
        for (int idx : EQUIP_ORDER) {
            if (in(equipRect(idx), mx, my)) {
                return new Target(Zone.EQUIP, idx);
            }
        }
        for (int i = 0; i < Slots.QUICK_COUNT; i++) {
            if (in(quickRect(i), mx, my)) {
                return new Target(Zone.QUICK, i);
            }
        }
        if (in(activeRect(), mx, my)) {
            return new Target(Zone.QUICK, quickSel());
        }
        return null;
    }

    private Target targetAt(double mx, double my) {
        Target slot = slotTarget(mx, my);
        if (slot != null) {
            return stackOf(slot).isEmpty() ? null : slot;
        }
        if (inRightGrid(mx, my)) {
            int cx = (int) ((mx - rightX) / c);
            int cy = (int) ((my - gridY) / c) + scroll;
            int s = InvLayout.slotAt(inv, cx, cy);
            return s < 0 ? null : new Target(Zone.GRID, s);
        }
        if (inLeftGrid(mx, my)) {
            for (EnvItem e : env) {
                int[] d = ItemInfo.dims(e.entity().getStack(), e.place().rot());
                int[] r = {leftX + e.place().x() * c, gridY + e.place().y() * c, d[0] * c, d[1] * c};
                if (in(r, mx, my)) {
                    return new Target(Zone.ENV, e.entity().getId());
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------ rendering

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        lastMx = mx;
        lastMy = my;
        InvLayout.reconcile(inv);
        buildEnv();
        int rows = Math.max(VIS_ROWS, InvLayout.usedRows(inv));
        scroll = MathHelper.clamp(scroll, 0, rows - VIS_ROWS);

        ctx.fill(0, 0, width, height, C_DIM);
        fillRound(ctx, wx, wy, wx + ww, wy + wh, C_PANEL);

        drawHeader(ctx, mx, my);
        drawSurroundings(ctx, mx, my);
        drawCenter(ctx, mx, my);
        drawBackpack(ctx, mx, my);

        if (menu != null) {
            drawMenu(ctx, mx, my);
        } else if (drag == null || !drag.moved) {
            Target hover = targetAt(mx, my);
            ItemStack stack = stackOf(hover);
            if (!stack.isEmpty()) {
                drawTooltip(ctx, stack, mx, my);
            }
        }
        if (drag != null && drag.moved) {
            drawGhost(ctx, mx, my);
        }
    }

    private void drawHeader(DrawContext ctx, int mx, int my) {
        TextRenderer tr = textRenderer;
        int ty = wy + (headerH - tr.fontHeight) / 2;
        ctx.drawText(tr, translate("inv.majesticraft.surroundings"), leftX, ty, C_TEXT, false);
        if (me.isCreative()) {
            int[] r = creativeRect();
            boolean hot = in(r, mx, my);
            fillRound(ctx, r[0], r[1], r[0] + r[2], r[1] + r[3], hot ? C_HOVER : C_ITEM);
            ctx.drawCenteredTextWithShadow(tr, translate("inv.majesticraft.creative"), r[0] + r[2] / 2,
                    r[1] + (r[3] - tr.fontHeight) / 2 + 1, C_TEXT);
        }
        String name = me.getName().getString();
        ctx.drawCenteredTextWithShadow(tr, name, centerX + centerW / 2, ty, C_TEXT);

        ctx.drawText(tr, translate("inv.majesticraft.inventory"), rightX, ty, C_TEXT, false);
        double weight = InvLayout.totalWeight(inv);
        int closeX = wx + ww - pad - tr.getWidth("x");
        ctx.drawText(tr, "x", closeX, ty, closeHot(mx, my) ? C_TEXT : C_MUTED, false);
        String kg = "KG";
        int kgW = tr.getWidth(kg) + 6;
        int kgX = closeX - 10 - kgW;
        fillRound(ctx, kgX, ty - 2, kgX + kgW, ty + tr.fontHeight + 1, C_ITEM);
        ctx.drawText(tr, kg, kgX + 3, ty, C_TEXT, false);
        String w = ItemInfo.formatWeight(weight) + " / " + (int) ItemInfo.MAX_WEIGHT;
        ctx.drawText(tr, w, kgX - 5 - tr.getWidth(w), ty, weight > ItemInfo.MAX_WEIGHT ? 0xFFFF6060 : C_TEXT, false);
    }

    private int[] creativeRect() {
        int w = textRenderer.getWidth(translate("inv.majesticraft.creative")) + 10;
        int lw = textRenderer.getWidth(translate("inv.majesticraft.surroundings"));
        int h = textRenderer.fontHeight + 5;
        return new int[]{leftX + lw + 8, wy + (headerH - h) / 2, w, h};
    }

    private boolean closeHot(double mx, double my) {
        int x = wx + ww - pad - textRenderer.getWidth("x") - 3;
        return mx >= x && mx < wx + ww && my >= wy && my < wy + headerH;
    }

    private void drawCells(DrawContext ctx, int gx) {
        for (int j = 0; j < VIS_ROWS; j++) {
            for (int i = 0; i < COLS; i++) {
                fillRound(ctx, gx + i * c, gridY + j * c, gx + (i + 1) * c - 1, gridY + (j + 1) * c - 1, C_CELL);
            }
        }
    }

    private void drawSurroundings(DrawContext ctx, int mx, int my) {
        drawCells(ctx, leftX);
        Target hover = targetAt(mx, my);
        for (EnvItem e : env) {
            ItemStack stack = e.entity().getStack();
            int[] d = ItemInfo.dims(stack, e.place().rot());
            boolean hot = hover != null && hover.zone() == Zone.ENV && hover.ref() == e.entity().getId();
            boolean source = drag != null && drag.moved && drag.zone == Zone.ENV && drag.ref == e.entity().getId();
            int x = leftX + e.place().x() * c;
            int y = gridY + e.place().y() * c;
            if (source) {
                fillRound(ctx, x, y, x + d[0] * c - 1, y + d[1] * c - 1, C_CELL);
            } else {
                drawItemBox(ctx, stack, x, y, d[0] * c, d[1] * c, e.place().rot(), hot ? C_HOVER : C_ITEM);
            }
        }
    }

    private void drawBackpack(DrawContext ctx, int mx, int my) {
        drawCells(ctx, rightX);
        Target hover = targetAt(mx, my);
        ctx.enableScissor(rightX, gridY, rightX + COLS * c, gridY + VIS_ROWS * c);
        for (int slot = Slots.GRID_FIRST; slot <= Slots.GRID_LAST; slot++) {
            ItemStack stack = inv.getStack(slot);
            InvLayout.Placement p = InvLayout.get(slot);
            if (stack.isEmpty() || p == null) {
                continue;
            }
            int[] d = ItemInfo.dims(stack, p.rot());
            int x = rightX + p.x() * c;
            int y = gridY + (p.y() - scroll) * c;
            if (y + d[1] * c <= gridY || y >= gridY + VIS_ROWS * c) {
                continue;
            }
            boolean hot = hover != null && hover.zone() == Zone.GRID && hover.ref() == slot;
            boolean source = drag != null && drag.moved && drag.zone == Zone.GRID && drag.ref == slot;
            if (source) {
                fillRound(ctx, x, y, x + d[0] * c - 1, y + d[1] * c - 1, C_CELL);
            } else {
                drawItemBox(ctx, stack, x, y, d[0] * c, d[1] * c, p.rot(), hot ? C_HOVER : C_ITEM);
            }
        }
        if (drag != null && drag.moved && drag.zone != Zone.ENV && inRightGrid(mx, my)) {
            int[] spot = dropSpot(drag, mx, my);
            int[] d = ItemInfo.dims(drag.stack, drag.rot);
            int ov = InvLayout.overlapping(inv, drag.zone == Zone.GRID ? drag.ref : -1, spot[0], spot[1], d[0], d[1]);
            boolean ok = InvLayout.fitsInBounds(spot[0], spot[1], d[0], d[1]) && (ov == -1 || canMerge(drag, ov));
            MatrixStack m = ctx.getMatrices();
            m.push();
            m.translate(0, 0, 300);
            int x = rightX + spot[0] * c;
            int y = gridY + (spot[1] - scroll) * c;
            ctx.fill(x, y, x + d[0] * c - 1, y + d[1] * c - 1, ok ? C_GOOD : C_BAD);
            m.pop();
        }
        ctx.disableScissor();
        if (rowsTotal() > VIS_ROWS) {
            int total = rowsTotal();
            int trackH = VIS_ROWS * c;
            int barH = Math.max(12, trackH * VIS_ROWS / total);
            int barY = gridY + (trackH - barH) * scroll / Math.max(1, total - VIS_ROWS);
            ctx.fill(rightX + COLS * c + 1, barY, rightX + COLS * c + 3, barY + barH, 0xFF5A5A5A);
        }
    }

    private int rowsTotal() {
        return Math.max(VIS_ROWS, InvLayout.usedRows(inv));
    }

    /** Top left cell of the dragged item: the item is centred on the pointer. */
    private int[] dropSpot(Drag drag, double mx, double my) {
        int[] d = ItemInfo.dims(drag.stack, drag.rot);
        int gx = (int) Math.round((mx - d[0] * c / 2.0 - rightX) / c);
        int gy = (int) Math.round((my - d[1] * c / 2.0 - gridY) / c) + scroll;
        return new int[]{gx, gy};
    }

    private boolean canMerge(Drag drag, int otherSlot) {
        if (drag == null || otherSlot < 0) {
            return false;
        }
        ItemStack other = inv.getStack(otherSlot);
        return !(drag.zone == Zone.GRID && drag.ref == otherSlot) && ItemStack.canCombine(other, drag.stack)
                && other.getCount() < other.getMaxCount();
    }

    // ------------------------------------------------------------ the middle column

    private void drawCenter(DrawContext ctx, int mx, int my) {
        TextRenderer tr = textRenderer;
        Target hover = targetAt(mx, my);

        // silhouette between the two equipment columns
        int sx0 = centerX + eSize + eGap;
        int sx1 = centerX + centerW - eSize - eGap;
        drawSilhouette(ctx, (sx0 + sx1) / 2, gridY, (int) (c * 5.7));

        String[] labels = {"inv.majesticraft.slot.head", "inv.majesticraft.slot.chest", "inv.majesticraft.slot.legs",
                "inv.majesticraft.slot.feet", "inv.majesticraft.slot.offhand"};
        for (int i = 0; i < EQUIP_ORDER.length; i++) {
            int idx = EQUIP_ORDER[i];
            int[] r = equipRect(idx);
            ItemStack stack = inv.getStack(idx);
            boolean hot = hover != null && hover.zone() == Zone.EQUIP && hover.ref() == idx;
            boolean source = drag != null && drag.moved && drag.zone == Zone.EQUIP && drag.ref == idx;
            drawSlotBox(ctx, r, source ? ItemStack.EMPTY : stack, hot, translate(labels[i]), null);
        }

        // health, hunger, armor
        int by = gridY + (int) (c * 6.0);
        int rowH = (int) (c * 0.52);
        float maxHealth = Math.max(1.0F, me.getMaxHealth());
        drawBar(ctx, by, 52, 0, me.getHealth() / maxHealth, 0xFFE04848, Math.round(me.getHealth() / maxHealth * 100));
        drawBar(ctx, by + rowH, 52, 27, me.getHungerManager().getFoodLevel() / 20.0F, 0xFFF2A83A,
                me.getHungerManager().getFoodLevel() * 5);
        drawBar(ctx, by + 2 * rowH, 34, 9, me.getArmor() / 20.0F, 0xFF4A86C8, Math.round(me.getArmor() / 20.0F * 100));

        // held item
        int[] a = activeRect();
        ItemStack held = inv.getStack(quickSel());
        boolean activeHot = in(a, mx, my);
        boolean activeSource = drag != null && drag.moved && drag.zone == Zone.QUICK && drag.ref == quickSel();
        fillRound(ctx, a[0], a[1], a[0] + a[2] - 1, a[1] + a[3] - 1, activeHot ? C_HOVER : C_SLOT);
        if (held.isEmpty() || activeSource) {
            ctx.drawCenteredTextWithShadow(tr, translate("inv.majesticraft.active_items"), a[0] + a[2] / 2,
                    a[1] + (a[3] - tr.fontHeight) / 2, C_MUTED);
        } else {
            drawIcon(ctx, held, a[0], a[1], a[2] - 1, a[3] - 1 - tr.fontHeight, false);
            MatrixStack m = ctx.getMatrices();
            m.push();
            m.translate(0, 0, 800);
            ctx.drawCenteredTextWithShadow(tr, held.getName().getString(), a[0] + a[2] / 2,
                    a[1] + a[3] - tr.fontHeight - 3, C_TEXT);
            m.pop();
        }

        // quick slots
        for (int i = 0; i < Slots.QUICK_COUNT; i++) {
            int[] r = quickRect(i);
            ItemStack stack = inv.getStack(i);
            boolean hot = hover != null && hover.zone() == Zone.QUICK && hover.ref() == i && in(r, mx, my);
            boolean source = drag != null && drag.moved && drag.zone == Zone.QUICK && drag.ref == i;
            drawSlotBox(ctx, r, source ? ItemStack.EMPTY : stack, hot, null, String.valueOf(i + 1));
            if (i == quickSel()) {
                ctx.drawBorder(r[0], r[1], r[2] - 1, r[3] - 1, 0xFFE8E8E8);
            }
        }

        // drop target outline while dragging onto a slot
        if (drag != null && drag.moved && drag.zone != Zone.ENV) {
            Target t = slotTarget(mx, my);
            if (t != null && !(t.zone() == drag.zone && t.ref() == drag.ref)) {
                boolean ok = true;
                if (t.zone() == Zone.EQUIP) {
                    ok = handler.getSlot(Slots.handler(t.ref())).canInsert(drag.stack);
                }
                int[] r = t.zone() == Zone.EQUIP ? equipRect(t.ref()) : quickRect(t.ref());
                MatrixStack m = ctx.getMatrices();
                m.push();
                m.translate(0, 0, 300);
                ctx.fill(r[0], r[1], r[0] + r[2] - 1, r[1] + r[3] - 1, ok ? C_GOOD : C_BAD);
                m.pop();
            }
        }
    }

    private void drawSlotBox(DrawContext ctx, int[] r, ItemStack stack, boolean hot, String emptyLabel, String number) {
        TextRenderer tr = textRenderer;
        fillRound(ctx, r[0], r[1], r[0] + r[2] - 1, r[1] + r[3] - 1, hot ? C_HOVER : C_SLOT);
        if (stack.isEmpty()) {
            if (emptyLabel != null) {
                float scale = 0.75F;
                MatrixStack m = ctx.getMatrices();
                m.push();
                m.translate(r[0] + r[2] / 2.0F, r[1] + (r[3] - tr.fontHeight * scale) / 2.0F, 0);
                m.scale(scale, scale, 1.0F);
                ctx.drawCenteredTextWithShadow(tr, emptyLabel, 0, 0, 0xFF6A6A6A);
                m.pop();
            }
        } else {
            drawIcon(ctx, stack, r[0], r[1], r[2] - 1, r[3] - 1, false);
            drawLabels(ctx, stack, r[0], r[1], r[2] - 1, r[3] - 1);
        }
        if (number != null) {
            MatrixStack m = ctx.getMatrices();
            m.push();
            m.translate(0, 0, 800);
            ctx.drawText(tr, number, r[0] + r[2] - 2 - tr.getWidth(number) - 2, r[1] + 3, C_MUTED, false);
            m.pop();
        }
    }

    private void drawSilhouette(DrawContext ctx, int midX, int top, int height) {
        int col = 0xFF1B1B1B;
        int headR = (int) (c * 0.52);
        int headY = top + (int) (c * 0.75);
        fillEllipse(ctx, midX, headY, headR, headR + 1, col);
        int shoulderY = top + (int) (c * 1.5);
        int torsoW = (int) (c * 1.9);
        int torsoH = (int) (c * 2.0);
        ctx.fill(midX - torsoW / 2, shoulderY, midX + torsoW / 2, shoulderY + torsoH, col);
        int armW = (int) (c * 0.42);
        ctx.fill(midX - torsoW / 2 - armW - 2, shoulderY + 2, midX - torsoW / 2 - 2, shoulderY + (int) (c * 2.2), col);
        ctx.fill(midX + torsoW / 2 + 2, shoulderY + 2, midX + torsoW / 2 + armW + 2, shoulderY + (int) (c * 2.2), col);
        int legW = (int) (c * 0.85);
        int legTop = shoulderY + torsoH;
        int legBottom = top + height;
        ctx.fill(midX - legW - 1, legTop, midX - 1, legBottom, col);
        ctx.fill(midX + 1, legTop, midX + legW + 1, legBottom, col);
    }

    private static void fillEllipse(DrawContext ctx, int cx, int cy, int rx, int ry, int color) {
        for (int dy = -ry; dy <= ry; dy++) {
            double t = 1.0 - (dy * (double) dy) / (ry * (double) ry);
            int half = (int) Math.round(rx * Math.sqrt(Math.max(0.0, t)));
            ctx.fill(cx - half, cy + dy, cx + half, cy + dy + 1, color);
        }
    }

    private void drawBar(DrawContext ctx, int y, int u, int v, float fraction, int color, int value) {
        TextRenderer tr = textRenderer;
        int icon = (int) (c * 0.42);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        ctx.drawTexture(ICONS, centerX, y, icon, icon, u, v, 9, 9, 256, 256);
        String text = String.valueOf(value);
        int tw = tr.getWidth(text);
        int bx = centerX + icon + 6;
        int bw = centerW - icon - 6 - tw - 8;
        int cy = y + icon / 2;
        ctx.fill(bx, cy - 1, bx + bw, cy + 1, 0xFF3C3C3C);
        int filled = Math.round(bw * MathHelper.clamp(fraction, 0.0F, 1.0F));
        if (filled > 0) {
            ctx.fill(bx, cy - 1, bx + filled, cy + 1, color);
        }
        ctx.drawText(tr, text, centerX + centerW - tw, y + (icon - tr.fontHeight) / 2 + 1, C_TEXT, false);
    }

    // ------------------------------------------------------------ items

    private static void fillRound(DrawContext ctx, int x1, int y1, int x2, int y2, int color) {
        ctx.fill(x1 + 1, y1, x2 - 1, y1 + 1, color);
        ctx.fill(x1, y1 + 1, x2, y2 - 1, color);
        ctx.fill(x1 + 1, y2 - 1, x2 - 1, y2, color);
    }

    private void drawItemBox(DrawContext ctx, ItemStack stack, int x, int y, int w, int h, boolean rot, int background) {
        fillRound(ctx, x, y, x + w - 1, y + h - 1, background);
        drawIcon(ctx, stack, x, y, w - 1, h - 1, rot);
        drawLabels(ctx, stack, x, y, w - 1, h - 1);
    }

    /** The icon fills the given rectangle (keeping its proportions). Weapons use a pre-rendered side view. */
    private void drawIcon(DrawContext ctx, ItemStack stack, int x, int y, int w, int h, boolean rot) {
        int margin = Math.max(2, c / 8);
        MatrixStack m = ctx.getMatrices();
        ItemInfo.GunIcon gun = ItemInfo.gunIcon(stack);
        if (gun != null) {
            float boxW = (rot ? h : w) - 2 * margin;
            float boxH = (rot ? w : h) - 2 * margin;
            float scale = Math.min(boxW / gun.w(), boxH / gun.h());
            m.push();
            m.translate(x + w / 2.0F, y + h / 2.0F, 100);
            if (rot) {
                m.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-90.0F));    // muzzle points up
            }
            m.scale(scale, scale, 1.0F);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            ctx.drawTexture(gun.texture(), -gun.w() / 2, -gun.h() / 2, gun.w(), gun.h(), 0.0F, 0.0F,
                    gun.w(), gun.h(), gun.w(), gun.h());
            m.pop();
            return;
        }
        int size = Math.min(w, h) - 2 * margin;
        if (size < 4) {
            return;
        }
        float scale = size / 16.0F;
        m.push();
        m.translate(x + (w - size) / 2.0F, y + (h - size) / 2.0F, 0);
        m.scale(scale, scale, scale);
        ctx.drawItem(stack, 0, 0);
        m.pop();
    }

    /** Stack size in the corner; durability in percent (tools) or rounds (weapons), as in the reference. */
    private void drawLabels(DrawContext ctx, ItemStack stack, int x, int y, int w, int h) {
        TextRenderer tr = textRenderer;
        String text = null;
        int color = C_TEXT;
        if (stack.getItem() instanceof GunItem gun) {
            text = gun.getAmmo(stack) + "/" + gun.getMagazine();
        } else if (stack.isDamageable() && stack.isDamaged()) {
            int percent = ItemInfo.condition(stack);
            text = percent + "%";
            color = percent > 50 ? 0xFF5CD65C : percent > 25 ? 0xFFFFD54F : 0xFFFF5555;
        } else if (stack.getCount() > 1) {
            text = String.valueOf(stack.getCount());
        }
        if (text == null) {
            return;
        }
        MatrixStack m = ctx.getMatrices();
        m.push();
        m.translate(0, 0, 800);
        ctx.drawText(tr, text, x + w - tr.getWidth(text) - 2, y + h - tr.fontHeight, color, true);
        m.pop();
    }

    private void drawGhost(DrawContext ctx, int mx, int my) {
        int[] d = ItemInfo.dims(drag.stack, drag.rot);
        int w = d[0] * c;
        int h = d[1] * c;
        MatrixStack m = ctx.getMatrices();
        m.push();
        m.translate(0, 0, 1500);
        drawItemBox(ctx, drag.stack, mx - w / 2, my - h / 2, w, h, drag.rot, 0xE0404040);
        m.pop();
    }

    // ------------------------------------------------------------ tooltip and menu

    private void drawTooltip(DrawContext ctx, ItemStack stack, int mx, int my) {
        TextRenderer tr = textRenderer;
        int maxW = Math.max(150, c * 7);
        Text title = stack.getName().copy().formatted(Formatting.BOLD);
        String description = ItemInfo.description(stack);
        List<OrderedText> desc = description.isEmpty() ? List.of()
                : tr.wrapLines(StringVisitable.plain(description), maxW);
        List<Text> stats = ItemInfo.statLines(stack);

        int p = 6;
        int line = tr.fontHeight + 2;
        int w = Math.max(tr.getWidth(title), 120);
        for (OrderedText o : desc) {
            w = Math.max(w, tr.getWidth(o));
        }
        for (Text t : stats) {
            w = Math.max(w, tr.getWidth(t));
        }
        w += p * 2;
        int h = p + line + 3 + desc.size() * line + (desc.isEmpty() ? 0 : 3) + stats.size() * line
                + (stats.isEmpty() ? 0 : 3) + tr.fontHeight + 3 + p;
        int x = mx + 14;
        int y = my + 14;
        if (x + w > width - 4) {
            x = mx - w - 10;
        }
        if (y + h > height - 4) {
            y = height - 4 - h;
        }
        x = Math.max(4, x);
        y = Math.max(4, y);

        MatrixStack m = ctx.getMatrices();
        m.push();
        m.translate(0, 0, 2000);
        fillRound(ctx, x - 1, y - 1, x + w + 1, y + h + 1, 0xFF3C3C3C);
        fillRound(ctx, x, y, x + w, y + h, 0xF4161616);
        int ty = y + p;
        ctx.drawText(tr, title, x + p, ty, C_TEXT, false);
        ty += line + 3;
        for (OrderedText o : desc) {
            ctx.drawText(tr, o, x + p, ty, C_MUTED, false);
            ty += line;
        }
        if (!desc.isEmpty()) {
            ty += 3;
        }
        for (Text t : stats) {
            ctx.drawText(tr, t, x + p, ty, 0xFFCFCFCF, false);
            ty += line;
        }
        if (!stats.isEmpty()) {
            ty += 3;
        }
        String weight = ItemInfo.formatWeight(ItemInfo.totalWeight(stack));
        ctx.drawText(tr, weight, x + p, ty, C_TEXT, false);
        int bx = x + p + tr.getWidth(weight) + 4;
        int bw = tr.getWidth("KG") + 6;
        fillRound(ctx, bx, ty - 2, bx + bw, ty + tr.fontHeight + 1, C_ITEM);
        ctx.drawText(tr, "KG", bx + 3, ty, C_TEXT, false);
        m.pop();
    }

    private void drawMenu(DrawContext ctx, int mx, int my) {
        TextRenderer tr = textRenderer;
        MatrixStack m = ctx.getMatrices();
        m.push();
        m.translate(0, 0, 1800);
        int h = menu.entries.size() * menu.rowH + 6;
        fillRound(ctx, menu.x - 1, menu.y - 1, menu.x + menu.w + 1, menu.y + h + 1, 0xFF3C3C3C);
        fillRound(ctx, menu.x, menu.y, menu.x + menu.w, menu.y + h, 0xF4161616);
        for (int i = 0; i < menu.entries.size(); i++) {
            int ry = menu.y + 3 + i * menu.rowH;
            boolean hot = mx >= menu.x && mx < menu.x + menu.w && my >= ry && my < ry + menu.rowH;
            if (hot) {
                fillRound(ctx, menu.x + 3, ry, menu.x + menu.w - 3, ry + menu.rowH, C_HOVER);
            }
            ctx.drawText(tr, menu.entries.get(i).label(), menu.x + 9, ry + (menu.rowH - tr.fontHeight) / 2 + 1,
                    C_TEXT, false);
        }
        m.pop();
    }

    private MenuEntry menuEntryAt(double mx, double my) {
        if (menu == null) {
            return null;
        }
        for (int i = 0; i < menu.entries.size(); i++) {
            int ry = menu.y + 3 + i * menu.rowH;
            if (mx >= menu.x && mx < menu.x + menu.w && my >= ry && my < ry + menu.rowH) {
                return menu.entries.get(i);
            }
        }
        return null;
    }

    private void openMenu(Target t, double mx, double my) {
        ItemStack stack = stackOf(t);
        if (stack.isEmpty()) {
            return;
        }
        List<MenuEntry> entries = new ArrayList<>();
        int ref = t.ref();
        switch (t.zone()) {
            case ENV -> entries.add(new MenuEntry(translate("inv.majesticraft.menu.pickup"), () -> pickup(ref)));
            case EQUIP -> {
                entries.add(new MenuEntry(translate("inv.majesticraft.menu.unequip"), () -> unequip(ref)));
                entries.add(new MenuEntry(translate("inv.majesticraft.menu.drop"), () -> dropStack(ref, true)));
            }
            default -> {
                entries.add(new MenuEntry(translate("inv.majesticraft.menu.use"), () -> useItem(ref)));
                if (stack.getCount() > 1) {
                    entries.add(new MenuEntry(translate("inv.majesticraft.menu.split"), () -> split(ref)));
                }
                entries.add(new MenuEntry(translate("inv.majesticraft.menu.drop"), () -> dropStack(ref, true)));
                if (stack.getCount() > 1) {
                    entries.add(new MenuEntry(translate("inv.majesticraft.menu.drop_one"), () -> dropStack(ref, false)));
                }
            }
        }
        int w = 0;
        for (MenuEntry e : entries) {
            w = Math.max(w, textRenderer.getWidth(e.label()));
        }
        w += 22;
        int rowH = Math.max(14, (int) (c * 0.8));
        int h = entries.size() * rowH + 6;
        int x = (int) Math.min(mx + 4, width - w - 4);
        int y = (int) Math.min(my + 4, height - h - 4);
        menu = new Menu(x, y, w, rowH, entries);
        play(MajesticraftMod.INV_MENU);
    }

    // ------------------------------------------------------------ actions (vanilla slot clicks and two packets)

    private void click(int invIdx, int button, SlotActionType type) {
        if (mc.interactionManager != null) {
            mc.interactionManager.clickSlot(handler.syncId, Slots.handler(invIdx), button, type, me);
        }
    }

    private void tell(String key) {
        me.sendMessage(Text.translatable(key), true);
        play(MajesticraftMod.INV_ERROR);
    }

    /** If a click sequence went wrong and something is left on the cursor, put it in a free slot. */
    private void fixCursor() {
        if (handler.getCursorStack().isEmpty()) {
            return;
        }
        int free = InvLayout.freeSlot(inv);
        if (free >= 0) {
            click(free, 0, SlotActionType.PICKUP);
        }
    }

    /** Picks the stack up and puts it into the target slot; whatever was there comes back to the source slot. */
    private boolean swapInto(int src, int dst) {
        ItemStack moving = inv.getStack(src);
        Slot target = handler.getSlot(Slots.handler(dst));
        if (src == dst || moving.isEmpty() || !target.canInsert(moving)) {
            return false;
        }
        InvLayout.Placement old = InvLayout.get(src);
        click(src, 0, SlotActionType.PICKUP);
        click(dst, 0, SlotActionType.PICKUP);
        if (!handler.getCursorStack().isEmpty()) {
            click(src, 0, SlotActionType.PICKUP);
        }
        fixCursor();
        InvLayout.prefer(src, old);
        return true;
    }

    private void useItem(int idx) {
        ItemStack stack = inv.getStack(idx);
        if (stack.isEmpty()) {
            return;
        }
        if (InventoryActions.isConsumable(stack)) {
            PacketByteBuf buf = PacketByteBufs.create();
            buf.writeVarInt(idx);
            ClientPlayNetworking.send(InventoryActions.USE_PACKET, buf);
            return;
        }
        EquipmentSlot slot = MobEntity.getPreferredEquipmentSlot(stack);
        int target = switch (slot) {
            case HEAD -> Slots.HEAD;
            case CHEST -> Slots.CHEST;
            case LEGS -> Slots.LEGS;
            case FEET -> Slots.FEET;
            case OFFHAND -> Slots.OFFHAND;
            default -> -1;
        };
        if (target >= 0 && idx < Slots.FEET) {
            swapInto(idx, target);
            return;
        }
        if (idx < Slots.QUICK_COUNT) {
            inv.selectedSlot = idx;                      // already in a quick slot: just take it in the hand
            return;
        }
        int quick = quickSel();
        InvLayout.Placement old = InvLayout.get(idx);
        click(idx, quick, SlotActionType.SWAP);
        InvLayout.prefer(idx, old);
        inv.selectedSlot = quick;
    }

    private void split(int idx) {
        ItemStack stack = inv.getStack(idx);
        int free = InvLayout.freeSlot(inv);
        if (stack.getCount() < 2) {
            return;
        }
        if (free < 0) {
            tell("inv.majesticraft.no_space");
            return;
        }
        click(idx, 1, SlotActionType.PICKUP);             // right click: half of the stack
        click(free, 0, SlotActionType.PICKUP);
        fixCursor();
    }

    private void dropStack(int idx, boolean all) {
        if (!inv.getStack(idx).isEmpty()) {
            click(idx, all ? 1 : 0, SlotActionType.THROW);
        }
    }

    private void unequip(int idx) {
        int free = InvLayout.freeSlot(inv);
        if (free < 0) {
            tell("inv.majesticraft.no_space");
            return;
        }
        click(idx, 0, SlotActionType.PICKUP);
        click(free, 0, SlotActionType.PICKUP);
        fixCursor();
    }

    private void pickup(int entityId) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(entityId);
        ClientPlayNetworking.send(InventoryActions.PICKUP_PACKET, buf);
    }

    // ------------------------------------------------------------ mouse

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (menu != null) {
            MenuEntry entry = menuEntryAt(mx, my);
            menu = null;
            if (entry != null && button == 0) {
                play(MajesticraftMod.INV_USE);
                entry.action().run();
            }
            return true;
        }
        if (button == 0 && closeHot(mx, my)) {
            close();
            return true;
        }
        if (button == 0 && me.isCreative() && in(creativeRect(), mx, my)) {
            mc.setScreen(new CreativeInventoryScreen(me, me.networkHandler.getEnabledFeatures(),
                    mc.options.getOperatorItemsTab().getValue()));
            return true;
        }
        Target t = targetAt(mx, my);
        if (t == null) {
            return true;
        }
        if (button == 0) {
            boolean rot = false;
            if (t.zone() == Zone.GRID) {
                InvLayout.Placement p = InvLayout.get(t.ref());
                rot = p != null && p.rot();
            } else if (t.zone() == Zone.ENV) {
                EnvItem e = envById(t.ref());
                rot = e != null && e.place().rot();
            }
            drag = new Drag(t.zone(), t.ref(), stackOf(t).copy(), rot, mx, my);
        } else if (button == 1) {
            drag = null;
            openMenu(t, mx, my);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (drag != null && !drag.moved && Math.hypot(mx - drag.startX, my - drag.startY) > 3.0) {
            drag.moved = true;
            play(MajesticraftMod.INV_PICKUP);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button == 0 && drag != null) {
            Drag d = drag;
            drag = null;
            if (d.moved) {
                drop(d, mx, my);
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double amount) {
        if (inRightGrid(mx, my) && menu == null) {
            scroll = MathHelper.clamp(scroll - (int) Math.signum(amount), 0, Math.max(0, rowsTotal() - VIS_ROWS));
            return true;
        }
        return super.mouseScrolled(mx, my, amount);
    }

    /** The mouse button was released after a drag: work out where the item was dropped. */
    private void drop(Drag d, double mx, double my) {
        Target slot = slotTarget(mx, my);
        if (slot != null) {
            if (d.zone == Zone.ENV) {
                pickup(d.ref);
            } else if (!(slot.zone() == d.zone && slot.ref() == d.ref)) {
                if (swapInto(d.ref, slot.ref())) {
                    play(MajesticraftMod.INV_DROP);
                }
            }
            return;
        }
        if (inRightGrid(mx, my)) {
            if (d.zone == Zone.ENV) {
                pickup(d.ref);
            } else {
                dropIntoGrid(d, mx, my);
            }
            return;
        }
        if (d.zone != Zone.ENV && !inWindow(mx, my) || d.zone != Zone.ENV && inLeftGrid(mx, my)) {
            dropStack(d.ref, true);                     // thrown out: outside the window or onto the surroundings
        }
    }

    private void dropIntoGrid(Drag d, double mx, double my) {
        ItemStack live = inv.getStack(d.ref);
        if (live.isEmpty()) {
            return;
        }
        int[] spot = dropSpot(d, mx, my);
        int[] dims = ItemInfo.dims(live, d.rot);
        if (!InvLayout.fitsInBounds(spot[0], spot[1], dims[0], dims[1])) {
            return;
        }
        int ignore = d.zone == Zone.GRID ? d.ref : -1;
        int over = InvLayout.overlapping(inv, ignore, spot[0], spot[1], dims[0], dims[1]);
        if (over == -1) {
            InvLayout.Placement placement = new InvLayout.Placement(spot[0], spot[1], d.rot, InvLayout.idOf(live));
            if (d.zone == Zone.GRID) {
                InvLayout.set(d.ref, placement);
            } else {
                int free = InvLayout.freeSlot(inv);
                if (free < 0) {
                    tell("inv.majesticraft.no_space");
                    return;
                }
                click(d.ref, 0, SlotActionType.PICKUP);
                click(free, 0, SlotActionType.PICKUP);
                fixCursor();
                InvLayout.set(free, placement);
            }
            play(MajesticraftMod.INV_DROP);
        } else if (over >= 0 && canMerge(d, over)) {
            click(d.ref, 0, SlotActionType.PICKUP);
            click(over, 0, SlotActionType.PICKUP);
            if (!handler.getCursorStack().isEmpty()) {
                click(d.ref, 0, SlotActionType.PICKUP);
            }
            fixCursor();
            play(MajesticraftMod.INV_DROP);
        }
    }

    // ------------------------------------------------------------ keyboard

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_SPACE) {
            if (!spaceDown) {
                spaceDown = true;
                if (drag != null) {
                    drag.rot = !drag.rot;                // turn the item that is being held
                    play(MajesticraftMod.INV_ROTATE);
                }
            }
            return true;
        }
        if (menu != null && keyCode == GLFW.GLFW_KEY_ESCAPE) {
            menu = null;
            return true;
        }
        if (mc.options.inventoryKey.matchesKey(keyCode, scanCode)) {
            close();
            return true;
        }
        for (int i = 0; i < Slots.QUICK_COUNT; i++) {
            if (mc.options.hotbarKeys[i].matchesKey(keyCode, scanCode)) {
                Target t = targetAt(lastMx, lastMy);
                if (t != null && t.zone() != Zone.ENV && !(t.zone() == Zone.QUICK && t.ref() == i)) {
                    swapInto(t.ref(), i);
                }
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_SPACE) {
            spaceDown = false;
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }
}
