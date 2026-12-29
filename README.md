# Product inventory

Imports products from an Excel file and shows them in a dashboard with their stock age. The table can be searched,
filtered by every column, sorted and paged, and entries can be edited or deleted, also in bulk.

- Backend: Java 27, Spring Boot 4.2, Apache POI, PostgreSQL 18
- Frontend: Angular 22, served by nginx, which also proxies `/api` to the backend

![Dashboard with the summary cards and the product table](docs/screenshots/dashboard.png)

## Run

You need Docker with Compose. The first build downloads all dependencies and takes a few minutes.

```sh
docker compose up --build
```

Open http://localhost:4200 and use **Import Data**. Three files to try are in `samples/`:

- `inventory-valid.xlsx`: 32 rows, some with formulas
- `inventory-with-errors.xlsx`: 3 good rows, 1 duplicate and 4 invalid rows
- `inventory-10000.xlsx`: 10,000 generated rows, to try the filters and the performance

Data is kept in a Docker volume. `docker compose down -v` stops the application and deletes the data.

Optional settings, as environment variables or in a `.env` file:

| Variable | Default | Meaning |
| --- | --- | --- |
| `APP_PORT` | `4200` | Port of the web application |
| `APP_TIME_ZONE` | `UTC` | Time zone that decides what "today" is, for example `Asia/Kolkata` |
| `APP_AMBIGUOUS_DATE_ORDER` | `MONTH_FIRST` | `MONTH_FIRST` or `DAY_FIRST`, see [Dates](#dates) |
| `DB_PASSWORD` | `inventory` | Database password; it is fixed when the volume is first created |

## Deploy to Render

`render.yaml` describes a free web service and a free PostgreSQL database. In the Render dashboard, create a new
Blueprint from this repository. It uses `Dockerfile.render`, which puts the Angular app and the API in one container.

Limits of the free plan: the service sleeps after 15 minutes without visitors and needs a minute or two to wake up, large
imports are slow, and the database expires after 30 days. The app has no login, so use sample data only.

## Screenshots

Two active filters, and the filter that every column has in its header:

![Table filtered by category and stock age with the unit price filter open](docs/screenshots/filters.png)

An import that skips a duplicate and four invalid rows, and says why:

![Import report listing each skipped row with its column and problem](docs/screenshots/import-report.png)

On a phone, each product becomes a card:

<p>
  <img src="docs/screenshots/mobile-summary.png" width="300" alt="Summary cards on a phone">
  <img src="docs/screenshots/mobile-products.png" width="300" alt="Products as cards on a phone">
</p>

## Import rules

The first sheet of an `.xlsx` or `.xls` file (up to 10 MB) is read. Its first filled row must contain the headers
Product SKU, Product Name, Category, Purchase Date, Unit Price and Quantity. Their order and letter case do not matter,
and other columns are ignored.

- **File problems** reject the whole file: not an Excel file, password protected, empty, or missing columns.
- **Row problems** skip only that row. Valid rows are stored, and the result lists every problem with its row and column.
- **Duplicates** have the same Product SKU and Purchase Date as an earlier row of the file or a stored entry. The first
  one is kept. A unique constraint in the database enforces this, also for simultaneous imports.
- **Formulas** are evaluated on the server. A formula that results in an error (`#DIV/0!`, `#REF!`, a circular
  reference) or that Apache POI does not support is reported as a row problem.
- **Values**: every column is required. Prices are rounded to 2 decimals and cannot be negative. Quantities are whole
  numbers from 0. Purchase dates cannot be in the future.

### Dates

Purchase Date is text, so several formats are accepted: `2024-03-25`, `25/03/2024`, `03/25/2024`, `25 Mar 2024`,
`March 25, 2024` and real Excel dates. A date such as `03/04/2024` is ambiguous. The other dates in the file usually
show which order it uses. If they do not, `APP_AMBIGUOUS_DATE_ORDER` applies and the import result says so.

## Search, filters and editing

- **Search** looks in SKU, name and category. Every word has to occur; upper and lower case are the same.
- **Column filters** open from the funnel in each header, or all together with **Filters**. An entry has to meet all of
  them. Both ends of a range are included.
- **Selection** is kept while you page and starts again when the filter changes. "Select all" covers every matching
  entry, not only the page.
- **Deleting** asks first and cannot be undone.
- **Editing** follows the same rules as an import. If someone else changed the entry in the meantime, or another entry
  has the same SKU and purchase date, nothing is saved and the form says why.

## Assumptions

- Total products counts distinct SKUs. The number of entries (SKU + purchase date) is shown next to it.
- Average stock age is the average over entries, not weighted by quantity.
- Prices are shown in US dollars, because the file format does not name a currency.

## API

| Request | Description |
| --- | --- |
| `GET /api/products?page=0&size=10&sort=purchaseDate&direction=desc` | One page of entries. `sort` is `sku`, `name`, `category`, `purchaseDate`, `unitPrice`, `quantity` or `stockAgeDays` |
| `GET /api/products?search=lamp&category=Home&maxPrice=50&minAge=90` | The same, filtered. See `ProductFilter` for all conditions; repeat `category` for several |
| `GET /api/products/categories` | Every category with its number of entries |
| `PUT /api/products/{id}` | Replaces the values of an entry. `version` must be the one that was read |
| `POST /api/products/delete` | Deletes `{"ids": [1, 2]}` or everything that matches `{"filter": {"category": ["Home"]}}` |
| `GET /api/products/summary` | Totals for the summary card |
| `POST /api/products/import` | Multipart upload with the part `file` |

Errors are returned as problem details (RFC 9457).

## Backend structure

The code is packaged by layer under `com.example.inventory`: `controller`, `service`, `repository`, `model`, `dto` and
`exception`. The Excel parsing is in `service.excel`.

## Tests

Backend, with JDK 27, Maven and a running Docker (the API tests start a PostgreSQL container):

```sh
cd backend && mvn test
```

Frontend, with Node.js 24:

```sh
cd frontend && npm ci && npm test -- --watch=false
```
