package com.newgen.los.util;

import com.newgen.los.model.ReportData;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ReportPresenter {
    private ReportPresenter() {
    }

    public static void print(String title, ReportData data) {
        System.out.println();
        System.out.println(title);
        if (data.rows().isEmpty()) {
            System.out.println("No rows found.");
            return;
        }
        List<List<String>> rows = new ArrayList<>();
        rows.add(data.headers());
        for (List<String> sourceRow : data.rows()) {
            List<String> row = new ArrayList<>();
            for (int i = 0; i < sourceRow.size(); i++) {
                row.add(displayValue(data.headers().get(i), sourceRow.get(i)));
            }
            rows.add(row);
        }
        int[] widths = new int[data.headers().size()];
        for (List<String> row : rows) {
            for (int i = 0; i < widths.length; i++) {
                widths[i] = Math.max(widths[i], row.get(i).length());
            }
        }
        printSeparator(widths);
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            List<String> row = rows.get(rowIndex);
            for (int i = 0; i < widths.length; i++) {
                System.out.print("| " + pad(row.get(i), widths[i]) + " ");
            }
            System.out.println("|");
            if (rowIndex == 0) {
                printSeparator(widths);
            }
        }
        printSeparator(widths);
    }

    private static String displayValue(String header, String value) {
        String normalized = header.toLowerCase(Locale.ROOT);
        if (value != null && !value.isBlank()
                && (normalized.contains("amount") || normalized.contains("emi"))) {
            try {
                return "INR " + MoneyFormatter.format(new BigDecimal(value));
            } catch (NumberFormatException ignored) {
                return value;
            }
        }
        return value == null ? "" : value;
    }

    private static void printSeparator(int[] widths) {
        for (int width : widths) {
            System.out.print("+" + "-".repeat(width + 2));
        }
        System.out.println("+");
    }

    private static String pad(String value, int width) {
        return value + " ".repeat(Math.max(0, width - value.length()));
    }
}
