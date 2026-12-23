package dev.economy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Everything saved per world, in <world>/economy.json */
public class Store {
    public static class Listing {
        public int id;
        public UUID seller;
        public String sellerName;
        public long price;
        public JsonElement item;
    }

    public Bank bank = new Bank();
    public List<Listing> market = new ArrayList<>();
    public int nextId = 1;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("economy.json");
    }

    public static Store load(MinecraftServer server) {
        Path f = file(server);
        if (!Files.exists(f)) return new Store();
        try {
            return GSON.fromJson(Files.readString(f), Store.class);
        } catch (IOException e) {
            throw new RuntimeException("Cannot read " + f, e);
        }
    }

    public void save(MinecraftServer server) {
        Path f = file(server);
        Path tmp = f.resolveSibling("economy.json.tmp");
        try {
            Files.writeString(tmp, GSON.toJson(this));
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            EconomyMod.LOG.error("Could not save economy data", e);
        }
    }
}
