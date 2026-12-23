package dev.economy;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.ZoneOffset;

public class EconomyMod implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("economy");
    public static Config config;
    public static Store store;

    public static Bank.Account account(ServerPlayer p) {
        return store.bank.account(p.getUUID(), p.getScoreboardName(), config.startBalance);
    }

    public static String money(long amount) {
        return config.currency + String.format("%,d", amount);
    }

    public static long today() {
        return LocalDate.now(ZoneOffset.UTC).toEpochDay();
    }

    @Override
    public void onInitialize() {
        config = Config.load();
        Arena.init();

        ServerLifecycleEvents.SERVER_STARTED.register(server -> store = Store.load(server));
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> store.save(server));
        ServerLifecycleEvents.AFTER_SAVE.register((server, flush, force) -> store.save(server));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> account(handler.getPlayer()));

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity.getType().getCategory() != MobCategory.MONSTER) return;
            if (!(source.getEntity() instanceof ServerPlayer p)) return;
            long paid = store.bank.killReward(account(p), today(), config.mobKillReward, config.mobDailyCap);
            if (paid > 0) p.displayClientMessage(Component.literal("+" + money(paid)), true);
        });

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> EconomyCommands.register(dispatcher));
    }
}
