import com.freeslide.Order;

import java.util.ArrayList;
import java.util.List;

/** The order a person reads the screen in, in English and in Arabic. */
public class OrderTest {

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

    private static Order.Box b(int l, int t, int r, int bo, String text) {
        return new Order.Box(l, t, r, bo, text);
    }

    public static void main(String[] args) {
        System.out.println("-- OrderTest");

        check("Arabic is right to left", Order.rightToLeft("ارسال"));
        check("English is left to right", !Order.rightToLeft("Send"));
        check("numbers alone are not Arabic", !Order.rightToLeft("1234"));

        // Two rows of English buttons: the top row first, left to right.
        List<Order.Box> page = new ArrayList<>();
        page.add(b(0, 200, 100, 240, "Cancel"));
        page.add(b(110, 200, 210, 240, "Send"));
        page.add(b(0, 100, 100, 140, "Name"));
        page.add(b(110, 100, 210, 140, "Age"));
        List<Order.Box> read = Order.reading(page);
        check("the top row comes first", read.get(0).text.equals("Name"));
        check("then the rest of that row", read.get(1).text.equals("Age"));
        check("then the row below", read.get(2).text.equals("Cancel"));
        check("left to right for English", read.get(3).text.equals("Send"));

        // The same page in Arabic: the top row runs right to left.
        List<Order.Box> arabic = new ArrayList<>();
        arabic.add(b(0, 200, 100, 240, "الغاء"));
        arabic.add(b(110, 200, 210, 240, "ارسال"));
        arabic.add(b(0, 100, 100, 140, "الاسم"));
        arabic.add(b(110, 100, 210, 140, "العمر"));
        List<Order.Box> ar = Order.reading(arabic);
        check("the right hand element of the top row comes first", ar.get(0).text.equals("العمر"));
        check("then the left hand one", ar.get(1).text.equals("الاسم"));
        check("then the lower row, right to left", ar.get(2).text.equals("ارسال"));
        check("and the last", ar.get(3).text.equals("الغاء"));

        check("an empty screen is an empty order", Order.reading(new ArrayList<>()).isEmpty());
        check("one element is itself", Order.reading(List.of(b(0, 0, 10, 10, "x"))).size() == 1);

        // A tall element next to two short ones must not swallow the second short one's row.
        List<Order.Box> mixed = new ArrayList<>();
        mixed.add(b(0, 0, 50, 100, "tall"));
        mixed.add(b(60, 0, 110, 20, "top"));
        mixed.add(b(60, 60, 110, 80, "low"));
        List<Order.Box> m = Order.reading(mixed);
        check("rows are decided by the elements that share a middle", m.size() == 3);

        System.out.println();
        if (failed > 0) {
            System.out.println("OrderTest: " + passed + " passed, " + failed + " failed");
            System.exit(1);
        }
        System.out.println("OrderTest: " + passed + " passed, 0 failed");
    }
}
