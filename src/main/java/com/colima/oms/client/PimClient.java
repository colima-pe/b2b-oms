package com.colima.oms.client;

import com.colima.oms.model.Reservation;
import com.colima.oms.model.ReservationRequest;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.DeleteExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;
import org.springframework.web.service.annotation.PutExchange;

// All calls to b2b-pim, see its contracts/pim-reservations.yaml
@HttpExchange("/api/v1/reservations/{orderId}")
public interface PimClient {

    @PutExchange
    Reservation reserve(@PathVariable String orderId, @RequestBody ReservationRequest request);

    @PostExchange("/commit")
    void commit(@PathVariable String orderId);

    @DeleteExchange
    void release(@PathVariable String orderId);
}
