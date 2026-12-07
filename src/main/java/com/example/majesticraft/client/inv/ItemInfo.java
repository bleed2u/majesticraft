package com.example.majesticraft.client.inv;

import com.example.majesticraft.MajesticraftMod;
import com.example.majesticraft.item.GunItem;
import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.BlockItem;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ElytraItem;
import net.minecraft.item.FishingRodItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ShieldItem;
import net.minecraft.item.ToolItem;
import net.minecraft.item.TridentItem;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.Language;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Everything the grid inventory needs to know about an item: how many cells it takes, its weight, its text. */
public final class ItemInfo {
    /** The carrying capacity shown in the header (display only). */
    public static final double MAX_WEIGHT = 35.0;

    public record Size(int w, int h) {
    }

    /** A pre-rendered side view of a weapon. */
    public record GunIcon(Identifier texture, int w, int h) {
    }

    private static final Size ONE = new Size(1, 1);
    private static final Size TWO = new Size(2, 2);
    private static final Size CARBINE = new Size(4, 2);
    private static final Size REVOLVER = new Size(2, 1);

    private static final GunIcon CARBINE_ICON =
            new GunIcon(MajesticraftMod.id("textures/gui/inventory/m4a4.png"), 512, 187);
    private static final GunIcon SPECIAL_CARBINE_ICON =
            new GunIcon(MajesticraftMod.id("textures/gui/inventory/special_carbine.png"), 512, 187);
    private static final GunIcon REVOLVER_ICON =
            new GunIcon(MajesticraftMod.id("textures/gui/inventory/revolver.png"), 320, 159);

    private ItemInfo() {
    }

    // ------------------------------------------------------------ size (in cells, for the not rotated item)

    public static Size size(ItemStack stack) {
        Item item = stack.getItem();
        if (item == MajesticraftMod.M4A4 || item == MajesticraftMod.SPECIAL_CARBINE) {
            return CARBINE;
        }
        if (item == MajesticraftMod.REVOLVER) {
            return REVOLVER;
        }
        if (item instanceof ArmorItem || item instanceof ElytraItem || item instanceof ShieldItem
                || item instanceof ToolItem || item instanceof TridentItem || item instanceof BowItem
                || item instanceof CrossbowItem || item instanceof FishingRodItem) {
            return TWO;
        }
        return ONE;
    }

    /** Width and height in cells, with the rotation applied. */
    public static int[] dims(ItemStack stack, boolean rotated) {
        Size size = size(stack);
        return rotated ? new int[]{size.h(), size.w()} : new int[]{size.w(), size.h()};
    }

    public static GunIcon gunIcon(ItemStack stack) {
        Item item = stack.getItem();
        if (item == MajesticraftMod.M4A4) {
            return CARBINE_ICON;
        }
        if (item == MajesticraftMod.SPECIAL_CARBINE) {
            return SPECIAL_CARBINE_ICON;
        }
        if (item == MajesticraftMod.REVOLVER) {
            return REVOLVER_ICON;
        }
        return null;
    }

    // ------------------------------------------------------------ weight (kg)

    public static double unitWeight(ItemStack stack) {
        Item item = stack.getItem();
        if (item == MajesticraftMod.M4A4) {
            return 3.8;
        }
        if (item == MajesticraftMod.SPECIAL_CARBINE) {
            return 3.2;
        }
        if (item == MajesticraftMod.REVOLVER) {
            return 1.1;
        }
        if (item == MajesticraftMod.REVOLVER_AMMO) {
            return 0.03;
        }
        if (item == MajesticraftMod.RIFLE_AMMO) {
            return 0.02;
        }
        if (item instanceof ArmorItem armor) {
            return switch (armor.getSlotType()) {
                case HEAD -> 1.0;
                case CHEST -> 3.0;
                case LEGS -> 2.5;
                default -> 1.5;
            };
        }
        if (item instanceof ElytraItem) {
            return 1.5;
        }
        if (item instanceof ShieldItem) {
            return 2.5;
        }
        if (item instanceof ToolItem || item instanceof TridentItem) {
            return 1.5;
        }
        if (item instanceof BowItem || item instanceof CrossbowItem || item instanceof FishingRodItem) {
            return 0.8;
        }
        if (stack.isFood()) {
            return 0.2;
        }
        if (item instanceof BlockItem) {
            return 0.15;
        }
        return 0.05;
    }

    public static double totalWeight(ItemStack stack) {
        return stack.isEmpty() ? 0.0 : unitWeight(stack) * stack.getCount();
    }

    public static String formatWeight(double kg) {
        return String.format(Locale.ROOT, "%.2f", kg);
    }

    // ------------------------------------------------------------ text

    public static String description(ItemStack stack) {
        String key = stack.getTranslationKey() + ".desc";
        if (Language.getInstance().hasTranslation(key)) {
            return I18n.translate(key);
        }
        Item item = stack.getItem();
        if (item instanceof ArmorItem || item instanceof ElytraItem || item instanceof ShieldItem) {
            return I18n.translate("inv.majesticraft.desc.armor");
        }
        if (item instanceof ToolItem || item instanceof TridentItem) {
            return I18n.translate("inv.majesticraft.desc.tool");
        }
        if (item instanceof BowItem || item instanceof CrossbowItem) {
            return I18n.translate("inv.majesticraft.desc.ranged");
        }
        if (stack.isFood()) {
            return I18n.translate("inv.majesticraft.desc.food");
        }
        if (item instanceof BlockItem blockItem) {
            Block block = blockItem.getBlock();
            return block != null ? I18n.translate("inv.majesticraft.desc.block") : "";
        }
        return "";
    }

    /** Extra lines below the description: weapon figures, durability, enchantments and attributes. */
    public static List<Text> statLines(ItemStack stack) {
        List<Text> lines = new ArrayList<>();
        if (stack.getItem() instanceof GunItem gun) {
            lines.add(Text.literal(I18n.translate("inv.majesticraft.stat.damage", String.format(Locale.ROOT, "%.0f", gun.getDamage()))));
            lines.add(Text.literal(I18n.translate("inv.majesticraft.stat.magazine", gun.getAmmo(stack), gun.getMagazine())));
            lines.add(Text.literal(I18n.translate(gun.isAutomatic()
                    ? "inv.majesticraft.stat.mode_auto" : "inv.majesticraft.stat.mode_single")));
            lines.add(Text.literal(I18n.translate("inv.majesticraft.stat.ammo", gun.getAmmoItem().getName().getString())));
        }
        if (stack.isDamageable()) {
            lines.add(Text.literal(I18n.translate("inv.majesticraft.stat.durability", condition(stack))));
        }
        List<Text> vanilla = Screen.getTooltipFromItem(MinecraftClient.getInstance(), stack);
        for (int i = 1; i < vanilla.size() && lines.size() < 10; i++) {      // line 0 is the name
            String text = vanilla.get(i).getString();
            if (!text.isBlank() && !text.startsWith("minecraft:")) {
                lines.add(vanilla.get(i));
            }
        }
        return lines;
    }

    /** Remaining durability in percent. */
    public static int condition(ItemStack stack) {
        int max = stack.getMaxDamage();
        return max <= 0 ? 100 : Math.max(0, Math.round(100.0F * (max - stack.getDamage()) / max));
    }
}
