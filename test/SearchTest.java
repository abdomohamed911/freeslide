import com.freeslide.Search;

import java.util.Arrays;
import java.util.List;

/** A search is finished when the results are on the screen, not when Enter was pressed. */
public class SearchTest {
    static int failed = 0;

    static void check(String what, boolean ok, String got) {
        if (!ok) {
            System.out.println("FAIL " + what + ": " + got);
            failed++;
        } else {
            System.out.println("ok " + what);
        }
    }

    public static void main(String[] a) {
        List<String> results = Arrays.asList(
                "#1 [EditText] \"barcelona last match\" @540,200 edit focused",
                "#2 [TextView] \"Barcelona 3-1 Atletico: last match report\" @540,500",
                "#3 [TextView] \"Barcelona last match highlights and goals\" @540,700");
        check("results on the screen confirm the search",
                Search.confirmed("barcelona last match", "com.android.chrome", "com.android.chrome", results), "not confirmed");

        List<String> typedOnly = Arrays.asList("#1 [EditText] \"barcelona last match\" @540,200 edit focused");
        check("the query in the field is not a result",
                !Search.confirmed("barcelona last match", "com.android.chrome", "com.android.chrome", typedOnly),
                "confirmed");

        List<String> loading = Arrays.asList(
                "#1 [EditText] \"barcelona last match\" @540,200 edit",
                "#2 [ProgressBar] @540,900");
        check("a page still loading is not done",
                !Search.confirmed("barcelona last match", "com.android.chrome", "com.android.chrome", loading),
                "confirmed");

        check("the wrong app in front is not done",
                !Search.confirmed("barcelona last match", "com.android.chrome", "com.freeslide", results),
                "confirmed");
        check("an empty screen is not done",
                !Search.confirmed("barcelona last match", "com.android.chrome", "com.android.chrome",
                        Arrays.asList()), "confirmed");
        check("one result is not enough",
                !Search.confirmed("barcelona last match", "com.android.chrome", "com.android.chrome",
                        results.subList(0, 2)), "confirmed");
        check("results that do not mention the query are not the query's results",
                !Search.confirmed("barcelona last match", "com.android.chrome", "com.android.chrome",
                        Arrays.asList("#2 [TextView] \"Real Madrid 2-0\" @1,2", "#3 [TextView] \"La Liga table\" @3,4")),
                "confirmed");
        check("no expected app means any app",
                Search.confirmed("barcelona last match", "", "com.example.news", results), "not confirmed");
        check("an empty query is never confirmed",
                !Search.confirmed("", "com.android.chrome", "com.android.chrome", results), "confirmed");
        check("the not-confirmed line says why", Search.notConfirmed("x y z").contains("could not confirm"),
                Search.notConfirmed("x y z"));

        if (failed > 0) {
            System.out.println(failed + " failed");
            System.exit(1);
        }
        System.out.println("all passed");
    }
}
