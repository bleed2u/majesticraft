package com.example.majesticraft.mixin;

import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.collection.DefaultedList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Picked up items go to the grid part of the inventory first: the first three hotbar slots are the player's quick
 * slots and should not fill up by themselves. They are only used when everything else is full.
 * Common mixin: the pick-up logic runs on the server.
 */
@Mixin(PlayerInventory.class)
public abstract class PlayerInventoryMixin {
    @Shadow
    @Final
    public DefaultedList<ItemStack> main;

    @Inject(method = "getEmptySlot", at = @At("HEAD"), cancellable = true, require = 0)
    private void majesticraft$gridFirst(CallbackInfoReturnable<Integer> cir) {
        for (int i = 3; i < this.main.size(); i++) {
            if (this.main.get(i).isEmpty()) {
                cir.setReturnValue(i);
                return;
            }
        }
    }
}
