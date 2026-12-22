package me.croabeast.inventory.nms.v26_4;

import me.croabeast.inventory.nms.MerchantInventory;
import me.croabeast.inventory.adventure.TextHolder;
import me.croabeast.inventory.nms.v26_4.util.TextHolderUtil;
import net.minecraft.core.component.DataComponentExactPredicate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.inventory.CraftInventory;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.inventory.CraftMerchant;
import org.bukkit.craftbukkit.inventory.view.CraftMerchantView;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Internal merchant inventory for 26.4.
 *
 * @since 0.1.1
 */
public class MerchantInventoryImpl extends MerchantInventory {

    @NotNull
    public Inventory createInventory(@NotNull TextHolder title) {
        // ClientSideMerchant.getCraftMerchant() throws when the inventory or view exposes its merchant.
        Merchant merchant = ((CraftMerchant) title.asMerchantTitle()).getMerchant();

        SimpleContainer container = new InventoryViewProvider() {
            @NotNull
            public AbstractContainerMenu createMenu(
                    int containerId,
                    @Nullable net.minecraft.world.entity.player.Inventory inventory,
                    @NotNull Player player
            ) {
                return new ContainerMerchantImpl(containerId, player, this, merchant);
            }

            @NotNull
            public Component getDisplayName() {
                return TextHolderUtil.toComponent(title);
            }
        };

        return new CraftMerchantInventory(merchant, container);
    }

    @Override
    public void sendMerchantOffers(@NotNull org.bukkit.entity.Player player,
                                   @NotNull List<? extends Map.Entry<? extends MerchantRecipe, ? extends Integer>> trades,
                                   int level, int experience) {
        MerchantOffers offers = new MerchantOffers();

        for (Map.Entry<? extends MerchantRecipe, ? extends Integer> entry : trades) {
            MerchantRecipe recipe = entry.getKey();
            List<ItemStack> ingredients = recipe.getIngredients();

            if (ingredients.size() < 1)
                throw new IllegalStateException("Merchant recipe has no ingredients");

            ItemStack itemA = ingredients.get(0);
            ItemStack itemB = null;

            if (ingredients.size() >= 2)
                itemB = ingredients.get(1);

            net.minecraft.world.item.ItemStack nmsItemA = CraftItemStack.asNMSCopy(itemA);
            net.minecraft.world.item.ItemStack nmsItemB = net.minecraft.world.item.ItemStack.EMPTY;
            net.minecraft.world.item.ItemStack nmsItemResult = CraftItemStack.asNMSCopy(recipe.getResult());

            if (itemB != null)
                nmsItemB = CraftItemStack.asNMSCopy(itemB);

            ItemCost itemCostA = convertItemStackToItemCost(nmsItemA);
            ItemCost itemCostB = convertItemStackToItemCost(nmsItemB);

            int uses = recipe.getUses();
            int maxUses = recipe.getMaxUses();
            int exp = recipe.getVillagerExperience();
            float multiplier = recipe.getPriceMultiplier();

            MerchantOffer merchantOffer = new MerchantOffer(
                    itemCostA, Optional.of(itemCostB), nmsItemResult, uses, maxUses, exp, multiplier
            );
            merchantOffer.setSpecialPriceDiff(entry.getValue());

            offers.add(merchantOffer);
        }

        ServerPlayer serverPlayer = getServerPlayer(player);
        int containerId = getContainerId(serverPlayer);

        serverPlayer.sendMerchantOffers(containerId, offers, level, experience, true, false);
    }

    /**
     * Converts an NMS item stack to an item cost.
     *
     * @param itemStack the item stack to convert
     * @return the item cost
     * @since 0.1.1
     */
    @NotNull
    private ItemCost convertItemStackToItemCost(@NotNull net.minecraft.world.item.ItemStack itemStack) {
        DataComponentExactPredicate predicate = DataComponentExactPredicate.allOf(itemStack.getComponents());

        return new ItemCost(itemStack.typeHolder(), itemStack.getCount(), predicate, itemStack);
    }

    /**
     * Gets the server player associated to this player
     *
     * @param player the player to get the server player from
     * @return the server player
     * @since 0.1.1
     */
    @NotNull
    private ServerPlayer getServerPlayer(@NotNull org.bukkit.entity.Player player) {
        return ((CraftPlayer) player).getHandle();
    }

    /**
     * Gets the containerId id for the inventory view the player currently has open
     *
     * @param nmsPlayer the player to get the containerId id for
     * @return the containerId id
     * @since 0.1.1
     */
    private int getContainerId(@NotNull Player nmsPlayer) {
        return nmsPlayer.containerMenu.containerId;
    }

    /**
     * This is a nice hack to get CraftBukkit to create custom inventories. By providing a container that is also a menu
     * provider, CraftBukkit will allow us to create a custom menu, rather than picking one of the built-in options.
     * That way, we can provide a menu with custom behaviour.
     *
     * @since 0.1.1
     */
    // MerchantContainer is not used: its constructor differs between Spigot and Paper since 26.4
    private abstract static class InventoryViewProvider extends SimpleContainer implements MenuProvider {

        /**
         * Creates a new inventory view provider with three slots.
         *
         * @since 0.1.1
         */
        public InventoryViewProvider() {
            super(3);
        }
    }

    private static class CraftMerchantInventory extends CraftInventory implements org.bukkit.inventory.MerchantInventory {

        private final Merchant merchant;

        CraftMerchantInventory(@NotNull Merchant merchant, @NotNull Container container) {
            super(container);
            this.merchant = merchant;
        }

        @Override
        public int getSelectedRecipeIndex() {
            return 0;
        }

        @Override
        public MerchantRecipe getSelectedRecipe() {
            return null;
        }

        @NotNull
        @Override
        public org.bukkit.inventory.Merchant getMerchant() {
            return merchant.getCraftMerchant();
        }

        @NotNull
        @Override
        public InventoryType getType() {
            return InventoryType.MERCHANT;
        }
    }

    /**
     * A custom container merchant
     *
     * @since 0.1.1
     */
    private static class ContainerMerchantImpl extends MerchantMenu {

        /**
         * The human entity viewing this menu.
         */
        @NotNull
        private final HumanEntity humanEntity;

        /**
         * The container for the items slots.
         */
        @NotNull
        private final SimpleContainer container;

        /**
         * The merchant.
         */
        @NotNull
        private final Merchant merchant;

        /**
         * The corresponding Bukkit view. Will be not null after the first call to {@link #getBukkitView()} and null
         * prior.
         */
        @Nullable
        private CraftMerchantView bukkitEntity;

        /**
         * Creates a new custom grindstone container for the specified player.
         *
         * @param containerId the container id
         * @param player      the player
         * @param container   the items slots
         * @param merchant the merchant
         * @since 0.1.1
         */
        public ContainerMerchantImpl(
                int containerId,
                @NotNull Player player,
                @NotNull SimpleContainer container,
                @NotNull Merchant merchant
        ) {
            super(containerId, player.getInventory(), merchant);

            this.humanEntity = player.getBukkitEntity();
            this.container = container;
            this.merchant = merchant;

            super.checkReachable = false;

            updateSlot(0, container);
            updateSlot(1, container);

            Slot slot = super.slots.get(2);

            Slot newSlot = new Slot(container, slot.getContainerSlot(), slot.x, slot.y, slot.getSection()) {
                @Override
                public boolean mayPickup(@Nullable Player player) {
                    return false;
                }

                @Override
                public boolean mayPlace(@Nullable net.minecraft.world.item.ItemStack itemStack) {
                    return false;
                }
            };
            newSlot.index = slot.index;

            super.slots.set(2, newSlot);
        }

        @NotNull
        public CraftMerchantView getBukkitView() {
            if (this.bukkitEntity != null)
                return this.bukkitEntity;

            CraftMerchantInventory inventory = new CraftMerchantInventory(this.merchant, this.container);

            this.bukkitEntity = new CraftMerchantView(this.humanEntity, inventory, this, this.merchant);

            return this.bukkitEntity;
        }

        @Override
        public void slotsChanged(@Nullable Container container) {}

        @Override
        public void removed(@Nullable Player player) {}

        @Override
        protected void clearContainer(@Nullable Player player, @Nullable Container container) {}

        @Override
        public void setSelectionHint(int i) {}

        @Override
        public void tryMoveItems(int i) {}

        /**
         * Updates the current slot at the specified index to a new slot. The new slot will have the same slot, x, y,
         * and index as the original. The container of the new slot will be set to the value specified.
         *
         * @param slotIndex the slot index to update
         * @param container the container of the new slot
         * @since 0.1.1
         */
        private void updateSlot(int slotIndex, @NotNull Container container) {
            Slot slot = super.slots.get(slotIndex);

            Slot newSlot = new Slot(container, slot.getContainerSlot(), slot.x, slot.y, slot.getSection());
            newSlot.index = slot.index;

            super.slots.set(slotIndex, newSlot);
        }
    }
}
