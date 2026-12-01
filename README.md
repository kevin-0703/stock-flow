# StockFlow

StockFlow is a Java REST API for managing a product catalog, tracking stock, and processing customer orders asynchronously. Swagger UI is the interface for the entire demonstration.

Build a catalog, record stock movements, submit multi-item orders, and see how a Kafka consumer confirms orders with enough stock or rejects them without changing inventory. Confirmed orders can be cancelled to release their reserved units.

## Run with Docker Compose

You need Git, Docker with the Compose plugin, and a web browser. From your GitHub copy of the repository, use the repository's **Code → HTTPS** URL in this command, then open the cloned directory.

```bash
git clone <repository-url> stockflow
cd stockflow
docker compose up --build
```

Keep that terminal open and run the following in a second terminal. All three services should become healthy.

```bash
docker compose ps
docker compose logs app
```

Find **Using generated security password** in the app logs. Open [Swagger UI](http://localhost:8080/swagger-ui/index.html), select **Authorize**, enter username **`user`** and the generated password, then select **Authorize** again. Open an operation, choose **Try it out**, enter the values, and select **Execute**. Spring Boot generates a fresh password when the application restarts. Use the most recent log entry after a restart.

[OpenAPI JSON](http://localhost:8080/v3/api-docs) and Swagger UI are public on the local port. API calls under `/api/v1` require HTTP Basic authentication. The Compose stack publishes the API on the loopback interface, and PostgreSQL and Kafka are accessible to the services on the Compose network.

## Guided Swagger demonstration

Paths below are relative to `/api/v1`. In Swagger, supply the values under the parameter names shown for each operation. The examples assume the initial seed has finished processing and the stock levels are fresh.

| Step | Request | Expected result |
| --- | --- | --- |
| 1 | `GET /products` | `200`, with 11 products in `items` on the first page |
| 2 | `GET /products/1` | `200`, Wireless Keyboard with SKU `KEY-100` |
| 3 | `GET /products?category=Electronics` | Keyboard, mouse, and USB-C hub |
| 4 | `GET /products?keyword=keyboard` | Wireless Keyboard |
| 5 | `GET /products?category=Electronics&minPrice=100&maxPrice=150` | Wireless Keyboard within the inclusive price range |
| 6 | `GET /products?category=Electronics&page=1&size=1&sortBy=unitPrice&direction=DESC` | USB-C Hub on the second page, with `totalElements: 3` |
| 7 | `GET /products/1/inventory?includeMovements=true` | 40 available, 2 reserved, plus opening stock and reservation entries |
| 8 | `POST /inventory/stock-in` with the body below | `200`, 45 available and 2 reserved |
| 9 | `POST /orders` with the body below | `202`, status `PENDING`, total `288.98` and a `Location` header |
| 10 | `GET /orders/{id}` using the ID returned in step 9 | Eventually `CONFIRMED`. Repeat the request while it shows `PENDING` |
| 11 | `GET /events`, then `GET /events/{eventId}` | Match the order ID. The created event becomes `PROCESSED` and the confirmed event becomes `PUBLISHED` |
| 12 | `GET /orders?status=CONFIRMED` | Includes the seeded confirmation and the order you submitted |
| 13 | `PATCH /orders/{id}/cancel` using your order ID | `200`, status `CANCELLED`. Inventory records a `RELEASE` for each product |

Stock adjustment for step 8.

```json
{"productId": 1, "quantity": 5, "description": "Delivery from supplier"}
```

Order for step 9.

```json
{
  "customerName": "Sam Lee",
  "customerEmail": "sam@example.com",
  "items": [
    {"productId": 1, "quantity": 2},
    {"productId": 2, "quantity": 2}
  ]
}
```

The keyboard count drops to 43 available and rises to 4 reserved after confirmation. Cancellation restores it to 45 available and 2 reserved. To observe the consumer handling your order, run `docker compose logs -f app` and find the order ID in the handled-event message.

To demonstrate rejection, submit the following order. Product 10 starts with zero available. The order becomes `REJECTED`, product 1's stock is unchanged, and the rejection event gives the reason.

```json
{
  "customerName": "Morgan Diaz",
  "customerEmail": "morgan@example.com",
  "items": [
    {"productId": 1, "quantity": 1},
    {"productId": 10, "quantity": 1}
  ]
}
```

### Product CRUD and stock history

1. Use `POST /products` with the JSON below. Expect `201 Created`. Copy the returned `id` and use it in `GET /products/{id}`.
2. Use `PUT /products/{id}` with the same body and change the name to `Adjustable Desk Lamp`. Expect `200` and the updated name.
3. Use `DELETE /products/{id}`. Expect `204`, then `404` if you fetch it again. Products with inventory movements, stock or order history return `409` to preserve that history.

```json
{
  "name": "Desk Lamp",
  "description": "LED lamp with an adjustable arm",
  "sku": "LAMP-DEMO",
  "category": "Accessories",
  "unitPrice": 39.95
}
```

Use `GET /inventory` to find an **inventory record ID**, then `GET /inventory/{id}` or `GET /inventory/{id}/movements`. Use the **product ID** in a stock adjustment body. For example, `POST /inventory/stock-out` with `{"productId":1,"quantity":1,"description":"Damaged unit"}` removes one available unit and records a movement. A request above the available count returns `409`. A zero or negative quantity returns `400` with field validation details.

Use `GET /orders/number/SF-DEMO-CONFIRM` to look up a seeded order by its public order number. Order collections support `status`, `customerEmail`, inclusive UTC dates `startDate` and `endDate` in `YYYY-MM-DD` format, and `page` and `size`.

## Path variables and query parameters

`@PathVariable` reads an identifier that is part of the route. In `GET /api/v1/products/1`, Spring passes `1` to `@PathVariable Long id`. Changing it selects a different product.

`@RequestParam` reads a value after the `?` in the URL. In `GET /api/v1/products?category=Electronics&size=5`, the endpoint still addresses the product collection and Spring uses those parameters to filter and paginate it. Optional filters can be omitted. A page starts at zero, and the default page size is 20.

`GET /api/v1/products/1/inventory?includeMovements=true` uses both. The path chooses product 1 and the query flag adds its movement history. With the flag omitted, the `movements` list is empty.

## Seed data

These IDs apply to a fresh Compose database. On an existing database use the catalog list to look up IDs by SKU. Stock below is the opening quantity before the seeded orders process.

| ID | Product | SKU | Category | Unit price | Opening stock |
| ---: | --- | --- | --- | ---: | ---: |
| 1 | Wireless Keyboard | KEY-100 | Electronics | 119.99 | 42 |
| 2 | Optical Mouse | MOU-100 | Electronics | 24.50 | 65 |
| 3 | USB-C Hub | HUB-700 | Electronics | 79.00 | 18 |
| 4 | Office Chair | CHR-200 | Furniture | 189.00 | 12 |
| 5 | Standing Desk | DSK-300 | Furniture | 429.00 | 2 |
| 6 | A4 Paper Pack | PPR-500 | Stationery | 8.75 | 150 |
| 7 | Notebook | NOTE-100 | Stationery | 5.25 | 80 |
| 8 | Network Switch | SW-800 | Networking | 109.00 | 9 |
| 9 | Ethernet Cable | CAT6-3 | Networking | 11.50 | 34 |
| 10 | Wi-Fi Router | RTR-200 | Networking | 149.00 | 0 |
| 11 | Cable Organizer | TIE-010 | Accessories | 6.90 | 25 |

The seed queues `SF-DEMO-CONFIRM` and `SF-DEMO-REJECT` for real Kafka processing. The first reserves two keyboards and one mouse. The second requests a keyboard and an out-of-stock router. The seed also creates `SF-DEMO-CANCEL` and cancels it while pending. The seed runner commits the catalog, orders and events together and checks for its marker order on subsequent starts. Set `STOCKFLOW_SEED=false` before starting an empty stack to skip the demonstration data.

## Architecture

Java 21 and Spring Boot 3.5 use Maven, Spring MVC, Spring Security, Jakarta Bean Validation, Spring Data JPA with Hibernate, PostgreSQL, Spring Kafka, and Springdoc OpenAPI. Tests use JUnit 5 and Mockito. Docker Compose runs a single Kafka broker in KRaft mode.

```text
Swagger → Controller → Service → Repository → PostgreSQL
                                     │
                            committed event row
                                     ↓
Kafka consumer ← Kafka broker ← scheduled publisher
      │
      └──→ order, stock movements and outcome event committed in PostgreSQL
```

- `controller` defines the HTTP routes and OpenAPI descriptions. `dto` and `mapper` define the JSON contract and convert entities into responses.
- `service` contains validation, filtering and transaction boundaries. `repository` defines queries and row locks. `entity` contains the JPA mappings and business statuses.
- `kafka` defines the topics, JSON envelope, publisher and listeners. `config` contains the security settings, startup seed runner and Kafka error handling. `exception` builds consistent JSON responses for API errors.

Each product has one inventory row and can have multiple movements. An order owns its line items, which reference products and store the unit price at submission. The backend computes the order total using `BigDecimal`. Repeated product IDs in a request are combined.

### Kafka topics and transaction behavior

| Topic | Event | Purpose |
| --- | --- | --- |
| `stockflow.order.created` | `ORDER_CREATED` | Triggers processing of the pending order |
| `stockflow.order.confirmed` | `ORDER_CONFIRMED` | Reports that stock was reserved |
| `stockflow.order.rejected` | `ORDER_REJECTED` | Reports insufficient stock |
| `stockflow.order.cancelled` | `ORDER_CANCELLED` | Reports cancellation |
| `stockflow.order.created.DLT` | Dead-letter record | Holds created messages that exhaust retries |

The event history table also serves as the **transactional outbox**. The order and its `QUEUED` event commit together in PostgreSQL. The dispatcher reads committed rows, sends them to Kafka, and marks them `PUBLISHED` after the broker acknowledges delivery. A send failure leaves the row queued for a later attempt. Messages use a shared JSON envelope with the event UUID, type, order ID and number, timestamp, and optional reason.

The created-event consumer locks the order and the affected stock rows in a consistent order. It checks every line before making changes. Stock changes, movements, the final order status, the `PROCESSED` marker and the new outcome event commit together. A created event for an already cancelled order is handled without reserving stock. A confirmed cancellation releases the full reservation in one transaction.

PostgreSQL and Kafka commit independently. If the broker accepts a record and the database commit fails, the publisher can resend it. The created consumer uses the event UUID and transaction state to make replays safe. Other consumers should also deduplicate by UUID. Publication order across different topics is independent.

For unexpected processing errors the listener retries twice after the first attempt, with a one-second delay, then forwards the record to the dead-letter topic. The dead-letter listener marks recognizable events `FAILED` with a generic description. A failed order may remain `PENDING` for inspection or cancellation. Malformed messages without a usable event UUID remain on the broker for diagnosis. Dead-letter replay requires operator intervention. Normal insufficient stock is a business rejection with a published rejection event.

This setup is intended for local learning. Hibernate updates the schema on startup, the broker uses a single replica and plaintext, and Basic authentication is served on loopback HTTP. Compose uses PostgreSQL trust authentication on its private service network by default. For password authentication with a fresh volume, set `DB_AUTH_METHOD=scram-sha-256` and choose a `DB_PASSWORD` in an untracked `.env` file before first startup.

## Tests

With Java 21 and Maven installed, run the automated suite from the repository root.

```bash
mvn verify
```

Unit tests cover product creation and invalid filters, stock validation, database-price totals, and replay-safe order processing. Integration tests exercise HTTP Basic authentication, Swagger, product CRUD and filtering, persistence, inventory movements, order confirmation and rejection, cancellation, event history, and dead-letter delivery. They run a real embedded Kafka broker and an H2 test database. The Compose stack uses PostgreSQL.

## Stop, reset and troubleshoot

```bash
docker compose down
```

To restore a fresh demo, the following removes **all inventory, orders, event history and Kafka data** created in this Compose project.

```bash
docker compose down --volumes
docker compose up --build
```

| Symptom | Check |
| --- | --- |
| Docker reports that it cannot connect to the daemon | Start Docker Desktop or the Docker Engine, then retry |
| Port 8080 is in use | Set `APP_PORT=8081` in `.env` and browse to `http://localhost:8081/swagger-ui/index.html` |
| Swagger operations return `401` | Reauthorize with `user` and the newest generated password in `docker compose logs app` |
| The application is waiting to start | Check `docker compose ps` and `docker compose logs postgres kafka` for readiness failures |
| An order stays pending | Inspect `GET /events` and `docker compose logs app kafka`. `QUEUED` means the publisher is still waiting for broker delivery. `FAILED` means the consumer exhausted retries |
| Example IDs or stock differ | Look up products by SKU or reset the demo volumes if you can discard the stored data |
