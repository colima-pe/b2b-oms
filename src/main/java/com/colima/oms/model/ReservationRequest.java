package com.colima.oms.model;

import java.util.List;

public record ReservationRequest(long siteId, List<Line> lines) {

    public record Line(long productId, int quantity) {
    }
}
