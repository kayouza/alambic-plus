package com.alambic;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potion;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.BrewingStandScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.Optional;

public class AlambicMod implements ModInitializer {
    // Indices des slots du BrewingStandScreenHandler
    private static final int BOTTLE_START = 0, BOTTLE_END = 2, INGREDIENT = 3, FUEL = 4;
    private static final int INV_START = 5, INV_END = 40;

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playC2S().register(BrewRequestPayload.ID, BrewRequestPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(BrewRequestPayload.ID,
                (payload, context) -> handle(context.player(), payload));
    }

    private static void handle(ServerPlayerEntity player, BrewRequestPayload req) {
        if (!(player.currentScreenHandler instanceof BrewingStandScreenHandler h)) return;

        Item ingredient = Registries.ITEM.get(req.ingredient());
        Item bottle = Registries.ITEM.get(req.bottle());
        Optional<RegistryEntry.Reference<Potion>> potion = Registries.POTION.getEntry(req.potion());
        if (potion.isEmpty()) return;

        // Validation côté serveur : la recette doit exister.
        ItemStack inputProto = PotionContentsComponent.createStack(bottle, potion.get());
        ItemStack ingredientProto = new ItemStack(ingredient);
        if (!player.getWorld().getBrewingRecipeRegistry().hasRecipe(inputProto, ingredientProto)) return;

        // 1) Vider l'alambic (sorties comprises) vers l'inventaire.
        for (int i = BOTTLE_START; i <= INGREDIENT; i++) {
            if (h.getSlot(i).hasStack()) h.quickMove(player, i);
            if (h.getSlot(i).hasStack()) {
                player.sendMessage(Text.literal("Inventaire plein : impossible de vider l'alambic."), true);
                return;
            }
        }

        // 2) Vérifier qu'on a de quoi lancer la recette.
        boolean hasIngredient = false, hasBottle = false;
        for (int i = INV_START; i <= INV_END; i++) {
            ItemStack s = h.getSlot(i).getStack();
            if (s.isOf(ingredient)) hasIngredient = true;
            if (BrewUtil.matchesInput(s, bottle, req.potion())) hasBottle = true;
        }
        if (!hasIngredient || !hasBottle) {
            player.sendMessage(Text.literal("Il te manque des ingrédients ou des potions."), true);
            return;
        }

        // 3) Carburant si besoin (poudre de blaze).
        if (!h.getSlot(FUEL).hasStack()) {
            for (int i = INV_START; i <= INV_END; i++) {
                if (h.getSlot(i).getStack().isOf(Items.BLAZE_POWDER)) {
                    h.quickMove(player, i);
                    break;
                }
            }
        }

        // 4) Remplir jusqu'à 3 bouteilles correspondantes.
        for (int dst = BOTTLE_START; dst <= BOTTLE_END; dst++) {
            Slot target = h.getSlot(dst);
            for (int i = INV_START; i <= INV_END; i++) {
                Slot src = h.getSlot(i);
                if (BrewUtil.matchesInput(src.getStack(), bottle, req.potion())) {
                    ItemStack one = src.getStack().split(1);
                    target.setStack(one);
                    src.markDirty();
                    break;
                }
            }
        }

        // 5) Ingrédient (1 unité suffit : il est consommé une fois par cycle).
        Slot ingSlot = h.getSlot(INGREDIENT);
        for (int i = INV_START; i <= INV_END; i++) {
            Slot src = h.getSlot(i);
            if (src.getStack().isOf(ingredient)) {
                ingSlot.setStack(src.getStack().split(1));
                src.markDirty();
                break;
            }
        }

        h.sendContentUpdates();
    }
}
