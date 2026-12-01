package test.cache;

public class CacheAttributes {
    public static int calls;
    public static boolean count = true;

    public static int evaluate(CPElement element) {
        if (count) calls++;
        return 1;
    }

    public static int nested(CPCached element) {
        calls++;
        return element.a0() + element.a31() + element.a32() + element.a63() + element.a64();
    }

    public static int cycleA(CPCached element) { return element.cycleB(); }
    public static int cycleB(CPCached element) { return element.cycleA(); }
    public static boolean circularInitial() { return false; }
    public static boolean circularTwice(CPCached element) {
        calls++;
        return element.circularTwice() | element.circularTwice();
    }
    public static Object object(CPCached element) { calls++; return new Object(); }
    public static int retry(CPNode node) {
        if (node.getNumber() == 0) throw new IllegalStateException("missing input");
        return node.getNumber();
    }
    public static int zero() { return 0; }
    public static int circularA(CPNode node) {
        if (node.getNumber() == 0) throw new IllegalStateException("missing input");
        return Math.max(node.circularInput(), node.getNumber());
    }
    public static int circularB(CPNode node) { return node.circularA(); }
    public static int circularInput(CPNode node) { return node.circularInputValue(); }
    public static int circularInputValue(CPNode node) { return node.circularB(); }
    public static Object emptyToken() { return null; }
    public static Object circularToken(CPNode node) {
        Object value = node.object();
        if (value != node.object()) throw new AssertionError("ordinary cache returned different objects");
        return value;
    }
}
