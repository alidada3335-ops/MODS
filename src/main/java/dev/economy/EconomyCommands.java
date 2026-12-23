package dev.economy;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import static net.minecraft.commands.Commands.*;

public class EconomyCommands {
    interface Action {
        String run(CommandContext<CommandSourceStack> c, ServerPlayer p) throws CommandSyntaxException;
    }

    /** Runs a player command, saves, then replies. */
    private static com.mojang.brigadier.Command<CommandSourceStack> player(Action action) {
        return c -> {
            String reply = action.run(c, c.getSource().getPlayerOrException());
            EconomyMod.store.save(c.getSource().getServer());
            c.getSource().sendSuccess(() -> Component.literal(reply), false);
            return 1;
        };
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(literal("balance")
                .executes(player((c, p) -> "Balance: " + EconomyMod.money(EconomyMod.account(p).balance)))
                .then(argument("player", EntityArgument.player()).executes(player((c, p) -> {
                    ServerPlayer t = EntityArgument.getPlayer(c, "player");
                    return t.getScoreboardName() + ": " + EconomyMod.money(EconomyMod.account(t).balance);
                }))));

        d.register(literal("pay").then(argument("player", EntityArgument.player())
                .then(argument("amount", LongArgumentType.longArg(1, Bank.MAX)).executes(player((c, p) -> {
                    ServerPlayer t = EntityArgument.getPlayer(c, "player");
                    long n = LongArgumentType.getLong(c, "amount");
                    if (!EconomyMod.store.bank.transfer(EconomyMod.account(p), EconomyMod.account(t), n))
                        return "Payment failed (not enough money, or paying yourself).";
                    t.sendSystemMessage(Component.literal(p.getScoreboardName() + " paid you " + EconomyMod.money(n)));
                    return "Paid " + EconomyMod.money(n) + " to " + t.getScoreboardName();
                })))));

        d.register(literal("baltop").executes(player((c, p) -> {
            StringBuilder s = new StringBuilder("Richest players:");
            int i = 1;
            for (Bank.Account a : EconomyMod.store.bank.top(10))
                s.append('\n').append(i++).append(". ").append(a.name).append(" - ").append(EconomyMod.money(a.balance));
            return s.toString();
        })));

        d.register(literal("daily").executes(player((c, p) -> {
            Config cfg = EconomyMod.config;
            Bank.Account a = EconomyMod.account(p);
            long got = EconomyMod.store.bank.daily(a, EconomyMod.today(), cfg.dailyReward, cfg.streakBonus, cfg.maxStreak);
            return got == 0 ? "Already claimed today. Come back tomorrow (UTC)."
                    : "Daily reward: " + EconomyMod.money(got) + " (streak " + a.streak + ")";
        })));

        d.register(literal("shop").executes(c -> {
            ShopMenu.open(c.getSource().getPlayerOrException());
            return 1;
        }));

        d.register(literal("buy").then(argument("item", StringArgumentType.word())
                .suggests((c, b) -> SharedSuggestionProvider.suggest(EconomyMod.config.prices.keySet().stream()
                        .map(id -> id.replace("minecraft:", "")), b))
                .executes(player((c, p) -> Trade.buy(p, fullId(c), 1)))
                .then(argument("amount", IntegerArgumentType.integer(1, 2304))
                        .executes(player((c, p) -> Trade.buy(p, fullId(c), IntegerArgumentType.getInteger(c, "amount")))))));

        d.register(literal("sell")
                .then(literal("hand").executes(player((c, p) -> {
                    long got = Trade.sell(p, p.getItemInHand(InteractionHand.MAIN_HAND));
                    return got == 0 ? "You cannot sell that item." : "Sold for " + EconomyMod.money(got);
                })))
                .then(literal("all").executes(player((c, p) -> {
                    long total = 0;
                    for (ItemStack stack : p.getInventory().getNonEquipmentItems()) total += Trade.sell(p, stack);
                    return total == 0 ? "Nothing to sell." : "Sold everything for " + EconomyMod.money(total);
                }))));

        d.register(literal("worth").executes(player((c, p) -> {
            ItemStack hand = p.getItemInHand(InteractionHand.MAIN_HAND);
            Config.Price price = EconomyMod.config.prices.get(Trade.idOf(hand.getItem()));
            if (price == null || price.sell <= 0) return "The shop does not buy this item.";
            return "Each: " + EconomyMod.money(price.sell) + ", stack in hand: " + EconomyMod.money(price.sell * hand.getCount());
        })));

        d.register(literal("market")
                .then(literal("sell").then(argument("price", LongArgumentType.longArg(1, Bank.MAX))
                        .executes(player((c, p) -> Market.sell(c.getSource().getServer(), p, LongArgumentType.getLong(c, "price"))))))
                .then(literal("list")
                        .executes(player((c, p) -> page(c, 1)))
                        .then(argument("page", IntegerArgumentType.integer(1))
                                .executes(player((c, p) -> page(c, IntegerArgumentType.getInteger(c, "page"))))))
                .then(literal("buy").then(argument("id", IntegerArgumentType.integer(1))
                        .executes(player((c, p) -> Market.buy(c.getSource().getServer(), p, IntegerArgumentType.getInteger(c, "id"))))))
                .then(literal("cancel").then(argument("id", IntegerArgumentType.integer(1))
                        .executes(player((c, p) -> Market.cancel(c.getSource().getServer(), p, IntegerArgumentType.getInteger(c, "id")))))));

        d.register(literal("eco").requires(hasPermission(LEVEL_GAMEMASTERS))
                .then(admin("give")).then(admin("take")).then(admin("set")));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> admin(String mode) {
        return literal(mode).then(argument("player", EntityArgument.player())
                .then(argument("amount", LongArgumentType.longArg(0, Bank.MAX)).executes(c -> {
                    ServerPlayer t = EntityArgument.getPlayer(c, "player");
                    long n = LongArgumentType.getLong(c, "amount");
                    Bank.Account a = EconomyMod.account(t);
                    boolean ok = switch (mode) {
                        case "give" -> EconomyMod.store.bank.add(a, n);
                        case "take" -> EconomyMod.store.bank.take(a, n);
                        default -> { a.balance = n; yield true; }
                    };
                    EconomyMod.store.save(c.getSource().getServer());
                    String reply = ok ? a.name + " now has " + EconomyMod.money(a.balance) : "Amount out of range.";
                    c.getSource().sendSuccess(() -> Component.literal(reply), true);
                    return ok ? 1 : 0;
                })));
    }

    private static String fullId(CommandContext<CommandSourceStack> c) {
        return "minecraft:" + StringArgumentType.getString(c, "item");
    }

    private static String page(CommandContext<CommandSourceStack> c, int page) {
        var market = EconomyMod.store.market;
        int pages = Math.max(1, (market.size() + 7) / 8);
        int n = Math.min(page, pages);
        StringBuilder s = new StringBuilder("Market page " + n + "/" + pages);
        for (Store.Listing l : market.subList((n - 1) * 8, Math.min(n * 8, market.size()))) {
            ItemStack stack = Market.decode(c.getSource().getServer(), l);
            s.append("\n#").append(l.id).append(' ').append(stack.getCount()).append("x ")
                    .append(stack.getHoverName().getString()).append(" - ").append(EconomyMod.money(l.price))
                    .append(" (").append(l.sellerName).append(')');
        }
        return s.toString();
    }
}
