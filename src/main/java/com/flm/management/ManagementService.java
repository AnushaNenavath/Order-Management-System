package com.flm.management;

import java.time.ZoneId;
import java.time.LocalDate;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import com.flm.dao.OrderSpecifications;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.flm.dao.*;
import com.flm.dto.ProductResponseDto;
import com.flm.model.*;
import com.flm.service.impl.OrderServiceImpl;
import com.flm.management.ManagementDtos.*;

@Service
@Transactional
public class ManagementService {

    private final ProductRepository products;
    private final CustomerRepository customers;
    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final OrderServiceImpl orderService;

    public ManagementService(
            ProductRepository products,
            CustomerRepository customers,
            OrderRepository orders,
            OrderItemRepository items,
            OrderServiceImpl orderService) {

        this.products = products;
        this.customers = customers;
        this.orders = orders;
        this.items = items;
        this.orderService = orderService;
    }

    public ProductResponseDto saveProduct(Long id, ProductInput input) {

        if (input == null || blank(input.productName())
                || !Double.isFinite(input.price())
                || input.price() <= 0
                || !Double.isFinite(input.discount())
                || input.discount() < 0
                || input.discount() > 100
                || input.stock() < 0) {

            throw bad("Enter a name, positive price, discount from 0 to 100, and nonnegative stock.");
        }

        String name = input.productName().trim();
        boolean duplicate = id == null
                ? products.existsByProductNameIgnoreCase(name)
                : products.existsByProductNameIgnoreCaseAndProductIdNot(name, id);
        if (duplicate) {
            throw new com.flm.exceptions.ProductNameConflictException();
        }

        Product product = id == null
                ? new Product()
                : products.findLocked(id)
                    .orElseThrow(() -> missing("Product not found."));

        product.setProductName(name);
        product.setPrice(input.price());
        product.setDiscount(input.discount());
        product.setStock(input.stock());
        product.setAvailable(input.stock() > 0);

        Product saved = products.save(product);

        ProductResponseDto result = new ProductResponseDto();
        result.setProductId(saved.getProductId());
        result.setProductName(saved.getProductName());
        result.setPrice(saved.getPrice());
        result.setDiscount(saved.getDiscount());
        result.setRating(saved.getRating());
        result.setStock(saved.getStock());
        result.setAvailable(saved.isAvailable());

        return result;
    }

    public void deleteProduct(long id) {

        Product product = products.findLocked(id)
                .orElseThrow(() -> missing("Product not found."));

        if (items.existsByProductProductId(id)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Products used in orders cannot be deleted.");
        }

        products.delete(product);
    }

    public CustomerView saveCustomer(Long id, CustomerInput input) {

        if (input == null || blank(input.name())
                || blank(input.email())
                || !input.email().contains("@")) {

            throw bad("Enter a customer name and valid email.");
        }

        String email = input.email().trim().toLowerCase(Locale.ROOT);

        customers.findByEmailIgnoreCase(email).ifPresent(existing -> {
            if (id == null || existing.getCustomerId() != id) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "This email already exists.");
            }
        });

        Customer customer = id == null
                ? new Customer()
                : customers.findById(id)
                    .orElseThrow(() -> missing("Customer not found."));

        customer.setName(input.name().trim());
        customer.setEmail(email);
        customer.setPhone(
                input.phone() == null ? "" : input.phone().trim());

        return customerView(customers.save(customer));
    }

    @Transactional(readOnly = true)
    public List<CustomerView> customers() {

        return customers.findAll(Sort.by("name"))
                .stream()
                .map(this::customerView)
                .toList();
    }

    public OrderView place(OrderInput input) {

        if (input == null || input.customerId() == null) {
            throw bad("Select a customer.");
        }

        return orderView(
                orderService.placeForCustomer(
                        input.items(), input.customerId()));
    }

    public OrderView status(long id, StatusInput input) {

        if (input == null) {
            throw bad("Status is required.");
        }

        return orderView(
                orderService.changeStatus(id, input.status()));
    }

    // New status filtering method
    @Transactional(readOnly = true)
    public List<OrderView> orders(String status) {

        List<Order> result;

        if (status == null || status.isBlank()) {

            result = orders.findAll(
                    Sort.by(Sort.Direction.DESC, "orderId"));

        } else {

            result = orders.findByStatusIgnoreCaseOrderByOrderIdDesc(
                    status.trim());
        }

        return result.stream()
                .map(this::orderView)
                .toList();
    }

    private static final ZoneId REPORT_ZONE = ZoneId.of("Asia/Kolkata");

    @Transactional(readOnly = true)
    public OrderPage orderPage(String status, String search, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw bad("Page must be nonnegative and size must be between 1 and 100.");
        }
        Page<OrderView> result = orders.findAll(
                OrderSpecifications.matching(status, search, null, null),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "orderId")))
                .map(this::orderView);
        return new OrderPage(result.getContent(), result.getNumber(), result.getSize(),
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public Dashboard reports(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw bad("The start date must be on or before the end date.");
        }
        if (LocalDate.MAX.equals(to)) throw bad("End date is too large.");
        Instant start = from == null ? null : from.atStartOfDay(REPORT_ZONE).toInstant();
        Instant end = to == null ? null : to.plusDays(1).atStartOfDay(REPORT_ZONE).toInstant();
        if (start == null && end == null) return dashboard();
        List<OrderView> filtered = orders.findAll(
                OrderSpecifications.matching(null, null, start, end),
                Sort.by(Sort.Direction.DESC, "orderId"))
                .stream().map(this::orderView).toList();
        return summarize(filtered);
    }

    @Transactional(readOnly = true)
    public Dashboard dashboard() {
        return summarize(orders(null));
    }

    private Dashboard summarize(List<OrderView> orderList) {
        List<Product> productList = products.findAll();

        Map<String, Long> statuses = new LinkedHashMap<>();

        for (String status : List.of(
                "Ordered", "Shipped", "Delivered", "Cancelled")) {

            statuses.put(status, 0L);
        }

        Map<YearMonth, double[]> months = new TreeMap<>();

        double value = 0;
        double delivered = 0;

        for (OrderView order : orderList) {

            statuses.merge(order.status(), 1L, Long::sum);

            if (!"Cancelled".equalsIgnoreCase(order.status())) {

                value += order.totalAmount();

                if ("Delivered".equalsIgnoreCase(order.status())) {
                    delivered += order.totalAmount();
                }

                if (order.createdAt() != null) {

                    YearMonth month = YearMonth.from(
                            order.createdAt().atZone(
                                    REPORT_ZONE));

                    double[] bucket = months.computeIfAbsent(
                            month, key -> new double[2]);

                    bucket[0]++;
                    bucket[1] += order.totalAmount();
                }
            }
        }

        List<MonthView> monthly = new ArrayList<>();

        months.forEach((month, totals) ->
                monthly.add(new MonthView(
                        month.toString(),
                        (long) totals[0],
                        totals[1])));

        return new Dashboard(
                productList.size(),
                customers.count(),
                orderList.size(),
                productList.stream()
                        .filter(p -> p.getStock() <= 5)
                        .count(),
                value,
                delivered,
                statuses,
                monthly);
    }

    private CustomerView customerView(Customer customer) {

        return new CustomerView(
                customer.getCustomerId(),
                customer.getName(),
                customer.getEmail(),
                customer.getPhone());
    }

    private OrderView orderView(Order order) {

        String name = order.getCustomerId() == null
                ? "Walk-in"
                : customers.findById(order.getCustomerId())
                    .map(Customer::getName)
                    .orElse("Unknown customer");

        List<LineView> lines = new ArrayList<>();

        double total = 0;

        if (order.getOrderItems() != null) {

            for (OrderItem line : order.getOrderItems()) {

                double unit = OrderServiceImpl.unitPrice(line);

                double amount = unit * line.getQuantity();

                lines.add(new LineView(
                        line.getOrderItemId(),
                        line.getProduct().getProductId(),
                        line.getProduct().getProductName(),
                        line.getQuantity(),
                        unit,
                        amount));

                total += amount;
            }
        }

        return new OrderView(
                order.getOrderId(),
                order.getCustomerId(),
                name,
                order.getStatus(),
                order.getCreatedAt(),
                total,
                lines);
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(
                HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseStatusException missing(String message) {
        return new ResponseStatusException(
                HttpStatus.NOT_FOUND, message);
    }
}