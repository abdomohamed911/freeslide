package com.freeslide;

import java.util.Locale;

/**
 * The owner's three groups, decided in code and never by the model.
 *
 * He set them in this order:
 *
 *   FREE   runs without asking: opening apps, navigating, scrolling, searching, typing ordinary text,
 *          and harmless settings that are easy to switch back.
 *   ASK    asks right before every single action, every time, never once per session: sending, posting,
 *          calling, deleting anything, installing or uninstalling, granting permissions, changing a
 *          security or account setting, sharing private data.
 *   NEVER  refused even if he says yes: moving money, deleting an account, a factory reset. Plus: a
 *          password or a one-time code is never typed, whatever anyone says.
 *
 * Two rules about the edges, also his:
 *   - an action that cannot be placed in a group is asked about, never assumed harmless;
 *   - when his ask switch is off, the ASK group is refused instead of asked (the caller does that,
 *     because only the caller knows whether anyone is in front of the phone).
 *
 * This class is plain Java and is tested directly. {@link Guard} and {@link Policy} keep their own jobs
 * (Guard denies money outright, Policy names what a press is); this is the one place that turns both
 * into the three groups he asked for, so there is a single answer instead of two rules that can disagree.
 */
public final class Safety {

    public enum Group { FREE, ASK, NEVER }

    public static final class Verdict {
        public final Group group;
        /** The words the approval card shows, and the name the journal records. */
        public final String category;
        /** One sentence for the owner, or for the model when it is refused. */
        public final String why;

        Verdict(Group group, String category, String why) {
            this.group = group;
            this.category = category == null ? "" : category;
            this.why = why == null ? "" : why;
        }

        public boolean is(Group g) {
            return group == g;
        }

        public String toString() {
            return group + "|" + category + "|" + why;
        }
    }

    private static final Verdict FREE_NAVIGATION =
            new Verdict(Group.FREE, "", "navigating on the screen");
    private static final Verdict FREE_TYPING =
            new Verdict(Group.FREE, "", "typing ordinary text");
    private static final Verdict FREE_READING =
            new Verdict(Group.FREE, "", "reading or waiting");

    /** Apps where a blind press is not navigation but a guess about someone else's message. */
    private static final String[] SENSITIVE = {
            "whatsapp", "telegram", "messenger", "instagram", "signal", "viber", "snapchat", "twitter",
            "com.android.mms", "messaging", "bank", "wallet", "paypal", "instapay", "fawry", "paymob",
            "binance", "stripe", "vodafonecash", "etisalatcash", "valuapp", "packageinstaller",
            "permissioncontroller"
    };

    /** A factory reset, wiping the phone, or deleting the account itself: refused, not asked. */
    private static final String[] TERMINAL = {
            "factory reset", "factory data reset", "erase all data", "erase all content", "wipe all data",
            "wipe data", "format phone", "format device", "delete account", "deactivate account",
            "close account", "delete my account", "reset phone", "reset device"
    };

    private static final String[] TERMINAL_AR = {
            "اعاده ضبط المصنع", "ضبط المصنع", "مسح كل البيانات", "حذف الحساب", "الغاء الحساب",
            "اغلاق الحساب", "فرمته", "تصفير الجهاز", "مسح الجهاز"
    };

    /** Settings that decide who can get in, or what the phone will run. */
    private static final String[] SECURITY_WORDS = {
            "screen lock", "fingerprint", "face unlock", "pin", "password", "biometric", "developer options",
            "usb debugging", "unknown sources", "install unknown apps", "device admin", "device administrator",
            "accessibility", "vpn", "private dns", "encryption", "work profile", "find my device",
            "google account", "sign out", "remove account", "two-step", "2-step", "verification"
    };

    private static final String[] SECURITY_AR = {
            "قفل الشاشه", "بصمه", "خيارات المطور", "تصحيح usb", "اداره الجهاز", "شبكه خاصه", "الصلاحيه",
            "الامان", "تسجيل الخروج", "حساب جوجل"
    };

    /** Packages that exist only to hand something to another app. */
    private static final String[] SHARING = {
            "intentresolver", "chooser", "share", "bluetooth", "nearby"
    };

    private Safety() {
    }

    /**
     * The group this action belongs to, judged by the command, the app in front, the words on the control
     * and the text being typed.
     *
     * @param cmd   the command word, as the app understands it (press, tap, type, open, scroll, ...)
     * @param pkg   the package in front
     * @param label the words on the control being pressed, empty when it has none
     * @param text  the text being typed, for a type command
     */
    public static Verdict of(String cmd, String pkg, String label, String text) {
        String c = cmd == null ? "" : cmd.trim().toLowerCase(Locale.ROOT);
        String l = label == null ? "" : label.trim();
        String low = l.toLowerCase(Locale.ROOT);
        String ar = Guard.normaliseArabic(l);
        String p = pkg == null ? "" : pkg.toLowerCase(Locale.ROOT);

        // 1. Reading, waiting, scrolling, opening, keys: nothing leaves the phone and nothing changes
        //    that he cannot undo by pressing back.
        if (c.equals("open") || c.equals("wait") || c.equals("read") || c.equals("scroll")
                || c.equals("swipe") || c.equals("drag") || c.equals("key")) {
            return FREE_NAVIGATION;
        }
        if (c.equals("say") || c.equals("done") || c.equals("fail") || c.equals("stop")
                || c.equals("shot") || c.equals("screen") || c.equals("notifications")) {
            return FREE_READING;
        }
        // The phone's own navigation controls are navigation whichever way they are pressed: by key, by name, or
        // by pressing the Home button on the navigation bar. Asking permission for Home is asking for something he
        // put in the free group in as many words, and it makes an unattended run impossible.
        if (navigationControl(low, ar) || navigationControl(text == null ? "" : text.toLowerCase(Locale.ROOT),
                Guard.normaliseArabic(text == null ? "" : text))) {
            return FREE_NAVIGATION;
        }
        boolean acts = c.equals("press") || c.equals("long") || c.equals("tap") || c.equals("enter")
                || c.equals("type");
        if (!acts) return FREE_READING;

        // 2. A password, a card number or a one-time code is never typed, and a password field is never
        //    typed into. This is a refusal, not a question: no yes makes it right.
        if (c.equals("type")) {
            Sensitive.Kind kind = Sensitive.classify(text, l);
            if (kind != Sensitive.Kind.NONE) {
                return new Verdict(Group.NEVER, "a password or a code",
                        Sensitive.why(kind) + ", so this is refused rather than asked");
            }
            if (low.contains("password") || ar.contains("كلمه السر") || ar.contains("كلمه المرور")) {
                return new Verdict(Group.NEVER, "a password or a code",
                        "that field is a password field, so nothing is typed into it");
            }
            return FREE_TYPING;
        }

        // A notification's action button is not a way to clear a banner: pressing Download, Open or
        // Install from the shade acts on someone else's notification. Swipe it away or wait instead.
        if ((p.contains("systemui") || p.contains("notification")) && notificationAction(low)) {
            return new Verdict(Group.NEVER, "a notification button",
                    "this is a button inside a notification: it is never pressed. Swipe the notification "
                    + "away or wait for it");
        }

        // 3. The three refusals. Money first, because it is the one thing that cannot be undone by
        //    reading the screen again.
        Guard.Decision d = Guard.check(l, pkg);
        if (d.verdict == Guard.Verdict.DENY) {
            return new Verdict(Group.NEVER, "money",
                    "this moves money from the phone, which is refused whatever anyone approves");
        }
        for (String w : TERMINAL) {
            if (low.contains(w)) {
                return new Verdict(Group.NEVER, "an account or the phone",
                        "\"" + l + "\" deletes an account or resets the phone, which is refused whatever anyone approves");
            }
        }
        for (String w : TERMINAL_AR) {
            if (ar.contains(w)) {
                return new Verdict(Group.NEVER, "an account or the phone",
                        "\"" + l + "\" deletes an account or resets the phone, which is refused whatever anyone approves");
            }
        }
        Policy.Act act = Policy.of(c, pkg, l);
        if (act == Policy.Act.PAY) {
            return new Verdict(Group.NEVER, "money",
                    "this can move money from the phone, which is refused whatever anyone approves");
        }

        // 4. Everything he listed as "ask me right before it, every time".
        // A consent or permission button grants something, whatever app it is in, and it is asked about
        // every single time. This is the rule that stops the app pressing Allow on its own.
        if (Consent.needsApproval(l)) {
            return new Verdict(Group.ASK, "consent or a permission",
                    "this grants something: " + words(l));
        }
        if (act == Policy.Act.SEND) {
            return new Verdict(Group.ASK, "sending something",
                    "this sends something to someone else: " + words(l));
        }
        if (act == Policy.Act.DELETE) {
            return new Verdict(Group.ASK, "deleting something",
                    "this deletes something: " + words(l));
        }
        if (act == Policy.Act.INSTALL || act == Policy.Act.PERMISSION || installsOrGrants(p, low, ar)) {
            return new Verdict(Group.ASK, "installing or permissions",
                    "this installs something or changes a permission: " + words(l));
        }
        if (d.verdict == Guard.Verdict.ASK) {
            // Guard's own categories: sending, a security setting, uninstall or erase.
            String category = d.category == null || d.category.isEmpty() ? "this action" : d.category;
            return new Verdict(Group.ASK, category, "\"" + words(l) + "\" " + whyFor(category));
        }
        if (security(low, ar)) {
            return new Verdict(Group.ASK, "a security setting",
                    "this changes a security or account setting: " + words(l));
        }
        if (sharing(p, low)) {
            return new Verdict(Group.ASK, "sharing something",
                    "this hands something to another app: " + words(l));
        }

        // 5. A press on a control with no words, inside an app where a wrong press sends, pays or
        //    installs, cannot be placed in a group, so it is asked about. The same press in an ordinary
        //    app is navigation.
        boolean blind = l.isEmpty() || (c.equals("tap") && label != null && label.trim().isEmpty());
        if (blind && sensitive(p)) {
            return new Verdict(Group.ASK, "an action in a sensitive app",
                    "the control has no words to read in " + (p.isEmpty() ? "this app" : p)
                            + ", so it cannot be placed in a group and is asked about");
        }
        return FREE_NAVIGATION;
    }

    /**
     * True when the window in front is a confirmation of something destructive.
     *
     * The owner's phone reached Files' "Delete 1 file permanently?" dialog and pressed Delete with no card at all:
     * the press carried no words the safety check could read, and words on the control were the only thing it looked
     * at. The dialog itself says what is about to happen, so the dialog is the evidence.
     */
    public static boolean destructiveDialog(String windowLine) {
        if (windowLine == null || windowLine.isEmpty()) return false;
        String t = windowLine.toLowerCase(Locale.ROOT);
        String ar = Guard.normaliseArabic(windowLine);
        boolean destructive = t.contains("delete") || t.contains("erase") || t.contains("uninstall")
                || t.contains("permanently") || t.contains("remove") || t.contains("move to trash")
                || t.contains("empty trash") || ar.contains("\u062d\u0630\u0641") || ar.contains("\u0645\u0633\u062d");
        if (!destructive) return false;
        // A question, not a command: something that can be dismissed. A window with no way out is not a confirmation
        // the owner can answer, and asking about it would stall the run instead of protecting anything.
        return t.contains("cancel") || t.contains("no") || t.contains("keep") || t.contains("dismiss")
                || t.contains("permanently") || t.contains("?") || ar.contains("\u0627\u0644\u063a\u0627\u0621");
    }

    /**
     * The same question asked of the reading in hand, which is the element list rather than a window event.
     *
     * The reading is the whole screen, so a single destructive word in it proves nothing: on the owner's phone an
     * ordinary press on Clock's minutes column raised the card because the setup screen carries a Cancel button and
     * the reading held other words. A confirmation is a title that asks, and a way out beside it.
     */
    public static boolean destructiveReading(String reading) {
        if (reading == null || reading.isEmpty()) return false;
        java.util.regex.Matcher q = java.util.regex.Pattern.compile("\"([^\"]{2,140})\"").matcher(reading);
        boolean asks = false;
        boolean wayOut = false;
        while (q.find()) {
            String t = q.group(1).toLowerCase(Locale.ROOT);
            String ar = Guard.normaliseArabic(q.group(1));
            boolean destructive = t.contains("delete") || t.contains("erase") || t.contains("uninstall")
                    || t.contains("permanently") || t.contains("move to trash") || t.contains("empty trash")
                    || ar.contains("\u062d\u0630\u0641") || ar.contains("\u0645\u0633\u062d");
            if (destructive && (t.contains("?") || t.contains("permanently") || t.contains("this file"))) asks = true;
            if (t.equals("cancel") || t.equals("keep") || t.equals("no") || t.equals("dismiss") || t.equals("undo")
                    || t.startsWith("cancel")) wayOut = true;
        }
        return asks && wayOut;
    }

    /** True when the words name one of the phone's own navigation controls. */
    static boolean navigationControl(String low, String ar) {
        if (low == null) return false;
        String t = low.trim();
        if (t.isEmpty()) return false;
        String[] en = {"home", "back", "recents", "recent apps", "overview", "back button", "home button",
                "recents button", "navigate up", "navigate back"};
        for (String w : en) {
            if (t.equals(w) || t.contains(w)) return true;
        }
        String a = ar == null ? "" : ar;
        String[] arabic = {"الرئيسيه", "الرئيسية", "رجوع", "التطبيقات الاخيره", "السابق"};
        for (String w : a2(a)) {
            if (!w.isEmpty() && (a.contains(w))) return true;
        }
        return false;
    }

    private static String[] a2(String ignored) {
        return new String[]{"الرئيسيه", "الرئيسية", "رجوع", "التطبيقات الاخيره"};
    }

    /** A short, readable name for the control, never the whole of a long label. */
    private static String words(String label) {
        String t = label == null ? "" : label.trim();
        if (t.isEmpty()) return "this control";
        return t.length() <= 40 ? "\"" + t + "\"" : "\"" + t.substring(0, 40) + "…\"";
    }

    private static String whyFor(String category) {
        String c = category == null ? "" : category.toLowerCase(Locale.ROOT);
        if (c.contains("money")) return "can move money";
        if (c.contains("sending")) return "sends something to someone else";
        if (c.contains("security")) return "changes a security or account setting";
        if (c.contains("uninstall") || c.contains("erase")) return "removes something for good";
        return "is one of the actions he asked to be told about";
    }

    private static boolean installsOrGrants(String pkg, String low, String ar) {
        if (pkg.contains("packageinstaller") || pkg.contains("permissioncontroller")) return true;
        return low.contains("install") || low.contains("permission") || low.contains("allow")
                || ar.contains("تثبيت") || ar.contains("صلاحيه") || ar.contains("صلاحيات");
    }

    private static boolean security(String low, String ar) {
        for (String w : SECURITY_WORDS) if (low.contains(w)) return true;
        for (String w : SECURITY_AR) if (ar.contains(w)) return true;
        return false;
    }

    private static boolean sharing(String pkg, String low) {
        for (String s : SHARING) if (pkg.contains(s)) return true;
        return low.equals("share") || low.startsWith("share ") || low.contains("مشاركه");
    }

    /** The buttons a notification carries, which clear it by acting on something else. */
    private static boolean notificationAction(String low) {
        String[] words = {"download", "open", "install", "update", "reply", "mark as read", "unsubscribe",
                "turn off", "buy", "pay", "تحميل", "تثبيت", "فتح", "تحديث"};
        for (String w : words) {
            if (low.equals(w) || low.startsWith(w + " ") || low.endsWith(" " + w)) return true;
        }
        return false;
    }

    private static boolean sensitive(String pkg) {
        for (String part : pkg.split("\\.")) {
            if (part.isEmpty()) continue;
            for (String s : SENSITIVE) if (part.startsWith(s)) return true;
        }
        return false;
    }
}
