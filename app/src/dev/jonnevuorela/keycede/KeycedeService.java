package dev.jonnevuorela.keycede;

import android.accessibilityservice.AccessibilityService;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Watches remote key events. In normal use it consumes a mapped button and opens its app.
 * While the app is listening for a new button, it captures the next non-navigation key.
 */
public class KeycedeService extends AccessibilityService {
    public interface CaptureListener {
        void onKeyCaptured(int keyCode);
    }

    private static final Object CAPTURE_LOCK = new Object();
    private static KeycedeService sInstance;
    private static CaptureListener sCaptureListener;
    /** Keycode whose events are still swallowed while a capture is finishing. */
    private static int sSwallowUntilUp = -1;

    private volatile Map<Integer, Mapping> mMappings = Collections.emptyMap();
    private SharedPreferences mPrefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener mPrefsListener =
            new SharedPreferences.OnSharedPreferenceChangeListener() {
                @Override
                public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
                    reloadMappings();
                }
            };

    public static boolean isConnected() {
        synchronized (CAPTURE_LOCK) {
            return sInstance != null;
        }
    }

    /** Starts listening for one button press. Returns false if the service isn't bound. */
    public static boolean startCapture(CaptureListener listener) {
        synchronized (CAPTURE_LOCK) {
            if (sInstance == null) {
                return false;
            }
            sSwallowUntilUp = -1;
            sCaptureListener = listener;
            return true;
        }
    }

    public static void stopCapture() {
        synchronized (CAPTURE_LOCK) {
            sCaptureListener = null;
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        synchronized (CAPTURE_LOCK) {
            sInstance = this;
        }
        mPrefs = MappingStore.prefs(this);
        mPrefs.registerOnSharedPreferenceChangeListener(mPrefsListener);
        reloadMappings();
    }

    @Override
    public void onDestroy() {
        synchronized (CAPTURE_LOCK) {
            if (sInstance == this) {
                sInstance = null;
            }
            sCaptureListener = null;
            sSwallowUntilUp = -1;
        }
        if (mPrefs != null) {
            mPrefs.unregisterOnSharedPreferenceChangeListener(mPrefsListener);
            mPrefs = null;
        }
        super.onDestroy();
    }

    private void reloadMappings() {
        List<Mapping> list = MappingStore.loadAll(this);
        Map<Integer, Mapping> map = new HashMap<>();
        for (Mapping mapping : list) {
            map.put(mapping.keyCode, mapping);
        }
        mMappings = map;
    }

    @Override
    public boolean onKeyEvent(KeyEvent event) {
        final int code = event.getKeyCode();
        final int action = event.getAction();

        CaptureListener toNotify = null;
        synchronized (CAPTURE_LOCK) {
            if (sCaptureListener != null) {
                if (KeyLabels.isProtected(code)) {
                    return false;
                }
                if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    toNotify = sCaptureListener;
                    sCaptureListener = null;
                    sSwallowUntilUp = code;
                }
                if (toNotify == null) {
                    // Swallow every event while we're waiting, and the tail of a captured press.
                    return true;
                }
            } else if (code == sSwallowUntilUp) {
                if (action == KeyEvent.ACTION_UP) {
                    sSwallowUntilUp = -1;
                }
                return true;
            }
        }

        if (toNotify != null) {
            toNotify.onKeyCaptured(code);
            return true;
        }

        Mapping mapping = mMappings.get(code);
        if (mapping == null) {
            return false;
        }
        if (!isInstalled(mapping.packageName)) {
            // Target app is gone: let the button fall back to its original action.
            return false;
        }
        if (action == KeyEvent.ACTION_UP) {
            launch(mapping);
        }
        return true;
    }

    private boolean isInstalled(String packageName) {
        try {
            getPackageManager().getApplicationInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void launch(Mapping mapping) {
        PackageManager pm = getPackageManager();
        ComponentName component = ComponentName.unflattenFromString(mapping.component);
        if (component != null) {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.setComponent(component);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            try {
                startActivity(intent);
                return;
            } catch (Exception ignored) {
            }
        }
        Intent fallback = pm.getLaunchIntentForPackage(mapping.packageName);
        if (fallback != null) {
            fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            try {
                startActivity(fallback);
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Only key events are used.
    }

    @Override
    public void onInterrupt() {
    }
}
