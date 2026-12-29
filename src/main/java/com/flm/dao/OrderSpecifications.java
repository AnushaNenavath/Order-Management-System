package com.flm.dao;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Locale;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;
import com.flm.model.Customer;
import com.flm.model.Order;

public final class OrderSpecifications {
    private OrderSpecifications() {}

    public static Specification<Order> matching(String status, String search,
            Instant from, Instant until) {
        return (order, query, cb) -> {
            var conditions = new ArrayList<Predicate>();
            if (status != null && !status.isBlank()) {
                conditions.add(cb.equal(cb.lower(order.get("status")), status.trim().toLowerCase(Locale.ROOT)));
            }
            if (from != null) conditions.add(cb.greaterThanOrEqualTo(order.get("createdAt"), from));
            if (until != null) conditions.add(cb.lessThan(order.get("createdAt"), until));
            if (search != null && !search.isBlank()) {
                String term = search.trim().toLowerCase(Locale.ROOT);
                var matches = new ArrayList<Predicate>();
                try {
                    long id = Long.parseLong(term);
                    if (id > 0) matches.add(cb.equal(order.get("orderId"), id));
                } catch (NumberFormatException ignored) {
                    // A name can be searched without an order ID.
                }
                Subquery<Long> customerQuery = query.subquery(Long.class);
                Root<Customer> customer = customerQuery.from(Customer.class);
                customerQuery.select(customer.get("customerId")).where(
                    cb.equal(customer.get("customerId"), order.get("customerId")),
                    cb.gt(cb.locate(cb.lower(customer.get("name")), term), 0));
                matches.add(cb.exists(customerQuery));
                conditions.add(cb.or(matches.toArray(Predicate[]::new)));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }
}
