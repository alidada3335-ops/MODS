package dev.economy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

public class Config {
    public static class Price {
        public long buy;   // 0 = cannot buy
        public long sell;  // 0 = cannot sell
        Price(long buy, long sell) { this.buy = buy; this.sell = sell; }
    }

    public String currency = "$";
    public long startBalance = 100;
    public long dailyReward = 100;
    public long streakBonus = 25;
    public int maxStreak = 7;
    public long mobKillReward = 3;
    public long mobDailyCap = 500;
    public int maxListings = 5;
    public Map<String, Price> prices = defaults();

    private static Map<String, Price> defaults() {
        Map<String, Price> m = new LinkedHashMap<>();
        m.put("minecraft:oak_log", new Price(12, 3));
        m.put("minecraft:cobblestone", new Price(4, 1));
        m.put("minecraft:wheat", new Price(8, 2));
        m.put("minecraft:carrot", new Price(8, 2));
        m.put("minecraft:potato", new Price(8, 2));
        m.put("minecraft:bread", new Price(20, 0));
        m.put("minecraft:cooked_beef", new Price(30, 0));
        m.put("minecraft:coal", new Price(20, 5));
        m.put("minecraft:iron_ingot", new Price(60, 15));
        m.put("minecraft:gold_ingot", new Price(90, 20));
        m.put("minecraft:diamond", new Price(500, 100));
        m.put("minecraft:emerald", new Price(150, 25));
        m.put("minecraft:ender_pearl", new Price(120, 15));
        m.put("minecraft:arrow", new Price(6, 0));
        m.put("minecraft:torch", new Price(4, 0));
        m.put("minecraft:saddle", new Price(800, 0));
        return m;
    }

    public static Config load() {
        Path file = FabricLoader.getInstance().getConfigDir().resolve("economy.json");
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        try {
            if (Files.exists(file)) return gson.fromJson(Files.readString(file), Config.class);
            Config c = new Config();
            Files.writeString(file, gson.toJson(c));
            return c;
        } catch (IOException e) {
            throw new RuntimeException("Cannot read " + file, e);
        }
    }
}
