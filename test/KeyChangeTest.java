import com.freeslide.KeyChange;

/**
 * A saved key that did not change must not void the billing declaration or close a call, and a key
 * that did change must do both at once.
 */
public class KeyChangeTest {

    static int failed = 0;

    static void check(String what, boolean ok, String detail) {
        if (ok) {
            System.out.println("ok " + what + ": " + detail);
        } else {
            System.out.println("FAIL " + what + ": " + detail);
            failed++;
        }
    }

    public static void main(String[] a) {
        // 1. A different key voids the declaration and closes the session.
        {
            KeyChange.Plan p = KeyChange.plan("AIza-old", "AIza-new", true, true);
            check("a changed key is a change", p.changed, "changed");
            check("a changed key resets the declaration", p.resetTier, "reset");
            check("a changed key closes an open session", p.closeLive, "closed");
            check("the reason names the key", p.why.contains("key"), p.why);
        }

        // 2. The same key changes nothing, which is the case that used to reset the declaration.
        {
            KeyChange.Plan p = KeyChange.plan("AIza-same", "AIza-same", true, true);
            check("the same key is not a change", !p.changed, "unchanged");
            check("the same key does not reset the declaration", !p.resetTier, "kept");
            check("the same key does not close a session", !p.closeLive, "still open");
            check("the reason says so", p.why.contains("did not change"), p.why);
        }

        // 3. The same key with spaces around it is still the same key.
        {
            KeyChange.Plan p = KeyChange.plan(" AIza-same ", "AIza-same", true, false);
            check("whitespace is not a change", !p.changed, "unchanged");
            check("and the declaration stays", !p.resetTier, "kept");
        }

        // 4. A change with no declaration still closes an open session.
        {
            KeyChange.Plan p = KeyChange.plan("old", "new", false, true);
            check("a change closes the session even with nothing declared", p.closeLive, "closed");
            check("and there is nothing to reset", p.resetTier, "reset is harmless");
            check("the reason says the session was closed", p.why.contains("session"), p.why);
        }

        // 5. A first key being set is a change.
        {
            KeyChange.Plan p = KeyChange.plan("", "AIza-first", false, false);
            check("setting the first key is a change", p.changed, "changed");
            check("the reason says a key was set", p.why.contains("set"), p.why);
        }

        // 6. Removing the key is a change too.
        {
            KeyChange.Plan p = KeyChange.plan("AIza-old", "", true, true);
            check("clearing the key is a change", p.changed, "changed");
            check("and it closes the session", p.closeLive, "closed");
        }

        // 7. Two absent keys are the same absent key.
        {
            KeyChange.Plan p = KeyChange.plan(null, "", false, false);
            check("two absent keys are not a change", !p.changed, "unchanged");
        }

        // 8. The same rule for the provider and the endpoint.
        {
            check("the same provider is not a change",
                    !KeyChange.forSetting("gemini", "gemini", "provider").changed, "unchanged");
            check("a different provider is a change",
                    KeyChange.forSetting("gemini", "openrouter", "provider").changed, "changed");
            check("and it resets the declaration",
                    KeyChange.forSetting("gemini", "openrouter", "provider").resetTier, "reset");
            check("the same endpoint is not a change",
                    !KeyChange.forSetting("https://a", "https://a", "endpoint").changed, "unchanged");
            check("a different endpoint is a change",
                    KeyChange.forSetting("https://a", "https://b", "endpoint").changed, "changed");
            check("the reason names the endpoint",
                    KeyChange.forSetting("https://a", "https://b", "endpoint").why.contains("endpoint"),
                    KeyChange.forSetting("https://a", "https://b", "endpoint").why);
        }

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
