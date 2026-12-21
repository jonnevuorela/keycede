package dev.jonnevuorela.keycede;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** Stores button-to-app mappings in SharedPreferences. */
final class MappingStore {
    static final String PREFS = "mappings";
    private static final String KEY_PREFIX = "key_";

    private MappingStore() {
    }

    static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static List<Mapping> loadAll(Context context) {
        List<Mapping> out = new ArrayList<>();
        Map<String, ?> all = prefs(context).getAll();
        for (Map.Entry<String, ?> entry : all.entrySet()) {
            String name = entry.getKey();
            if (!name.startsWith(KEY_PREFIX)) {
                continue;
            }
            int keyCode;
            try {
                keyCode = Integer.parseInt(name.substring(KEY_PREFIX.length()));
            } catch (NumberFormatException e) {
                continue;
            }
            if (!(entry.getValue() instanceof String)) {
                continue;
            }
            try {
                JSONObject obj = new JSONObject((String) entry.getValue());
                String component = obj.optString("component", "");
                String packageName = obj.optString("package", "");
                String label = obj.optString("label", "");
                if (component.isEmpty() || packageName.isEmpty()) {
                    continue;
                }
                out.add(new Mapping(keyCode, component, packageName,
                        label.isEmpty() ? packageName : label));
            } catch (JSONException ignored) {
            }
        }
        Collections.sort(out, (a, b) -> Integer.compare(a.keyCode, b.keyCode));
        return out;
    }

    static void save(Context context, int keyCode, String component, String packageName, String appLabel) {
        JSONObject obj = new JSONObject();
        try {
            obj.put("component", component);
            obj.put("package", packageName);
            obj.put("label", appLabel);
        } catch (JSONException ignored) {
        }
        prefs(context).edit().putString(KEY_PREFIX + keyCode, obj.toString()).apply();
    }

    static void remove(Context context, int keyCode) {
        prefs(context).edit().remove(KEY_PREFIX + keyCode).apply();
    }

    static void clear(Context context) {
        SharedPreferences prefs = prefs(context);
        SharedPreferences.Editor editor = prefs.edit();
        for (String name : prefs.getAll().keySet()) {
            if (name.startsWith(KEY_PREFIX)) {
                editor.remove(name);
            }
        }
        editor.apply();
    }
}
