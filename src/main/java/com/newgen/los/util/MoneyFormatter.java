package com.newgen.los.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

public final class MoneyFormatter {
    private MoneyFormatter() {
    }

    public static String format(BigDecimal amount) {
        if (amount == null) {
            return "";
        }
        BigDecimal rounded = amount.setScale(2, RoundingMode.HALF_UP);
        String plain = rounded.abs().toPlainString();
        int decimalPoint = plain.indexOf('.');
        String integer = decimalPoint < 0 ? plain : plain.substring(0, decimalPoint);
        String fraction = decimalPoint < 0 ? "00" : plain.substring(decimalPoint + 1);
        StringBuilder groupedReverse = new StringBuilder(integer.length() + integer.length() / 2);
        String reversed = new StringBuilder(integer).reverse().toString();
        for (int i = 0; i < reversed.length(); i++) {
            if (i == 3 || (i > 3 && (i - 3) % 2 == 0)) {
                groupedReverse.append(',');
            }
            groupedReverse.append(reversed.charAt(i));
        }
        String sign = rounded.signum() < 0 ? "-" : "";
        return sign + groupedReverse.reverse() + "." + fraction;
    }
}
