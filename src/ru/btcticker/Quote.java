package ru.btcticker;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

final class Quote {
    final BigDecimal amount;
    final String source;
    Quote(BigDecimal amount, String source) {
        if (amount.signum() <= 0 || amount.compareTo(BigDecimal.valueOf(1_000_000_000L)) >= 0) {
            throw new IllegalArgumentException("Invalid BTC quote");
        }
        this.amount = amount;
        this.source = source;
    }
    static String compact(BigDecimal amount) {
        long usd = amount.setScale(0, RoundingMode.HALF_UP).longValueExact();
        if (usd < 1000) return Long.toString(usd);
        long thousands = amount.divide(BigDecimal.valueOf(1000), 0, RoundingMode.HALF_UP).longValueExact();
        if (thousands < 1000) return thousands + "k";
        return amount.divide(BigDecimal.valueOf(1_000_000), 1, RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString() + "M";
    }
    static String full(BigDecimal amount) {
        return NumberFormat.getCurrencyInstance(Locale.US).format(amount);
    }
}
