package com.gearbound.server.api;

import com.gearbound.server.game.OfflineReport;

import java.util.Map;

public record OfflineReportResponse(
        long awayMillis,
        long creditedMillis,
        long skippedMillis,
        boolean capped,
        Map<String, Long> gains
) {

    public static OfflineReportResponse from(OfflineReport report) {
        return new OfflineReportResponse(
                report.awayMillis(),
                report.creditedMillis(),
                Math.max(0, report.awayMillis() - report.creditedMillis()),
                report.capped(),
                report.gains()
        );
    }
}
