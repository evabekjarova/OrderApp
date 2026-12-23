# OrderApp REST API

The backend serves JSON under `/api`. IDs are positive integers and expected versions are non-negative integers. Clients submit the version from their most recent response. A conflict requires reloading the resource before retrying.

## Endpoints

| Method and path | Request | Success |
| --- | --- | --- |
| GET `/api/customers` | Customer filters and pagination | 200, page of customer list items |
| GET `/api/customers/{customerId}` | Positive `customerId` | 200, customer detail |
| GET `/api/customers/selection` | Optional `prefix` | 200, customer selection array |
| POST `/api/customers` | Create customer body | 201, customer detail, `Location: /api/customers/{customerId}` |
| PUT `/api/customers/{customerId}` | Update customer body | 200, customer detail |
| POST `/api/customers/{customerId}/archive` | Version body | 200, customer detail |
| POST `/api/customers/{customerId}/reactivate` | Version body | 200, customer detail |
| GET `/api/products` | Product filters and pagination | 200, page of product list items |
| GET `/api/products/{productId}` | Positive `productId` | 200, product detail |
| GET `/api/products/selection` | Optional `prefix` | 200, product selection array |
| GET `/api/products/low-stock` | Product sorting and pagination | 200, page of active products at or below their thresholds |
| POST `/api/products` | Create product body | 201, product detail, `Location: /api/products/{productId}` |
| PUT `/api/products/{productId}` | Update product body | 200, product detail |
| POST `/api/products/{productId}/archive` | Version body | 200, product detail |
| POST `/api/products/{productId}/reactivate` | Version body | 200, product detail |
| POST `/api/products/{productId}/restock` | Restock body | 200, product detail |
| POST `/api/products/{productId}/stock-adjustments` | Stock adjustment body | 200, product detail |
| GET `/api/orders` | Order filters and pagination | 200, page of order summaries |
| GET `/api/orders/{orderId}` | Positive `orderId` | 200, order detail |
| POST `/api/orders` | Create order body with optional initial items | 201, complete draft order detail, `Location: /api/orders/{orderId}` |
| PUT `/api/orders/{orderId}` | Update order body | 200, order detail |
| DELETE `/api/orders/{orderId}` | Required query parameter `expectedVersion` | 204, empty body |
| POST `/api/orders/{orderId}/copy` | Copy order body | 201, new order detail, `Location: /api/orders/{newOrderId}` |
| POST `/api/orders/{orderId}/status-transitions` | Status transition body | 200, order detail |
| GET `/api/orders/{orderId}/status-history` | Positive `orderId` | 200, status history array |
| POST `/api/orders/{orderId}/items` | Save item body | 201, updated order detail |
| PUT `/api/orders/{orderId}/items/{itemId}` | Save item body | 200, updated order detail |
| DELETE `/api/orders/{orderId}/items/{itemId}` | Required query parameter `expectedOrderVersion` | 200, updated order detail |
| GET `/api/stock-movements` | Movement filters and pagination | 200, page of stock movements |

Item creation returns the updated parent order and its version. There is no standalone item GET URL.
Item mutations advance the parent order version. The order header's `updatedAt` reflects updates to the header itself.

## Query parameters

Paginated endpoints accept `pageNumber` (zero based, default `0`), `pageSize` (`1` through `100`, default `20`), `sortBy`, and `direction` (`ASC` or `DESC`). The backend adds the ID as a tie-breaker when another field is selected. Enum parameters use the names shown here.

| Endpoint | Additional filters | Allowed `sortBy` values and default |
| --- | --- | --- |
| `/api/customers` | `search` matches name, number, email, or phone. `archived=true` selects archived, `false` active, and omission includes both. | `ID`, `CUSTOMER_NUMBER`, `NAME`, `EMAIL`, `PHONE`, `ARCHIVED_AT`. Default `NAME ASC`. |
| `/api/products` | `search` matches name or number. `archived` works as for customers. | `ID`, `PRODUCT_NUMBER`, `NAME`, `UNIT_PRICE`, `STOCK_QUANTITY`, `LOW_STOCK_THRESHOLD`, `ARCHIVED_AT`. Default `NAME ASC`. |
| `/api/products/low-stock` | Always active and at or below threshold. | Same fields as products. Default `STOCK_QUANTITY ASC`. |
| `/api/orders` | `search` matches order number or the customer snapshot name. Optional `status`, positive `customerId`, and inclusive `fromDate` and `toDate` in `YYYY-MM-DD` format. | `ID`, `ORDER_NUMBER`, `ORDER_DATE`, `CUSTOMER_NAME`, `STATUS`, `ITEM_COUNT`, `TOTAL_AMOUNT`, `VERSION`. Default `ORDER_DATE DESC`. |
| `/api/stock-movements` | Supply exactly one positive `productId` or `orderId`. Optional `movementType`, inclusive `fromTime`, and exclusive `toTime`. Send ISO local timestamps representing UTC, such as `2026-12-19T10:30:00`. Optional `timeZone` (defaults to `UTC`) determines the current calendar day. `fromTime` must precede the start of tomorrow in that zone, and `toTime` may equal it. | `ID`, `OCCURRED_AT`, `MOVEMENT_TYPE`, `QUANTITY_DELTA`. Default `OCCURRED_AT DESC`. |

Both `/selection` endpoints accept only optional `prefix` (up to 200 characters) and return up to 20 active matches. Order statuses are `DRAFT`, `CONFIRMED`, `PROCESSING`, `SHIPPED`, `DELIVERED`, and `CANCELLED`. Movement types are `INITIAL_STOCK`, `RESTOCK`, `ORDER_DEDUCTION`, `ORDER_RESTORE`, and `ADJUSTMENT`.

## JSON request bodies

Send `Content-Type: application/json` for requests with a body. Fields are required unless marked optional. Decimal inputs accept a JSON number or a decimal string. Unit prices are non-negative, with at most ten integer digits and two fractional digits.

| Body | Fields |
| --- | --- |
| Version | `expectedVersion` |
| Create customer | Required `name` (up to 200 characters), valid `email` (up to 254), `phone` (up to 40), and `billingAddress` (up to 500) |
| Update customer | Same fields as create customer, plus `expectedVersion` |
| Create product | `name` (up to 200 characters), `unitPrice`, optional `initialStock` and `lowStockThreshold` (non-negative, default zero) |
| Update product | `name`, `unitPrice`, non-negative `lowStockThreshold`, `expectedVersion` |
| Restock | Positive integer `quantity`, `expectedVersion` |
| Stock adjustment | Nonzero signed integer `quantityDelta`, non-blank `reason` (up to 500 characters), `expectedVersion` |
| Create order | Positive `customerId`, `orderDate` (`YYYY-MM-DD`), optional `note` (up to 2000 characters), optional `items` |
| Initial item in `items` | Positive `productId`, positive integer `quantity`, optional `unitPrice`. A missing or null price uses the catalog price. |
| Update order | Positive `customerId`, `orderDate`, optional `note`, and `expectedVersion` |
| Copy order | `orderDate` for the new draft |
| Status transition | `targetStatus`, `expectedVersion`, and `reason` (up to 500 characters, required for cancellation) |
| Save item | Positive `productId`, positive integer `quantity`, `expectedOrderVersion`, optional `unitPrice`. An omitted or null price uses the catalog price. |

The server assigns business numbers and audit timestamps and calculates totals. Stock changes go through their dedicated operations. Order and item deletion versions are query parameters, with no body.

Customer email is required and compared case-insensitively after trimming edge whitespace. Active and archived customers share the same email namespace. Editing allows retaining the current customer's email. A conflicting address returns HTTP `409` with code `DUPLICATE_CUSTOMER_EMAIL` and an `email` field issue.

Create, update and copy require an ISO calendar `orderDate` on or before today in the `Europe/Skopje` business timezone. Past dates are accepted. The frontend defaults new and copied drafts to that business day. Updating the date requires a draft, and copying leaves the source date intact.

Customer contact fields are trimmed and must contain non-whitespace characters. Phone numbers accept 7 to 15 digits with an optional international prefix (`+` or `00`) and common formatting characters. The email must be valid. These requirements apply to create and update. Historical order snapshots can still omit contact details.

Creating a draft persists the header, initial status history, and all initial items in one transaction. An invalid line rolls back the entire draft. Initial items require distinct active products and share the validation and pricing rules of draft item operations. They take no `expectedOrderVersion`. The new draft starts at version `0`, and the response provides generated identifiers, captured snapshots, line totals, the order total, and the current version. Quantities may exceed stock until confirmation. Draft creation does not deduct inventory.

## Response structures

Monetary values are decimal JSON strings. The currency is EUR. Dates use `YYYY-MM-DD`; timestamps are ISO local timestamps in UTC. Optional fields can be null.

| Response | Fields |
| --- | --- |
| Page | `content`, `pageNumber`, `pageSize`, `totalElements`, `totalPages` |
| Customer list item | `id`, `customerNumber`, `name`, `email`, `phone`, `archivedAt`, `version` |
| Customer detail | Customer list fields plus `billingAddress`, `createdAt`, `updatedAt` |
| Customer selection | `id`, `customerNumber`, `name` |
| Product list item | `id`, `productNumber`, `name`, `unitPrice`, `stockQuantity`, `lowStockThreshold`, `archivedAt`, `version` |
| Product detail | Product list fields plus `createdAt`, `updatedAt` |
| Product selection | `id`, `productNumber`, `name`, `unitPrice`, `stockQuantity` |
| Order summary | `id`, `orderNumber`, `orderDate`, `customerName`, `status`, `itemCount`, `totalAmount`, `version` |
| Order detail | `id`, `orderNumber`, `orderDate`, `customerId`, `customerName`, `customerEmail`, `customerBillingAddress`, `status`, `note`, `currencyCode`, `confirmedAt`, `createdAt`, `updatedAt`, `items`, `totalAmount`, `version` |
| Order item | `id`, `productId`, `productName`, `quantity`, `unitPrice`, `lineTotal` |
| Status history entry | `id`, `orderId`, `fromStatus`, `toStatus`, `reason`, `changedAt` |
| Stock movement | `id`, `productId`, `orderId`, `movementType`, `quantityDelta`, `balanceBefore`, `balanceAfter`, `reason`, `occurredAt` |

Example create request for `POST /api/orders`

```json
{
  "customerId": 5,
  "orderDate": "2026-12-19",
  "note": "Deliver before noon",
  "items": [
    {"productId": 12, "quantity": 2},
    {"productId": 13, "quantity": 3, "unitPrice": "1.25"}
  ]
}
```

Omit `items` or pass `[]` to create an empty draft. A validation error can identify an initial line with a field path such as `items[1].quantity`.

Example item request for `POST /api/orders/40/items`

```json
{"productId":12,"quantity":2,"unitPrice":"12.40","expectedOrderVersion":0}
```

Example item creation response, HTTP 201

```json
{
  "id": 40,
  "orderNumber": "ORD-000040",
  "orderDate": "2026-12-19",
  "customerId": 5,
  "customerName": "Clinic",
  "customerEmail": "orders@example.com",
  "customerBillingAddress": null,
  "status": "DRAFT",
  "note": "Deliver before noon",
  "currencyCode": "EUR",
  "confirmedAt": null,
  "createdAt": "2026-12-19T09:00:00",
  "updatedAt": "2026-12-19T09:00:00",
  "items": [
    {"id":70,"productId":12,"productName":"Gauze","quantity":2,"unitPrice":"12.40","lineTotal":"24.80"}
  ],
  "totalAmount": "24.80",
  "version": 1
}
```

## Errors

API errors handled by Spring MVC are returned as `application/problem+json`, with `type`, `title`, `status`, `detail`, `instance`, and `code`. When a field can be identified, `fieldErrors` contains objects with `field` and `message`. The instance is the request path without its query string.

| HTTP | Code | Meaning |
| --- | --- | --- |
| 400 | `VALIDATION_ERROR` | Invalid input, missing parameter, type mismatch, or unreadable JSON |
| 404 | `RESOURCE_NOT_FOUND` | Resource or route unavailable |
| 409 | `VERSION_CONFLICT` | Stale version or optimistic locking failure |
| 409 | `BUSINESS_RULE_VIOLATION` | Invalid operation for the current resource state |
| 409 | `INSUFFICIENT_STOCK` | Order confirmation requires more than the available stock |
| 409 | `INVALID_INVENTORY_OPERATION` | Inventory operation cannot be applied |
| 409 | `DATA_INTEGRITY_CONFLICT` | Recognized duplicate key, foreign key, or check constraint conflict |
| 503 | `TRANSIENT_LOCK_CONFLICT` | Temporary database lock conflict. Read the current version before retrying. |
| 500 | `INTERNAL_ERROR` | Unexpected application or database failure |

Unsupported HTTP methods and media types retain their standard 405, 406, or 415 statuses, with `METHOD_NOT_ALLOWED`, `NOT_ACCEPTABLE`, or `UNSUPPORTED_MEDIA_TYPE`.

```json
{
  "type": "urn:orderapp:problem:validation-error",
  "title": "Bad Request",
  "status": 400,
  "detail": "One or more request fields are invalid.",
  "instance": "/api/orders/40",
  "code": "VALIDATION_ERROR",
  "fieldErrors": [{"field":"expectedVersion","message":"Required parameter is missing."}]
}
```

## CORS and OpenAPI

The default origin is `http://localhost:5173`. Override it with `orderapp.cors.allowed-origin` or the environment variable `ORDERAPP_CORS_ALLOWED_ORIGIN`. Use one exact HTTP or HTTPS origin with no trailing slash. The API permits GET, POST, PUT, DELETE, and OPTIONS, and exposes `Location`. Cross-origin credentials are disabled.

Swagger UI is not installed. The compatible dependency for Spring Boot 4.2.x is `org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.1`.
