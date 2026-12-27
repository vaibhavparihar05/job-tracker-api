package com.vaibhav.jobtracker.application;

import java.util.ArrayList;
import java.util.List;

/**
 * Minimal RFC 4180 CSV reader/writer — enough for application export/import
 * without a new dependency. Handles quoted fields, doubled quotes, embedded
 * commas/newlines, CRLF and a UTF-8 BOM.
 */
final class CsvSupport {

    private CsvSupport() {
    }

    static String escape(String value) {
        if (value == null) {
            return "";
        }
        String cell = value;
        // Spreadsheet formula-injection guard: a cell starting with one of
        // these would execute as a formula when opened in Excel/Sheets.
        // Prefixing with an apostrophe keeps it text; import strips it back.
        if (!cell.isEmpty() && "=+-@\t\r".indexOf(cell.charAt(0)) >= 0) {
            cell = "'" + cell;
        }
        if (cell.contains(",") || cell.contains("\"")
                || cell.contains("\n") || cell.contains("\r")) {
            return "\"" + cell.replace("\"", "\"\"") + "\"";
        }
        return cell;
    }

    static String unescapeGuard(String value) {
        if (value != null && value.length() > 1 && value.charAt(0) == '\''
                && "=+-@\t\r".indexOf(value.charAt(1)) >= 0) {
            return value.substring(1);
        }
        return value;
    }

    /** Parses CSV text into rows of fields. Blank lines are skipped. */
    static List<List<String>> parse(String text) {
        String input = text.startsWith("\uFEFF") ? text.substring(1) : text;
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        boolean rowHasContent = false;
        int i = 0;
        while (i < input.length()) {
            char c = input.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < input.length() && input.charAt(i + 1) == '"') {
                        field.append('"');
                        i += 2;
                    } else {
                        inQuotes = false;
                        i++;
                    }
                } else {
                    field.append(c);
                    i++;
                }
            } else if (c == '"' && field.length() == 0) {
                inQuotes = true;
                rowHasContent = true;
                i++;
            } else if (c == ',') {
                row.add(field.toString());
                field.setLength(0);
                rowHasContent = true;
                i++;
            } else if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < input.length() && input.charAt(i + 1) == '\n') {
                    i++;
                }
                row.add(field.toString());
                field.setLength(0);
                if (rowHasContent || row.stream().anyMatch(f -> !f.isBlank())) {
                    rows.add(row);
                }
                row = new ArrayList<>();
                rowHasContent = false;
                i++;
            } else {
                field.append(c);
                if (!Character.isWhitespace(c)) {
                    rowHasContent = true;
                }
                i++;
            }
        }
        if (inQuotes) {
            throw new IllegalArgumentException("CSV file has an unterminated quoted field");
        }
        if (rowHasContent || field.length() > 0 || !row.isEmpty()) {
            row.add(field.toString());
            if (row.stream().anyMatch(f -> !f.isBlank())) {
                rows.add(row);
            }
        }
        return rows;
    }
}
