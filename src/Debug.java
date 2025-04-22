

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class Debug {
    private static boolean enabled = false;          // ← your toggle
    private static int globalCount = 0;
    private static final Map<String,Integer> perCallerCount = new ConcurrentHashMap<>();

    /** Turn debug printing on or off at runtime. */
    public static void setEnabled(boolean on) {
        enabled = on;
    }

    public static void debug() {
        if (!enabled) return;                        // ← bail out immediately

        globalCount++;
        StackTraceElement[] stack = Thread.currentThread().getStackTrace();
        String caller = (stack.length>2)
            ? stack[2].getClassName() + "." + stack[2].getMethodName() + "()"
            : "unknown";

        int countForThisCaller = perCallerCount.merge(caller, 1, Integer::sum);
        System.out.println("Debug: "+ caller +" "+ countForThisCaller);
    }
}
