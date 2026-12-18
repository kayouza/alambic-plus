package com.alambic;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

public final class BrewUtil {
    private BrewUtil() {}

    /** Vrai si le stack est une potion du type "bottle" avec l'effet "potionId". */
    public static boolean matchesInput(ItemStack stack, Item bottle, Identifier potionId) {
        if (stack.isEmpty() || !stack.isOf(bottle)) return false;
        return stack.getOrDefault(DataComponentTypes.POTION_CONTENTS, PotionContentsComponent.DEFAULT)
                .potion()
                .map(p -> p.matchesId(potionId))
                .orElse(false);
    }
}
