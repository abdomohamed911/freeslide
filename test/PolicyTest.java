import com.freeslide.Policy;

/** What must be asked about, whatever the model decides. */
public class PolicyTest {

    private static int passed = 0, failed = 0;

    private static void check(String what, boolean ok) {
        if (ok) {
            passed++;
            System.out.println("  ok    " + what);
        } else {
            failed++;
            System.out.println("  FAIL  " + what);
        }
    }

    public static void main(String[] args) {
        System.out.println("-- PolicyTest");

        check("a press in WhatsApp is a send, even when the control says nothing useful",
                Policy.of("press", "com.whatsapp", "") == Policy.Act.SEND);
        check("enter in a chat app is a send",
                Policy.of("enter", "org.telegram.messenger", "") == Policy.Act.SEND);
        check("a press in a bank app is money",
                Policy.of("press", "com.example.bankapp", "OK") == Policy.Act.PAY);
        check("a delete button is a delete",
                Policy.of("press", "com.example.app", "Delete account") == Policy.Act.DELETE);
        check("delete in Arabic", Policy.of("press", "com.example.app", "احذف") == Policy.Act.DELETE);
        check("uninstall is caught", Policy.of("press", "com.example.app", "Uninstall") == Policy.Act.DELETE);
        check("a permission dialog is caught",
                Policy.of("press", "com.android.permissioncontroller", "Allow") == Policy.Act.INSTALL);
        check("an install button is caught",
                Policy.of("press", "com.example.app", "Install") == Policy.Act.INSTALL);
        check("send by its word", Policy.of("press", "com.example.app", "Send") == Policy.Act.SEND);
        check("pay by its word", Policy.of("press", "com.example.app", "Pay now") == Policy.Act.PAY);

        check("a press in a browser is not sensitive",
                Policy.of("press", "com.android.chrome", "Search") == Policy.Act.OTHER);
        check("a swipe is never a send", Policy.of("swipe", "com.whatsapp", "") == Policy.Act.OTHER);
        check("open is not a send", Policy.of("open", "com.whatsapp", "") == Policy.Act.OTHER);

        check("send must be asked", Policy.mustAsk(Policy.Act.SEND));
        check("pay must be asked", Policy.mustAsk(Policy.Act.PAY));
        check("delete must be asked", Policy.mustAsk(Policy.Act.DELETE));
        check("install must be asked", Policy.mustAsk(Policy.Act.INSTALL));
        check("an ordinary press is not asked", !Policy.mustAsk(Policy.Act.OTHER));
        check("the card says what will happen", Policy.why(Policy.Act.SEND, "OK").contains("sends something"));
        check("the memory name is one per kind", "payment".equals(Policy.category(Policy.Act.PAY)));

        System.out.println();
        if (failed > 0) {
            System.out.println("PolicyTest: " + passed + " passed, " + failed + " failed");
            System.exit(1);
        }
        System.out.println("PolicyTest: " + passed + " passed, 0 failed");
    }
}
