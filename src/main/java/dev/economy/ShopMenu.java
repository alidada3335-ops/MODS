package dev.economy;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

/** Chest-style shop. Works with vanilla clients. */
public class ShopMenu extends ChestMenu {
    private final List<String> ids;

    private ShopMenu(int syncId, Inventory inv, SimpleContainer box, List<String> ids) {
        super(MenuType.GENERIC_9x6, syncId, inv, box, 6);
        this.ids = ids;
    }

    public static void open(ServerPlayer player) {
        SimpleContainer box = new SimpleContainer(54);
        List<String> ids = new ArrayList<>();
        EconomyMod.config.prices.forEach((id, price) -> {
            Item item = Trade.item(id);
            if (item == null || price.buy <= 0 || ids.size() >= 54) return;
            ItemStack icon = new ItemStack(item);
            icon.set(DataComponents.LORE, new ItemLore(List.of(
                    Component.literal("Buy: " + EconomyMod.money(price.buy)),
                    Component.literal("Left click: 1  |  Right click: 16"))));
            box.setItem(ids.size(), icon);
            ids.add(id);
        });
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new ShopMenu(syncId, inv, box, ids),
                Component.literal("Server Shop")));
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        // Never call super: nothing can be moved in or out of this menu.
        if (player instanceof ServerPlayer p && type == ClickType.PICKUP && slot >= 0 && slot < ids.size()) {
            p.sendSystemMessage(Component.literal(Trade.buy(p, ids.get(slot), button == 1 ? 16 : 1)));
        }
        sendAllDataToRemote();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }
}
