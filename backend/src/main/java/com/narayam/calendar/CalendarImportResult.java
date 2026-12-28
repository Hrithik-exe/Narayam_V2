package com.narayam.calendar;

import java.util.List;

/** Outcome of an import check or save. {@code row} is the spreadsheet row; the header is row 1. */
public record CalendarImportResult(Boolean dryRun, Integer valid, Integer invalid,
        List<RowError> errors) {

    public record RowError(Integer row, String field, String code) {
    }
}
