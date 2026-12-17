package com.k4sdev.funkyshops;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.util.config.Configuration;

/**
 * Coin balances. Amounts are kept in cents (long) so they never drift,
 * and saved to balances.yml as normal numbers (12.5 = 12.50 coins).
 */
public class Economy {
    private final File file;
    private final Map<String, Long> balances = new HashMap<String, Long>();   /* lower-case name -> cents */
    private final Map<String, String> names = new HashMap<String, String>();  /* lower-case name -> name as typed */
    private final long startCents;
    private boolean dirty = false;

    public Economy(File file, long startCents) {
        this.file = file;
        this.startCents = startCents;
        load();
    }

    private void load() {
        if (!file.exists()) return;
        Configuration c = new Configuration(file);
        c.load();
        List<String> keys = c.getKeys("balances");
        if (keys == null) return;
        for (String k : keys) {
            double v = c.getDouble("balances." + k, 0);
            balances.put(k.toLowerCase(), Math.round(v * 100));
            names.put(k.toLowerCase(), k);
        }
    }

    public synchronized void save() {
        if (!dirty) return;
        Configuration c = new Configuration(file);
        Map<String, Object> out = new HashMap<String, Object>();
        for (Map.Entry<String, Long> e : balances.entrySet()) {
            String n = names.containsKey(e.getKey()) ? names.get(e.getKey()) : e.getKey();
            out.put(n, e.getValue() / 100.0);
        }
        c.setProperty("balances", out);
        c.save();
        dirty = false;
    }

    public synchronized boolean hasAccount(String name) {
        return balances.containsKey(name.toLowerCase());
    }

    /** Gives a player the starting balance the first time they are seen. */
    public synchronized void ensureAccount(String name) {
        String k = name.toLowerCase();
        if (!balances.containsKey(k)) {
            balances.put(k, startCents);
            names.put(k, name);
            dirty = true;
        }
    }

    public synchronized long get(String name) {
        Long v = balances.get(name.toLowerCase());
        return v == null ? 0 : v;
    }

    public synchronized void set(String name, long cents) {
        String k = name.toLowerCase();
        balances.put(k, Math.max(0, cents));
        if (!names.containsKey(k)) names.put(k, name);
        dirty = true;
    }

    public synchronized void add(String name, long cents) {
        set(name, get(name) + cents);
    }

    /** Takes money only if the player has enough. */
    public synchronized boolean take(String name, long cents) {
        long have = get(name);
        if (have < cents) return false;
        set(name, have - cents);
        return true;
    }

    public synchronized List<Map.Entry<String, Long>> top(int n) {
        List<Map.Entry<String, Long>> l = sorted();
        return l.size() > n ? l.subList(0, n) : l;
    }

    /** Everyone, richest first. */
    public synchronized List<Map.Entry<String, Long>> sorted() {
        List<Map.Entry<String, Long>> l = new ArrayList<Map.Entry<String, Long>>();
        for (Map.Entry<String, Long> e : balances.entrySet()) {
            String nm = names.containsKey(e.getKey()) ? names.get(e.getKey()) : e.getKey();
            l.add(new java.util.AbstractMap.SimpleEntry<String, Long>(nm, e.getValue()));
        }
        Collections.sort(l, new Comparator<Map.Entry<String, Long>>() {
            public int compare(Map.Entry<String, Long> a, Map.Entry<String, Long> b) {
                return Long.compare(b.getValue(), a.getValue());
            }
        });
        return l;
    }

    /* ---- formatting and parsing ---- */

    /** 1250 -> "12.5", 1200 -> "12", 1205 -> "12.05" */
    public static String num(long cents) {
        long whole = cents / 100, frac = Math.abs(cents % 100);
        if (frac == 0) return Long.toString(whole);
        if (frac % 10 == 0) return whole + "." + (frac / 10);
        return whole + "." + (frac < 10 ? "0" : "") + frac;
    }

    /** Parses "12", "12.5", "12.50"; returns -1 if invalid or more than 2 decimals. */
    public static long parse(String s) {
        try {
            if (!s.matches("\\d{1,9}(\\.\\d{1,2})?")) return -1;
            java.math.BigDecimal d = new java.math.BigDecimal(s);
            return d.movePointRight(2).longValueExact();
        } catch (Exception e) {
            return -1;
        }
    }
}
