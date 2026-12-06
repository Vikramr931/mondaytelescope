package com.mt.inventory.api;

import com.mt.inventory.api.InventoryDtos.*;
import com.mt.inventory.domain.Reservation;
import com.mt.inventory.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

// TEMPORARY: in Milestone 6 these calls arrive as Kafka messages instead.
@RestController
@RequestMapping("/internal/reservations")
public class ReservationController {

    private final InventoryService service;

    public ReservationController(InventoryService service) {
        this.service = service;
    }

    @PostMapping
    public ReservationResponse reserve(@Valid @RequestBody ReserveRequest request) {
        return toResponse(service.reserve(request.orderId(), request.skuId(), request.quantity()));
    }

    @PostMapping("/release")
    public ReservationResponse release(@Valid @RequestBody ReleaseRequest request) {
        return toResponse(service.release(request.orderId(), request.skuId()));
    }

    private ReservationResponse toResponse(Reservation r) {
        return new ReservationResponse(r.getOrderId(), r.getSkuId(), r.getQuantity(), r.getStatus().name());
    }
}