package dev.economy;

import java.util.*;

/** Money logic only. No Minecraft imports, so it is easy to test. */
public class Bank {
    public static final long MAX = 1_000_000_000_000L;

    public static class Account {
        public String name = "?";
        public long balance;
        public long lastDaily = -1;
        public int streak;
        public long killDay = -1;
        public long killEarned;
    }

    public Map<UUID, Account> accounts = new HashMap<>();

    public Account account(UUID id, String name, long startBalance) {
        Account a = accounts.computeIfAbsent(id, k -> {
            Account n = new Account();
            n.balance = startBalance;
            return n;
        });
        a.name = name;
        return a;
    }

    public boolean add(Account a, long amount) {
        if (amount < 0 || amount > MAX - a.balance) return false;
        a.balance += amount;
        return true;
    }

    public boolean take(Account a, long amount) {
        if (amount < 0 || a.balance < amount) return false;
        a.balance -= amount;
        return true;
    }

    public boolean transfer(Account from, Account to, long amount) {
        if (from == to || amount <= 0 || from.balance < amount || amount > MAX - to.balance) return false;
        from.balance -= amount;
        to.balance += amount;
        return true;
    }

    /** Returns the reward, or 0 if already claimed today. */
    public long daily(Account a, long today, long base, long bonus, int maxStreak) {
        if (a.lastDaily >= today) return 0;
        a.streak = a.lastDaily == today - 1 ? Math.min(a.streak + 1, maxStreak) : 1;
        long reward = base + bonus * (a.streak - 1);
        if (!add(a, reward)) return 0;
        a.lastDaily = today;
        return reward;
    }

    public long killReward(Account a, long today, long reward, long dailyCap) {
        if (a.killDay != today) {
            a.killDay = today;
            a.killEarned = 0;
        }
        long paid = Math.max(0, Math.min(reward, dailyCap - a.killEarned));
        if (!add(a, paid)) return 0;
        a.killEarned += paid;
        return paid;
    }

    public List<Account> top(int n) {
        return accounts.values().stream()
                .sorted(Comparator.comparingLong((Account a) -> a.balance).reversed())
                .limit(n).toList();
    }
}
