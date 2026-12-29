# Order Management System

[Live Demo](https://order-management-system-production-a31d3944.up.railway.app)

A Spring Boot and MySQL application for managing products, inventory, customers and orders. The web interface is served by Spring Boot.

## Features

- Dashboard with monthly order activity, status distribution and low-stock information
- Product and inventory management
- Customer records and order placement
- Order status updates and cancellation
- Order search, status filtering and pagination
- Date-filtered reports and monthly CSV export

## Technologies

Java 17, Spring Boot 3.5.5, Spring Data JPA, Hibernate, MySQL, Maven, HTML, CSS and JavaScript.

## Order workflow

Ordered → Shipped → Delivered

An order in the Ordered state can also be cancelled. Stock is restored on cancellation.

## Data model

```mermaid
erDiagram
    CUSTOMERS o|..o{ ORDERS : "customerId (logical link)"
    ORDERS ||--o{ ORDER_ITEMS : contains
    PRODUCTS ||--o{ ORDER_ITEMS : appears_in
    CUSTOMERS {
        bigint customer_id PK
        string name
        string email
        string phone
    }
    ORDERS {
        bigint order_id PK
        bigint customer_id
        string status
        datetime created_at
    }
    ORDER_ITEMS {
        bigint order_item_id PK
        bigint order_id FK
        bigint product_id FK
        int quantity
        double unit_price
    }
    PRODUCTS {
        bigint product_id PK
        string product_name
        double price
        double discount
        int stock
    }
```

The customer link is stored as a nullable ID in the order entity. Older orders may have no customer or creation date. Order items reference their order and product.

## Run locally

1. Install JDK 17 or newer and MySQL.
2. Open the project in Eclipse or open PowerShell in the project folder.
3. Create a local MySQL database and configure the Spring datasource connection for that database in your local environment.
4. In Eclipse, run OrderManagementApplication as a Spring Boot App. Alternatively, on Windows run `.\mvnw.cmd spring-boot:run`.
5. Open [http://localhost:8080](http://localhost:8080).

## Screenshots

### Dashboard
![Dashboard](docs/screenshots/dashboard.png)

### Products
![Products](docs/screenshots/products.png)

### Inventory
![Inventory](docs/screenshots/Inventory.png)

### Customers
![Customers](docs/screenshots/Customers.png)

### Orders
![Orders](docs/screenshots/Orders.png)

### Reports
![Reports](docs/screenshots/Reports.png)

## Author

Nenavath Anusha

