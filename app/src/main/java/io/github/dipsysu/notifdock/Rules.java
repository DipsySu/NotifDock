package io.github.dipsysu.notifdock;

/** Decides which target a notification belongs to. Plain values only, so it runs in a desktop JVM test. */
final class Rules {
    // Values of the Notification.FLAG_* constants, two of which are hidden.
    static final int ONGOING = 0x2, NO_CLEAR = 0x20, FOREGROUND_SERVICE = 0x40;
    static final int GROUP_SUMMARY = 0x200, AUTOGROUP_SUMMARY = 0x400;

    /** ColorOS posts its USB notifications from SystemUI itself, on an unrelated channel. */
    static final int COLOROS_USB_DEBUGGING = 10004, COLOROS_USB_MODE = 10005;

    /**
     * @param groupHasChildren whether another posted notification is a child in the same group
     * @param keep media, calls and full-screen alerts, which must never be tucked away
     * @return the target key, or null when the notification has to stay in the list
     */
    static String target(String pkg, int id, String channel, int flags, boolean groupHasChildren, boolean keep) {
        if (keep || (flags & (ONGOING | NO_CLEAR | FOREGROUND_SERVICE)) == 0) return null;
        // SystemUI drops a summary by itself once all of its children are filtered out. Hiding the
        // summary while a normal child is still listed would break that child's group instead.
        if ((flags & AUTOGROUP_SUMMARY) != 0) return null;
        if ((flags & GROUP_SUMMARY) != 0 && groupHasChildren) return null;
        if (Contract.SYSTEM_UI.equals(pkg)) {
            return id == COLOROS_USB_DEBUGGING || id == COLOROS_USB_MODE ? Contract.USB : null;
        }
        if ("android".equals(pkg)) {
            if (channel == null) return null;
            if (channel.equals("USB") || channel.startsWith("DEVELOPER")) return Contract.USB;
            return channel.equals("lsposed_status") ? Contract.LSPOSED : null;
        }
        return pkg;
    }

    /** Icon size, spacing and rows that fit the given width, or null when there is no room. All in pixels. */
    static int[] grid(int count, int width, int height, float density) {
        int gap = Math.round(7 * density);
        int large = Math.min(Math.round(26 * density), height), small = Math.round(20 * density);
        for (int size = large; size >= small; size -= 2) {
            if (count * size + (count - 1) * gap <= width) return new int[]{size, gap, count};
        }
        // Two rows. Anything beyond them is cut, and its notifications stay in the list.
        int size = Math.min(small, (height - Math.round(4 * density)) / 2);
        int columns = (width + gap) / (size + gap);
        if (size < 14 * density || columns < 1) return null;
        return new int[]{size, gap, columns};
    }

    private Rules() { }
}
