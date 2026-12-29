package com.flm.management;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import com.flm.dto.OrderRequestDTO;

public final class ManagementDtos {
    private ManagementDtos() {}
    public record ProductInput(String productName, double price, double discount, int stock) {}
    public record CustomerInput(String name, String email, String phone) {}
    public record CustomerView(long customerId, String name, String email, String phone) {}
    public record OrderInput(Long customerId, List<OrderRequestDTO> items) {}
    public record StatusInput(String status) {}
    public record LineView(long orderItemId, long productId, String productName,
                           int quantity, double unitPrice, double amount) {}
    public record OrderView(long orderId, Long customerId, String customerName, String status,
                            Instant createdAt, double totalAmount, List<LineView> items) {}
    public record OrderPage(List<OrderView> items, int page, int size,
                            long totalElements, int totalPages) {}
    public record MonthView(String month, long orders, double value) {}
    public record Dashboard(long products, long customers, long orders, long lowStock,
                            double orderValue, double deliveredSales, Map<String, Long> statuses,
                            List<MonthView> months) {}
}
