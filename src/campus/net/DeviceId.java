package campus.net;

import java.util.UUID;
import java.util.prefs.Preferences;

public final class DeviceId {
    private static final Preferences PREF = Preferences.userNodeForPackage(DeviceId.class);
    private static volatile String cached;

    private DeviceId() {
    }

    public static String get() {
        String id = cached;
        if (id != null) return id;
        synchronized (DeviceId.class) {
            id = PREF.get("deviceId", "");
            if (!valid(id)) {
                id = UUID.randomUUID().toString();
                PREF.put("deviceId", id);
                try {
                    PREF.flush();
                } catch (Exception ignored) {
                }
            }
            cached = id;
            return id;
        }
    }

    public static boolean valid(String id) {
        return id != null && id.matches("[0-9a-fA-F-]{36}");
    }
}
