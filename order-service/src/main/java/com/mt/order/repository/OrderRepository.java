package com.mt.order.repository;

import com.mt.order.domain.CustomerOrder;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<CustomerOrder, UUID> {

    // The customer id is part of the query, so another customer's order simply "does not exist".
    @EntityGraph(attributePaths = "items")
    Optional<CustomerOrder> findWithItemsByIdAndCustomerId(UUID id, UUID customerId);

    @EntityGraph(attributePaths = "items")
    List<CustomerOrder> findByCustomerIdOrderByCreatedAtDesc(UUID customerId);
}