package dev.economy;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;

import java.util.*;

import static net.minecraft.commands.Commands.*;

/** PvP arena: one bot at a time. The next one comes after the fight ends. */
public class Arena {
    private static final int X = 10000, Y = 200, Z = 10000, SIZE = 20;
    private static Mob current;
    private static int round, wait, ticks;

    public static void init() {
        CommandRegistrationCallback.EVENT.register((d, access, env) -> {
            d.register(literal("arena").requires(hasPermission(LEVEL_GAMEMASTERS))
                    .then(literal("tp").executes(c -> enter(c.getSource())))
                    .then(literal("kit").executes(c -> kit(c.getSource())))
                    .then(literal("chest").executes(c -> chest(c.getSource()))));
            // adds "/tp arena" next to the normal /tp command
            d.register(literal("tp").then(literal("arena").executes(c -> enter(c.getSource()))));
        });
        ServerTickEvents.END_SERVER_TICK.register(Arena::tick);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> clear());
    }

    private static int enter(CommandSourceStack src) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        ServerLevel level = src.getServer().overworld();
        build(level);
        p.teleportTo(level, X + 0.5, Y + 1, Z - SIZE + 3.5, Set.of(), 0f, 0f, true);
        src.sendSuccess(() -> Component.literal("Welcome to the arena! /arena kit for gear."), false);
        return 1;
    }

    private static void build(ServerLevel level) {
        for (int x = -SIZE; x <= SIZE; x++) {
            for (int z = -SIZE; z <= SIZE; z++) {
                level.setBlockAndUpdate(new BlockPos(X + x, Y, Z + z), Blocks.SMOOTH_STONE.defaultBlockState());
                if (Math.abs(x) == SIZE || Math.abs(z) == SIZE)
                    for (int y = 1; y <= 8; y++)
                        level.setBlockAndUpdate(new BlockPos(X + x, Y + y, Z + z), Blocks.BARRIER.defaultBlockState());
            }
        }
    }

    private static boolean inside(ServerPlayer p, ServerLevel level) {
        return p.level() == level && p.isAlive() && !p.isSpectator()
                && Math.abs(p.getX() - X) <= SIZE + 1 && Math.abs(p.getZ() - Z) <= SIZE + 1
                && p.getY() >= Y && p.getY() <= Y + 40;
    }

    private static void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        List<ServerPlayer> players = server.getPlayerList().getPlayers().stream()
                .filter(p -> inside(p, level)).toList();
        if (players.isEmpty()) {
            clear();
            return;
        }
        ticks++;
        if (current != null && !current.isAlive()) {
            for (ServerPlayer p : players)
                p.sendSystemMessage(Component.literal("Fight over! Next bot in 5 seconds."));
            current = null;
            round = (round + 1) % 3;
            wait = 0;
        }
        if (current == null) {
            if (++wait >= 100) {
                current = spawn(level, round);
                wait = 0;
            }
            return;
        }
        Mob bot = current;
        ServerPlayer target = players.stream().filter(p -> !p.isCreative())
                .min(Comparator.comparingDouble(p -> p.distanceToSqr(bot))).orElse(null);
        if (target == null) return;
        bot.setTarget(target);
        double dist = bot.distanceTo(target);
        if (ticks % 40 == 0 && bot.onGround() && dist > 3 && dist < 12) { // leap attack
            double dx = target.getX() - bot.getX(), dz = target.getZ() - bot.getZ();
            double len = Math.max(0.1, Math.sqrt(dx * dx + dz * dz));
            bot.push(dx / len * 0.9, 0.55, dz / len * 0.9);
        }
    }

    private static void clear() {
        if (current != null) current.discard();
        current = null;
        round = 0;
        wait = 0;
    }

    private static Mob spawn(ServerLevel level, int i) {
        Mob bot = EntityType.HUSK.create(level, EntitySpawnReason.COMMAND);
        if (bot == null) return null;
        MinecraftServer s = level.getServer();
        bot.snapTo(X + 0.5, Y + 1, Z + SIZE - 4.5, 180f, 0f);
        bot.setCustomName(Component.literal("PvP Bot " + (i + 1)));
        bot.setCustomNameVisible(true);
        bot.setPersistenceRequired();
        bot.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60);
        bot.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.32);
        bot.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(64);
        bot.setHealth(60);
        equip(bot, EquipmentSlot.HEAD, helmet(s));
        equip(bot, EquipmentSlot.CHEST, chestplate(s));
        equip(bot, EquipmentSlot.LEGS, leggings(s));
        equip(bot, EquipmentSlot.FEET, boots(s));
        equip(bot, EquipmentSlot.MAINHAND, sword(s));
        equip(bot, EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        level.addFreshEntity(bot);
        return bot;
    }

    private static void equip(Mob bot, EquipmentSlot slot, ItemStack stack) {
        bot.setItemSlot(slot, stack);
        bot.setDropChance(slot, 0f); // bots never drop their gear
    }

    // ---------- gear ----------

    private static ItemStack named(Item item, String name) {
        ItemStack s = new ItemStack(item);
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return s;
    }

    private static void ench(MinecraftServer server, ItemStack s, ResourceKey<Enchantment> key, int level) {
        s.enchant(server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key), level);
    }

    private static ItemStack armor(MinecraftServer s, Item item, String name) {
        ItemStack a = named(item, name);
        ench(s, a, Enchantments.PROTECTION, 4);
        ench(s, a, Enchantments.UNBREAKING, 3);
        ench(s, a, Enchantments.MENDING, 1);
        ench(s, a, Enchantments.THORNS, 3);
        return a;
    }

    private static ItemStack helmet(MinecraftServer s) {
        ItemStack a = armor(s, Items.NETHERITE_HELMET, "Arena Helmet");
        ench(s, a, Enchantments.RESPIRATION, 3);
        ench(s, a, Enchantments.AQUA_AFFINITY, 1);
        return a;
    }

    private static ItemStack chestplate(MinecraftServer s) {
        return armor(s, Items.NETHERITE_CHESTPLATE, "Arena Chestplate");
    }

    private static ItemStack leggings(MinecraftServer s) {
        ItemStack a = armor(s, Items.NETHERITE_LEGGINGS, "Arena Leggings");
        ench(s, a, Enchantments.SWIFT_SNEAK, 3);
        return a;
    }

    private static ItemStack boots(MinecraftServer s) {
        ItemStack a = armor(s, Items.NETHERITE_BOOTS, "Arena Boots");
        ench(s, a, Enchantments.FEATHER_FALLING, 4);
        ench(s, a, Enchantments.DEPTH_STRIDER, 3);
        ench(s, a, Enchantments.SOUL_SPEED, 3);
        return a;
    }

    private static ItemStack sword(MinecraftServer s) {
        ItemStack w = named(Items.NETHERITE_SWORD, "OP Sword");
        ench(s, w, Enchantments.SHARPNESS, 7);
        ench(s, w, Enchantments.FIRE_ASPECT, 2);
        ench(s, w, Enchantments.KNOCKBACK, 2);
        ench(s, w, Enchantments.LOOTING, 3);
        ench(s, w, Enchantments.SWEEPING_EDGE, 3);
        ench(s, w, Enchantments.UNBREAKING, 3);
        ench(s, w, Enchantments.MENDING, 1);
        return w;
    }

    private static ItemStack mace(MinecraftServer s) {
        ItemStack w = named(Items.MACE, "Wind Burst Mace");
        ench(s, w, Enchantments.WIND_BURST, 3);
        ench(s, w, Enchantments.DENSITY, 5);
        ench(s, w, Enchantments.UNBREAKING, 3);
        ench(s, w, Enchantments.MENDING, 1);
        return w;
    }

    private static ItemStack tool(MinecraftServer s, Item item, String name) {
        ItemStack t = named(item, name);
        ench(s, t, Enchantments.EFFICIENCY, 5);
        ench(s, t, Enchantments.FORTUNE, 3);
        ench(s, t, Enchantments.UNBREAKING, 3);
        ench(s, t, Enchantments.MENDING, 1);
        return t;
    }

    private static List<ItemStack> kitItems(MinecraftServer s) {
        List<ItemStack> k = new ArrayList<>(List.of(
                sword(s), mace(s), tool(s, Items.NETHERITE_AXE, "OP Axe"),
                tool(s, Items.NETHERITE_PICKAXE, "OP Pickaxe"),
                helmet(s), chestplate(s), leggings(s), boots(s),
                new ItemStack(Items.WIND_CHARGE, 64), new ItemStack(Items.ENDER_PEARL, 16),
                new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 64), new ItemStack(Items.GOLDEN_CARROT, 64)));
        for (int i = 0; i < 6; i++) k.add(new ItemStack(Items.TOTEM_OF_UNDYING));
        return k;
    }

    private static int kit(CommandSourceStack src) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        for (ItemStack s : kitItems(src.getServer())) p.getInventory().placeItemBackInInventory(s);
        src.sendSuccess(() -> Component.literal("OP kit added."), false);
        return 1;
    }

    /** Puts full shulker boxes into EMPTY ender chest slots only. */
    private static int chest(CommandSourceStack src) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        var chest = p.getEnderChestInventory();
        int added = 0;
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            if (!chest.getItem(slot).isEmpty()) continue;
            ItemStack box = named(Items.SHULKER_BOX, "PvP Kit " + (slot + 1));
            box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(kitItems(src.getServer())));
            chest.setItem(slot, box);
            added++;
        }
        int n = added;
        src.sendSuccess(() -> Component.literal("Added " + n + " kit shulker boxes to your ender chest."), false);
        return 1;
    }
}
