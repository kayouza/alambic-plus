package com.alambic.client;

import com.alambic.BrewRequestPayload;
import com.alambic.BrewUtil;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potion;
import net.minecraft.recipe.BrewingRecipeRegistry;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/** Panneau à gauche de l'alambic : liste des recettes, clic = relance. */
public class RecipePanel extends ClickableWidget {
    private static final int ROW = 18, HEADER = 18;

    private record Entry(ItemStack input, ItemStack ingredient, ItemStack output,
                         Item bottle, Identifier potionId) {}

    private final List<Entry> all = new ArrayList<>();
    private List<Entry> shown = new ArrayList<>();
    private boolean onlyAvailable = true;
    private int scroll = 0;
    private int refreshCounter = 0;

    public RecipePanel(int x, int y, int w, int h) {
        super(x, y, w, h, Text.empty());
        buildAll();
        refreshShown();
    }

    private void buildAll() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return;
        BrewingRecipeRegistry reg = mc.world.getBrewingRecipeRegistry();

        List<ItemStack> ingredients = new ArrayList<>();
        for (Item item : Registries.ITEM) {
            ItemStack s = new ItemStack(item);
            if (reg.isValidIngredient(s)) ingredients.add(s);
        }

        List<RegistryEntry.Reference<Potion>> potions = Registries.POTION.streamEntries().toList();
        for (Item bottle : List.of(Items.POTION, Items.SPLASH_POTION, Items.LINGERING_POTION)) {
            for (RegistryEntry.Reference<Potion> p : potions) {
                ItemStack in = PotionContentsComponent.createStack(bottle, p);
                for (ItemStack ing : ingredients) {
                    if (reg.hasRecipe(in, ing)) {
                        ItemStack out = reg.craft(ing, in);
                        if (!out.isEmpty() && !ItemStack.areItemsAndComponentsEqual(in, out)) {
                            all.add(new Entry(in, ing, out, bottle, p.registryKey().getValue()));
                        }
                    }
                }
            }
        }
    }

    private void refreshShown() {
        MinecraftClient mc = MinecraftClient.getInstance();
        PlayerInventory inv = mc.player == null ? null : mc.player.getInventory();
        List<Entry> result = new ArrayList<>();
        for (Entry e : all) {
            if (!onlyAvailable || (inv != null && canBrew(inv, e))) result.add(e);
        }
        shown = result;
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
    }

    private static boolean canBrew(PlayerInventory inv, Entry e) {
        boolean ing = false, bottle = false;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = inv.getStack(i);
            if (s.isOf(e.ingredient.getItem())) ing = true;
            if (BrewUtil.matchesInput(s, e.bottle, e.potionId)) bottle = true;
        }
        return ing && bottle;
    }

    private int visibleRows() {
        return Math.max(1, (height - HEADER - 4) / ROW);
    }

    private int maxScroll() {
        return Math.max(0, shown.size() - visibleRows());
    }

    @Override
    protected void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
        if (++refreshCounter % 20 == 0) refreshShown();

        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        int x = getX(), y = getY();
        ctx.fill(x, y, x + width, y + height, 0xD0101010);
        ctx.drawBorder(x, y, width, height, 0xFF555555);

        String label = (onlyAvailable ? "[x] " : "[ ] ") + "Dispo (" + shown.size() + ")";
        ctx.drawText(tr, Text.literal(label), x + 4, y + 5, 0xFFFFFF, false);

        if (shown.isEmpty()) {
            ctx.drawText(tr, Text.literal("Aucune recette"), x + 4, y + HEADER + 4, 0xAAAAAA, false);
            return;
        }

        ItemStack hovered = null;
        int rows = visibleRows();
        for (int r = 0; r < rows; r++) {
            int idx = scroll + r;
            if (idx >= shown.size()) break;
            Entry e = shown.get(idx);
            int ry = y + HEADER + r * ROW;
            boolean over = mouseX >= x && mouseX < x + width && mouseY >= ry && mouseY < ry + ROW;
            if (over) ctx.fill(x + 1, ry, x + width - 1, ry + ROW, 0x60FFFFFF);

            ctx.drawItem(e.input, x + 4, ry + 1);
            ctx.drawText(tr, Text.literal("+"), x + 22, ry + 5, 0xFFFFFF, false);
            ctx.drawItem(e.ingredient, x + 30, ry + 1);
            ctx.drawText(tr, Text.literal("\u2192"), x + 50, ry + 5, 0xFFFFFF, false);
            ctx.drawItem(e.output, x + 64, ry + 1);
            if (over) hovered = e.output;
        }
        if (hovered != null) ctx.drawItemTooltip(tr, hovered, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (!isMouseOver(mx, my)) return false;
        if (my < getY() + HEADER) {
            onlyAvailable = !onlyAvailable;
            scroll = 0;
            refreshShown();
            return true;
        }
        int r = (int) ((my - getY() - HEADER) / ROW);
        int idx = scroll + r;
        if (r >= 0 && r < visibleRows() && idx < shown.size()) {
            Entry e = shown.get(idx);
            ClientPlayNetworking.send(new BrewRequestPayload(
                    Registries.ITEM.getId(e.ingredient.getItem()),
                    Registries.ITEM.getId(e.bottle),
                    e.potionId));
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double hAmount, double vAmount) {
        if (!isMouseOver(mx, my)) return false;
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(vAmount)));
        return true;
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {}
}
