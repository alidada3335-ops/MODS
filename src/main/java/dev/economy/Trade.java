package dev.economy;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Buying from and selling to the server shop. */
public class Trade {
    public static String idOf(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    public static Item item(String id) {
        Identifier key = Identifier.tryParse(id);
        return key == null ? null : BuiltInRegistries.ITEM.getOptional(key).orElse(null);
    }

    /** Returns a message for the player. */
    public static String buy(ServerPlayer p, String id, int amount) {
        Config.Price price = EconomyMod.config.prices.get(id);
        Item item = item(id);
        if (item == null || price == null || price.buy <= 0) return "That item is not for sale.";
        long cost = price.buy * amount;
        if (!EconomyMod.store.bank.take(EconomyMod.account(p), cost)) return "You need " + EconomyMod.money(cost) + ".";
        int left = amount;
        while (left > 0) {
            ItemStack stack = new ItemStack(item);
            int n = Math.min(left, stack.getMaxStackSize());
            stack.setCount(n);
            p.getInventory().placeItemBackInInventory(stack);
            left -= n;
        }
        return "Bought " + amount + "x " + id + " for " + EconomyMod.money(cost);
    }

    /** Sells one stack. Renamed, enchanted or damaged items are never sold. */
    public static long sell(ServerPlayer p, ItemStack stack) {
        if (stack.isEmpty() || !stack.getComponentsPatch().isEmpty()) return 0;
        Config.Price price = EconomyMod.config.prices.get(idOf(stack.getItem()));
        if (price == null || price.sell <= 0) return 0;
        long total = price.sell * stack.getCount();
        if (!EconomyMod.store.bank.add(EconomyMod.account(p), total)) return 0;
        stack.setCount(0);
        return total;
    }
}
