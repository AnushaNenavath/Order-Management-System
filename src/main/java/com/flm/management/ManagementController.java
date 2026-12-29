package com.flm.management;

import java.util.List;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.flm.dto.ProductResponseDto;
import com.flm.management.ManagementDtos.*;

@RestController
@RequestMapping("/manage")
public class ManagementController {
    private final ManagementService service;
    public ManagementController(ManagementService service) { this.service = service; }

    @GetMapping("/dashboard")
    public Dashboard dashboard() {
    	return service.dashboard();
    	}
    
    @PostMapping("/products")
    public ProductResponseDto addProduct(@RequestBody ProductInput input) {
    	return service.saveProduct(null, input); 
    	}
    
    @PutMapping("/products/{id}")
    public ProductResponseDto editProduct(@PathVariable long id, @RequestBody ProductInput input) {
        return service.saveProduct(id, input);
    }
    
    @DeleteMapping("/products/{id}")
    public ResponseEntity<Void> deleteProduct(@PathVariable long id) {
        service.deleteProduct(id);
        return ResponseEntity.noContent().build();
    }
    
    @GetMapping("/customers")
    public List<CustomerView> customers() {
    	return service.customers();
    	}
    
    @PostMapping("/customers")
    public CustomerView addCustomer(@RequestBody CustomerInput input) {
    	return service.saveCustomer(null, input);
    	}
    @PutMapping("/customers/{id}")
    public CustomerView editCustomer(@PathVariable long id, @RequestBody CustomerInput input) {
        return service.saveCustomer(id, input);
    }
    @GetMapping("/orders")
    public List<OrderView> orders(
            @RequestParam(name = "status", required = false) String status) {
        return service.orders(status);
    }
    
   
    @GetMapping("/orders/page")
    public OrderPage orderPage(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "search", required = false) String search,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "10") int size) {
        return service.orderPage(status, search, page, size);
    }

    @GetMapping("/reports")
    public Dashboard reports(
            @RequestParam(name = "from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(name = "to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.reports(from, to);
    }

    @PostMapping("/orders")
    public OrderView placeOrder(@RequestBody OrderInput input) { 
    	return service.place(input);
    	}
    @PatchMapping("/orders/{id}/status")
    public OrderView status(@PathVariable long id, @RequestBody StatusInput input) { return service.status(id, input); 
    
    }
}
