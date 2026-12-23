package dev.economy;

import com.mojang.serialization.JsonOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** Players selling items to each other. */
public class Market {
    public static String sell(MinecraftServer server, ServerPlayer p, long price) {
        ItemStack hand = p.getItemInHand(InteractionHand.MAIN_HAND);
        if (hand.isEmpty()) return "Hold the item you want to list.";
        Store s = EconomyMod.store;
        if (s.market.stream().filter(l -> l.seller.equals(p.getUUID())).count() >= EconomyMod.config.maxListings)
            return "You have too many listings.";
        Store.Listing l = new Store.Listing();
        l.id = s.nextId++;
        l.seller = p.getUUID();
        l.sellerName = p.getScoreboardName();
        l.price = price;
        l.item = ItemStack.CODEC.encodeStart(server.registryAccess().createSerializationContext(JsonOps.INSTANCE), hand).getOrThrow();
        s.market.add(l);
        hand.setCount(0);
        return "Listed as #" + l.id + " for " + EconomyMod.money(price);
    }

    public static ItemStack decode(MinecraftServer server, Store.Listing l) {
        return ItemStack.CODEC.parse(server.registryAccess().createSerializationContext(JsonOps.INSTANCE), l.item)
                .result().orElse(ItemStack.EMPTY);
    }

    private static Store.Listing find(int id) {
        return EconomyMod.store.market.stream().filter(l -> l.id == id).findFirst().orElse(null);
    }

    public static String buy(MinecraftServer server, ServerPlayer p, int id) {
        Store.Listing l = find(id);
        if (l == null) return "No listing #" + id;
        if (l.seller.equals(p.getUUID())) return "That is yours. Use /market cancel " + id;
        ItemStack stack = decode(server, l);
        if (stack.isEmpty()) return "That item cannot be loaded.";
        Bank bank = EconomyMod.store.bank;
        Bank.Account seller = bank.account(l.seller, l.sellerName, EconomyMod.config.startBalance);
        if (!bank.transfer(EconomyMod.account(p), seller, l.price)) return "You cannot afford this.";
        EconomyMod.store.market.remove(l);
        p.getInventory().placeItemBackInInventory(stack);
        ServerPlayer online = server.getPlayerList().getPlayer(l.seller);
        if (online != null) online.sendSystemMessage(Component.literal(
                p.getScoreboardName() + " bought your listing #" + id + " for " + EconomyMod.money(l.price)));
        return "Bought listing #" + id;
    }

    public static String cancel(MinecraftServer server, ServerPlayer p, int id) {
        Store.Listing l = find(id);
        if (l == null || !l.seller.equals(p.getUUID())) return "You have no listing #" + id;
        ItemStack stack = decode(server, l);
        if (stack.isEmpty()) return "That item cannot be loaded.";
        EconomyMod.store.market.remove(l);
        p.getInventory().placeItemBackInInventory(stack);
        return "Listing #" + id + " cancelled.";
    }
}
