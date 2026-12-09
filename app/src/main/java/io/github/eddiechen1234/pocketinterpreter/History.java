package io.github.eddiechen1234.pocketinterpreter;

import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Recent translations, kept only on this device (SharedPreferences). */
final class History {
    static final int MAX = 30;

    static final class Item {
        final String from, to, src, out;
        Item(String from, String to, String src, String out) { this.from = from; this.to = to; this.src = src; this.out = out; }
    }

    private final SharedPreferences prefs;

    History(SharedPreferences prefs) { this.prefs = prefs; }

    List<Item> all() {
        List<Item> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs.getString("history", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                list.add(new Item(o.optString("f"), o.optString("t"), o.optString("s"), o.optString("r")));
            }
        } catch (Exception ignored) { }
        return list;
    }

    void add(String from, String to, String src, String out) {
        if (src.trim().isEmpty() || out.trim().isEmpty()) return;
        List<Item> list = all();
        for (int i = list.size() - 1; i >= 0; i--) {
            Item it = list.get(i);
            if (it.src.equals(src) && it.to.equals(to)) list.remove(i); // move duplicates to the top
        }
        list.add(0, new Item(from, to, src, out));
        while (list.size() > MAX) list.remove(list.size() - 1);
        save(list);
    }

    void clear() { save(new ArrayList<Item>()); }

    private void save(List<Item> list) {
        JSONArray a = new JSONArray();
        try {
            for (Item it : list) {
                a.put(new JSONObject().put("f", it.from).put("t", it.to).put("s", it.src).put("r", it.out));
            }
        } catch (Exception ignored) { }
        prefs.edit().putString("history", a.toString()).apply();
    }
}
