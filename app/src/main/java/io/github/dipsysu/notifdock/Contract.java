package io.github.dipsysu.notifdock;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** Names shared by the settings page and the code that runs inside SystemUI. */
final class Contract {
    static final String VERSION = "1.0.1";
    static final String TAG = "NotifDock";
    static final String PACKAGE = "io.github.dipsysu.notifdock";
    static final String SYSTEM_UI = "com.android.systemui";

    /** The settings page keeps the choice here. SystemUI keeps the copy it received under PACKAGE. */
    static final String PREFS = "dock";
    static final String KEY_ENABLED = "enabled";
    static final String KEY_TARGETS = "targets";

    /** Ordered broadcast from the settings page. The result carries what SystemUI sees right now. */
    static final String ACTION_SYNC = PACKAGE + ".SYNC";
    static final String PERMISSION = PACKAGE + ".permission.CONTROL";
    static final String REPLY_VERSION = "version";
    static final String REPLY_KEYS = "keys";
    static final String REPLY_LABELS = "labels";

    /** Targets that are not packages: several system senders share one package. */
    static final String USB = "android:usb";
    static final String LSPOSED = "android:lsposed";

    static final Set<String> DEFAULT_TARGETS =
            Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(USB, LSPOSED)));

    /** Label for a target that is not a package, or null. */
    static String specialLabel(String target) {
        if (USB.equals(target)) return "USB 连接与调试";
        if (LSPOSED.equals(target)) return "LSPosed 状态";
        return null;
    }

    private Contract() { }
}
