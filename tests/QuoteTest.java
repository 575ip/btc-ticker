package ru.btcticker;
import java.math.BigDecimal;
public final class QuoteTest {
    private static void eq(String expected, String result) {
        if (!expected.equals(result)) throw new AssertionError(expected + " != " + result);
    }
    public static void main(String[] args) {
        eq("96k", Quote.compact(new BigDecimal("96325.38")));
        eq("97k", Quote.compact(new BigDecimal("96500")));
        eq("123k", Quote.compact(new BigDecimal("123456")));
        eq("1.2M", Quote.compact(new BigDecimal("1230000")));
        eq("999", Quote.compact(new BigDecimal("999.49")));
        eq("$96,325.38", Quote.full(new BigDecimal("96325.38")));
        Quote ok = new Quote(new BigDecimal("0.05"), "test");
        if (!ok.amount.toPlainString().equals("0.05")) throw new AssertionError();
        boolean bad = false;
        try { new Quote(BigDecimal.ZERO, "test"); } catch (IllegalArgumentException ex) { bad = true; }
        if (!bad) throw new AssertionError("zero accepted");
        System.out.println("Quote formatting and validation: OK");
    }
}
