# API reference

Everything goes through the gateway at `http://localhost:8080`. Send the access token as
`Authorization: Bearer <token>`.

## Auth

| Request | Access | Notes |
|---|---|---|
| `POST /api/auth/register` | anyone | `{ name, email, password }`, answers with the user and tokens |
| `POST /api/auth/login` | anyone | `{ email, password }` |
| `POST /api/auth/refresh` | anyone | `{ refreshToken }`, the old token stops working |
| `POST /api/auth/logout` | anyone | `{ refreshToken }` |
| `GET /api/auth/me` | signed in | |

## Catalogue

| Request | Access | Notes |
|---|---|---|
| `GET /api/products` | anyone | `q`, `category`, `featured`, `sort`, `page`, `size` (48 at most) |
| `GET /api/products/{slug}` | anyone | |
| `GET /api/products/batch?ids=` | anyone | up to 100 ids |
| `GET /api/categories` | anyone | |
| `GET /api/products/all` | admin | includes hidden products |
| `POST /api/products` | admin | |
| `PUT /api/products/{id}` | admin | |

## Cart

Signed-in customers are recognised by their token. Guests send a UUID of their own in `X-Guest-Id`.

| Request | Notes |
|---|---|
| `GET /api/cart` | |
| `POST /api/cart/items` | `{ productId, quantity }`, adds to what is there |
| `PUT /api/cart/items/{productId}` | `{ quantity }` |
| `DELETE /api/cart/items/{productId}` | |
| `POST /api/cart/merge` | signed in, moves the guest cart into the account |

## Stock

| Request | Access | Notes |
|---|---|---|
| `GET /api/inventory?ids=` | anyone | units that can still be bought |
| `GET /api/inventory/levels?ids=` | admin | on hand and reserved |
| `PUT /api/inventory/{productId}` | admin | `{ onHand }` |

## Orders

| Request | Access | Notes |
|---|---|---|
| `POST /api/orders` | signed in | needs `Idempotency-Key`, answers 202 |
| `GET /api/orders` | signed in | own orders |
| `GET /api/orders/{id}` | owner or admin | lines, timeline and invoice |
| `POST /api/orders/{id}/cancel` | owner | while it waits for payment |
| `GET /api/orders/overview` | admin | totals and latest orders |

```http
POST /api/orders
Idempotency-Key: 4e1c2f0a-6d0b-4b52-9d7e-0f3a5b1c8d21

{
  "items": [{ "productId": "5e1f0000-0000-4000-8000-000000000013", "quantity": 1 }],
  "address": {
    "name": "Demo Customer", "line1": "1 Harbour Street",
    "city": "Lisbon", "postcode": "1100-001", "country": "Portugal"
  }
}
```

Prices are never taken from the request. The order service reads them from the catalogue.

## Payments

| Request | Access | Notes |
|---|---|---|
| `GET /api/payments/{orderId}` | owner | status, tries left, attempts |
| `POST /api/payments/{orderId}` | owner | needs `Idempotency-Key`, `{ cardToken }` |

Test cards: `tok_visa`, `tok_mastercard`, `tok_declined`, `tok_no_funds`. Three declines end the order.

## Notifications

| Request | Access |
|---|---|
| `GET /api/notifications` | signed in |
| `POST /api/notifications/read` | signed in |

## Errors

Errors are [problem details](https://www.rfc-editor.org/rfc/rfc9457) with a `code` for programs and a
`detail` for people. Validation errors also have `fields`.

```json
{ "status": 409, "code": "already_paid", "detail": "This order is already paid" }
```

| Status | When |
|---|---|
| 400 | the request is malformed or a field is invalid |
| 401, 403 | not signed in, or not allowed |
| 404 | not there, or not yours |
| 409 | the state does not allow it, such as paying twice |
| 422 | understood but refused, such as an unknown card |
| 429 | too many requests |
| 503 | a service behind the gateway is down |
