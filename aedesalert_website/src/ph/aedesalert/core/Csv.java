package ph.aedesalert.core;

import java.util.ArrayList;
import java.util.List;

/** Minimal CSV reader/writer (quoted fields, CRLF or LF line ends). */
public final class Csv {
    private Csv() {}

    /** Parses CSV text into rows of cells. Fully blank lines are skipped. */
    public static List<String[]> parse(String text) {
        List<String[]> rows = new ArrayList<>();
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        if (text.startsWith("﻿")) text = text.substring(1);      // Excel adds a BOM
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') { cell.append('"'); i++; }
                else if (c == '"') quoted = false;
                else cell.append(c);
            } else if (c == '"') quoted = true;
            else if (c == ',') { cells.add(cell.toString().trim()); cell.setLength(0); }
            else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                endRow(rows, cells, cell);
            } else cell.append(c);
        }
        endRow(rows, cells, cell);
        return rows;
    }

    private static void endRow(List<String[]> rows, List<String> cells, StringBuilder cell) {
        cells.add(cell.toString().trim());
        cell.setLength(0);
        if (!(cells.size() == 1 && cells.get(0).isEmpty())) rows.add(cells.toArray(new String[0]));
        cells.clear();
    }

    /** Formats one CSV line. Text that could be run as a spreadsheet formula is neutralised. */
    public static String line(Object... values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) sb.append(',');
            String s = values[i] == null ? "" : values[i].toString();
            if (values[i] instanceof String && !s.isEmpty() && "=+-@".indexOf(s.charAt(0)) >= 0) s = "'" + s;
            if (s.contains(",") || s.contains("\"") || s.contains("\n")) s = '"' + s.replace("\"", "\"\"") + '"';
            sb.append(s);
        }
        return sb.toString();
    }
}
