package com.moneynotify;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Converte textos como "10k", "1.5m", "2,5 mi", "1.000" em número. */
public final class MoneyParser {
    private static final Pattern P = Pattern.compile("^([\\d.,]+)(mil|mi|bi|k|m|b|t)?$");

    public static double parse(String raw) {
        if (raw == null) return Double.NaN;
        String s = raw.trim().toLowerCase(Locale.ROOT).replace(" ", "");
        Matcher m = P.matcher(s);
        if (!m.matches()) return Double.NaN;

        String num = m.group(1);
        String suf = m.group(2);

        // remove separador sobrando no final ("100.")
        while (!num.isEmpty() && (num.endsWith(".") || num.endsWith(","))) {
            num = num.substring(0, num.length() - 1);
        }
        if (num.isEmpty()) return Double.NaN;

        int last = Math.max(num.lastIndexOf('.'), num.lastIndexOf(','));
        String normalized;
        if (last < 0) {
            normalized = num;
        } else {
            int after = num.length() - last - 1;
            if (after == 3 && suf == null) {
                // 1.000 / 1,000 / 1.000.000  -> milhar
                normalized = num.replace(".", "").replace(",", "");
            } else {
                String intPart = num.substring(0, last).replace(".", "").replace(",", "");
                normalized = intPart + "." + num.substring(last + 1);
            }
        }

        double v;
        try { v = Double.parseDouble(normalized); } catch (NumberFormatException e) { return Double.NaN; }

        if (suf != null) {
            v *= switch (suf) {
                case "k", "mil" -> 1e3;
                case "m", "mi" -> 1e6;
                case "b", "bi" -> 1e9;
                case "t" -> 1e12;
                default -> 1;
            };
        }
        return v;
    }

    /** 1500000 -> "1.5M" */
    public static String format(double v) {
        String[] suf = {"", "K", "M", "B", "T"};
        int i = 0;
        double x = v;
        while (x >= 1000 && i < 4) { x /= 1000; i++; }
        String t;
        if (i == 0) {
            t = (x == Math.floor(x)) ? String.format(Locale.ROOT, "%.0f", x) : String.format(Locale.ROOT, "%.2f", x);
        } else {
            t = String.format(Locale.ROOT, "%.2f", x);
            if (t.contains(".")) t = t.replaceAll("0+$", "").replaceAll("\\.$", "");
        }
        return t + suf[i];
    }

    private MoneyParser() {}
}
