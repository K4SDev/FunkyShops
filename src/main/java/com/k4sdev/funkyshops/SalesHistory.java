package com.k4sdev.funkyshops;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.bukkit.util.config.Configuration;

/**
 * What sold at each owner's shops, and when the owner was last online,
 * so they can see what happened while they were away. Saved in sales.yml.
 */
public class SalesHistory {
    public static final int KEEP = 100;   /* entries kept per owner */

    public static class Entry {
        public long time;
        public String customer;
        public boolean customerBought;    /* true: customer bought from the shop; false: sold to it */
        public int amount, itemId, itemData;
        public long price;
        public String where;

        String encode() {
            return time + "|" + customer + "|" + (customerBought ? "B" : "S") + "|" + amount + "|" + itemId + "|" + itemData + "|" + price + "|" + where;
        }

        static Entry decode(String s) {
            String[] p = s.split("\\|", 8);
            if (p.length < 8) return null;
            try {
                Entry e = new Entry();
                e.time = Long.parseLong(p[0]); e.customer = p[1]; e.customerBought = "B".equals(p[2]);
                e.amount = Integer.parseInt(p[3]); e.itemId = Integer.parseInt(p[4]); e.itemData = Integer.parseInt(p[5]);
                e.price = Long.parseLong(p[6]); e.where = p[7];
                return e;
            } catch (NumberFormatException ex) { return null; }
        }
    }

    private final File file;
    private final Map<String, List<Entry>> sales = new HashMap<String, List<Entry>>();   /* lower-case owner -> newest last */
    private final Map<String, Long> lastSeen = new HashMap<String, Long>();
    private boolean dirty;

    public SalesHistory(File file) {
        this.file = file;
        load();
    }

    private void load() {
        if (!file.exists()) return;
        Configuration c = new Configuration(file);
        c.load();
        List<String> owners = c.getKeys("sales");
        if (owners != null) for (String o : owners) {
            List<Entry> l = new ArrayList<Entry>();
            for (String s : c.getStringList("sales." + o, new ArrayList<String>())) {
                Entry e = Entry.decode(s);
                if (e != null) l.add(e);
            }
            sales.put(o.toLowerCase(), l);
        }
        List<String> seen = c.getKeys("last-seen");
        if (seen != null) for (String o : seen) {
            String v = c.getString("last-seen." + o, "0");
            try { lastSeen.put(o.toLowerCase(), Long.parseLong(v)); } catch (NumberFormatException e) { }
        }
    }

    public synchronized void save() {
        if (!dirty) return;
        Configuration c = new Configuration(file);
        Map<String, Object> s = new HashMap<String, Object>();
        for (Map.Entry<String, List<Entry>> e : sales.entrySet()) {
            List<String> l = new ArrayList<String>();
            for (Entry x : e.getValue()) l.add(x.encode());
            s.put(e.getKey(), l);
        }
        Map<String, Object> seen = new HashMap<String, Object>();
        for (Map.Entry<String, Long> e : lastSeen.entrySet()) seen.put(e.getKey(), Long.toString(e.getValue()));   /* as text: YAML ints are 32-bit here */
        c.setProperty("sales", s);
        c.setProperty("last-seen", seen);
        c.save();
        dirty = false;
    }

    public synchronized void record(String owner, Entry e) {
        String k = owner.toLowerCase();
        List<Entry> l = sales.get(k);
        if (l == null) { l = new ArrayList<Entry>(); sales.put(k, l); }
        l.add(e);
        while (l.size() > KEEP) l.remove(0);
        dirty = true;
        save();
    }

    /** Newest first. */
    public synchronized List<Entry> get(String owner) {
        List<Entry> l = sales.get(owner.toLowerCase());
        List<Entry> out = new ArrayList<Entry>();
        if (l != null) for (int i = l.size() - 1; i >= 0; i--) out.add(l.get(i));
        return out;
    }

    /** Sales since the owner was last online (empty if we've never seen them leave). */
    public synchronized List<Entry> sinceLastSeen(String owner) {
        Long t = lastSeen.get(owner.toLowerCase());
        List<Entry> out = new ArrayList<Entry>();
        if (t == null) return out;
        for (Entry e : get(owner)) if (e.time > t) out.add(e);
        return out;
    }

    public synchronized void seen(String owner) {
        lastSeen.put(owner.toLowerCase(), System.currentTimeMillis());
        dirty = true;
        save();
    }

    /** "just now", "5m ago", "3h ago", "2d ago" */
    public static String ago(long time) {
        long s = (System.currentTimeMillis() - time) / 1000;
        if (s < 60) return "just now";
        if (s < 3600) return (s / 60) + "m ago";
        if (s < 86400) return (s / 3600) + "h ago";
        return (s / 86400) + "d ago";
    }
}
