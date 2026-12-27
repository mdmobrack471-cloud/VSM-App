package com.vsmapp;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class VoterImportParser {
    private static final Pattern SERIAL_LINE =
            Pattern.compile("^([0-9]+)\\s*(?:[:.)-]\\s*|\\s{2,})(.*)$");

    private VoterImportParser() {}

    static final class Row {
        final String serialNo;
        final String name;
        final String fatherName;
        final String motherName;
        final String address;

        Row(String serialNo, String name, String fatherName, String motherName, String address) {
            this.serialNo = serialNo;
            this.name = name;
            this.fatherName = fatherName;
            this.motherName = motherName;
            this.address = address;
        }
    }

    static String normalizeDigits(String value) {
        StringBuilder normalized = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '\u09E6' && c <= '\u09EF') {
                normalized.append((char) ('0' + c - '\u09E6'));
            } else if (c >= '\u0660' && c <= '\u0669') {
                normalized.append((char) ('0' + c - '\u0660'));
            } else {
                normalized.append(c);
            }
        }
        return normalized.toString();
    }

    static List<Row> parse(String extractedText) {
        List<Row> rows = new ArrayList<>();
        String[] lines = extractedText.split("\\R");
        for (String originalLine : lines) {
            String line = normalizeDigits(originalLine).trim();
            if (line.isEmpty()) {
                continue;
            }

            String[] columns = line.split("\\t|\\s*\\|\\s*|\\s*;\\s*", -1);
            if (columns.length == 1) {
                columns = line.split("\\s*,\\s*", -1);
            }
            if (columns.length > 1 && !columns[0].trim().isEmpty()) {
                addRow(rows, columns[0], columns, 1);
                continue;
            }

            Matcher match = SERIAL_LINE.matcher(line);
            if (match.matches()) {
                addRow(rows, match.group(1), new String[]{match.group(2)}, 0);
            } else {
                rows.add(new Row("", line, "", "", ""));
            }
        }
        return rows;
    }

    private static void addRow(List<Row> rows, String serial, String[] columns, int offset) {
        String name = column(columns, offset);
        if (name.isEmpty()) {
            return;
        }
        rows.add(new Row(serial.trim(), name,
                column(columns, offset + 1), column(columns, offset + 2),
                joinRemaining(columns, offset + 3)));
    }

    private static String column(String[] columns, int index) {
        return index < columns.length ? columns[index].trim() : "";
    }

    private static String joinRemaining(String[] columns, int start) {
        if (start >= columns.length) {
            return "";
        }
        StringBuilder value = new StringBuilder();
        for (int i = start; i < columns.length; i++) {
            if (value.length() > 0) {
                value.append(", ");
            }
            value.append(columns[i].trim());
        }
        return value.toString();
    }
}
