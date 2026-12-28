package com.flm.service.impl;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.flm.dao.*;
import com.flm.dto.*;
import com.flm.model.*;
import com.flm.service.OrderService;

@Service
public class OrderServiceImpl implements OrderService {
    private final ProductRepository products;
    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final CustomerRepository customers;

    public OrderServiceImpl(ProductRepository products, OrderRepository orders,
            OrderItemRepository items, CustomerRepository customers) {
        this.products = products;
        this.orders = orders;
        this.items = items;
        this.customers = customers;
    }

    @Override
    @Transactional
    public OrderResponseDTO placeOrder(List<OrderRequestDTO> request) {
        return response(placeForCustomer(request, null));
    }

    @Transactional
    public Order placeForCustomer(List<OrderRequestDTO> request, Long customerId) {
        if (request == null || request.isEmpty()) throw bad("Add at least one item.");
        if (customerId != null && !customers.existsById(customerId))
            throw missing("Customer not found.");
        Map<Long, Integer> quantities = new TreeMap<>();
        for (OrderRequestDTO line : request) {
            if (line == null || line.getProductId() < 1 || line.getQuantity() < 1)
                throw bad("Product and quantity must be valid.");
            try {
                quantities.merge(line.getProductId(), line.getQuantity(), Math::addExact);
            } catch (ArithmeticException ex) {
                throw bad("Quantity is too large.");
            }
        }
        Order order = new Order();
        order.setCustomerId(customerId);
        order.setCreatedAt(Instant.now());
        order.setStatus("Ordered");
        List<OrderItem> lines = new ArrayList<>();
        for (var entry : quantities.entrySet()) {
            Product product = products.findLocked(entry.getKey())
                .orElseThrow(() -> missing("Product not found: " + entry.getKey()));
            int quantity = entry.getValue();
            if (product.getStock() < quantity) throw new ResponseStatusException(
                HttpStatus.CONFLICT, "Not enough stock for " + product.getProductName());
            OrderItem line = new OrderItem();
            line.setOrder(order);
            line.setProduct(product);
            line.setQuantity(quantity);
            line.setUnitPrice(product.getPrice() * (1 - product.getDiscount() / 100));
            lines.add(line);
            product.setStock(product.getStock() - quantity);
            product.setAvailable(product.getStock() > 0);
        }
        order.setOrderItems(lines);
        return orders.save(order);
    }

    @Override
    @Transactional(readOnly = true)
    public ResponseEntity<OrderResponseDTO> getOrderInfo(long id) {
        Order order = orders.findById(id).orElseThrow(() -> missing("Order not found."));
        return ResponseEntity.ok(response(order));
    }

    @Override
    @Transactional
    public ResponseEntity<Void> cancelItem(long id) {
        OrderItem line = items.findById(id).orElseThrow(() -> missing("Order item not found."));
        Order order = lockedOrder(line.getOrder().getOrderId());
        if (!"Ordered".equalsIgnoreCase(order.getStatus())) throw bad("Only ordered items can be cancelled.");
        // Recheck after acquiring the order lock.
        if (!items.existsById(id)) throw missing("Order item not found.");
        restoreStock(line);
        order.getOrderItems().removeIf(item -> item.getOrderItemId() == id);
        items.delete(line);
        if (order.getOrderItems().isEmpty()) order.setStatus("Cancelled");
        return ResponseEntity.noContent().build();
    }

    @Transactional
    public Order changeStatus(long id, String next) {
        Order order = lockedOrder(id);
        String current = order.getStatus();
        if (next == null) throw bad("Status is required.");
        if (next.equalsIgnoreCase(current)) return order;
        boolean cancel = "Cancelled".equalsIgnoreCase(next) && "Ordered".equalsIgnoreCase(current);
        boolean ship = "Shipped".equalsIgnoreCase(next) && "Ordered".equalsIgnoreCase(current);
        boolean deliver = "Delivered".equalsIgnoreCase(next) && "Shipped".equalsIgnoreCase(current);
        if (!cancel && !ship && !deliver) throw bad("This status change is not allowed.");
        if (cancel) {
            order.getOrderItems().stream()
                .sorted((a, b) -> Long.compare(a.getProduct().getProductId(), b.getProduct().getProductId()))
                .forEach(this::restoreStock);
        }
        order.setStatus(cancel ? "Cancelled" : ship ? "Shipped" : "Delivered");
        return order;
    }

    private Order lockedOrder(long id) {
        return orders.findLocked(id).orElseThrow(() -> missing("Order not found."));
    }

    private void restoreStock(OrderItem item) {
        Product product = products.findLocked(item.getProduct().getProductId())
            .orElseThrow(() -> missing("Product not found."));
        product.setStock(product.getStock() + item.getQuantity());
        product.setAvailable(product.getStock() > 0);
    }

    public static double unitPrice(OrderItem item) {
        if (item.getUnitPrice() != null) return item.getUnitPrice();
        Product p = item.getProduct();
        return p.getPrice() * (1 - p.getDiscount() / 100);
    }

    private OrderResponseDTO response(Order order) {
        OrderResponseDTO result = new OrderResponseDTO();
        result.setOrderId(order.getOrderId());
        result.setStatus(order.getStatus());
        List<OrderItemResponseDTO> lines = new ArrayList<>();
        double total = 0;
        for (OrderItem item : order.getOrderItems()) {
            double price = unitPrice(item);
            double amount = price * item.getQuantity();
            lines.add(new OrderItemResponseDTO(item.getProduct().getProductId(),
                item.getProduct().getProductName(), item.getQuantity(), price, amount));
            total += amount;
        }
        result.setOrderItems(lines);
        result.setTotalAmount(total);
        return result;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
    private static ResponseStatusException missing(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }
}
