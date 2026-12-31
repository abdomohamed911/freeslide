import com.freeslide.Keypad;
import java.util.Arrays;
import java.util.List;

/**
 * The 16 minute run sat on Clock's timer screen for seventy seconds with "Timer for 0 seconds" on it and no timer
 * started: nothing written into that field landed, because the keypad is buttons, not a text field. A number the
 * owner names has to be pressed as keys.
 */
public class KeypadTest {

    static int checks = 0;

    static void ok(boolean cond, String what) {
        checks++;
        if (!cond) throw new AssertionError(what);
    }

    public static void main(String[] a) {
        List<String> keypad = Arrays.asList(
                "#4 [TextView] \"Timer for 0 seconds\"",
                "#7 [Button] \"7\" clickable",
                "#8 [Button] \"0\" clickable",
                "#9 [Button] \"1\" clickable",
                "#10 [Button] \"1m\" clickable",
                "#11 [Button] \"Start\" clickable");

        ok(Keypad.digitsOf("700") .equals("700"), "the digits of a plain number");
        ok(Keypad.digitsOf("7 minutes").equals("7"), "the digits of a phrase");
        ok(Keypad.digitsOf("no digits here").isEmpty(), "no digits is empty");

        ok(Keypad.keyFor('7', keypad) == 7, "the 7 key is the row that says 7, not the 1m preset");
        ok(Keypad.keyFor('0', keypad) == 8, "the 0 key");
        ok(Keypad.keyFor('5', keypad) == 0, "a digit the screen does not have is 0");

        int[] keys = Keypad.keysFor("700", keypad);
        ok(keys != null && keys.length == 3 && keys[0] == 7 && keys[1] == 8 && keys[2] == 8,
                "700 is three presses in order");
        ok(Keypad.keysFor("7 5", keypad) == null, "and a number with a key the screen does not have is refused");

        ok(Keypad.numberAt("#12 [Button] \"5m\"") == 12, "the element number is read from the row");
        ok(Keypad.numberAt("[Button] \"5m\"") == 0, "a row without a number is 0");

        System.out.println("KeypadTest ok: " + checks + " checks");
    }
}
