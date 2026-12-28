package com.narayam.calendar;

import java.util.ArrayList;
import java.util.List;

/** RFC 4180 reading and writing. Accepts CRLF, LF or CR line ends and a leading BOM. */
final class CsvCodec {

    static final String BOM = "\uFEFF";

    private CsvCodec() {
    }

    /**
     * One list per record, blank lines included so that row numbers stay true.
     *
     * @throws IllegalArgumentException on broken quoting or more than {@code maxRecords}
     */
    static List<List<String>> parse(String text, int maxRecords) {
        List<List<String>> records = new ArrayList<>();
        List<String> record = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        boolean closed = false;
        int i = text.startsWith(BOM) ? 1 : 0;
        for (; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c != '"') {
                    field.append(c);
                } else if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else {
                    quoted = false;
                    closed = true;
                }
            } else if (c == ',') {
                record.add(field.toString());
                field.setLength(0);
                closed = false;
            } else if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                record.add(field.toString());
                field.setLength(0);
                closed = false;
                add(records, record, maxRecords);
                record = new ArrayList<>();
            } else if (closed || c == '"' && !field.isEmpty()) {
                throw new IllegalArgumentException("CSV_QUOTE");
            } else if (c == '"') {
                quoted = true;
            } else {
                field.append(c);
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("CSV_QUOTE");
        }
        if (!record.isEmpty() || !field.isEmpty() || closed) {
            record.add(field.toString());
            add(records, record, maxRecords);
        }
        return records;
    }

    private static void add(List<List<String>> records, List<String> record, int maxRecords) {
        if (records.size() >= maxRecords) {
            throw new IllegalArgumentException("CSV_TOO_LONG");
        }
        records.add(record);
    }

    static String line(List<String> fields) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < fields.size(); i++) {
            String value = fields.get(i);
            if (i > 0) {
                out.append(',');
            }
            if (value.contains(",") || value.contains("\"") || value.contains("\r") || value.contains("\n")) {
                out.append('"').append(value.replace("\"", "\"\"")).append('"');
            } else {
                out.append(value);
            }
        }
        return out.append("\r\n").toString();
    }
}
