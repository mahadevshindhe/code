# Lab 02 – SQL and Advanced Querying (topics 11–22)

Docs: [02-sql-advanced-querying.md](../../docs/02-sql-advanced-querying.md)

Queries run against the seeded `shop` data. Statements that write use the scratch schema `lab02`.
Run the reference answers with:
`docker compose exec -T mysql mysql -uroot -proot -t shop < lab-02-sql-querying/solutions.sql`

## Exercises

**2.1 CRUD (topic 11).** In `lab02.inventory(sku PK, qty)`:
- a. Insert three rows in one statement.
- b. Upsert one existing and one new SKU, adding to `qty`. Use the row-alias syntax, not `VALUES()`.
- c. Decrement stock safely with a guarded `UPDATE`, so it can never go negative. How does the caller know whether it worked?
- d. Delete rows in batches of 2 with `LIMIT`.

**2.2 Filtering and grouping (topic 12).** Find the revenue per country for 2026 from non-cancelled orders, keeping only countries above 1,000,000, highest first. Then rewrite `WHERE YEAR(created_at) = 2026` into a sargable range.

**2.3 Joins (topic 13).**
- a. Customers who have never ordered (anti-join; add a customer with no orders first).
- b. For every customer in country `JP`, count their `PAID` orders, including customers with zero. Watch where the status filter goes.
- c. Employees with their manager's name (self-join).

**2.4 Subqueries (topic 14).** Products priced above their category's average (correlated subquery). Then the top 2 orders by total for customers 1–3, using `LATERAL`. Show why `NOT IN` with a NULL returns nothing.

**2.5 CTEs (topics 15, 16).**
- a. With CTEs, find "VIP" customers whose PAID + SHIPPED spend is in the top 1%.
- b. Recursive: the whole reporting chain under employee 2 with depth and path.
- c. Recursive: every day of November 2026 with its order count, including days with no orders.

**2.6 Window functions (topic 17).** For customer 42:
- a running total of order value, the previous order's total (`LAG`), and the rank by total;
- the top 3 products by revenue in each category (`ROW_NUMBER` over a grouped result);
- a 7-row moving average of daily revenue.

**2.7 Aggregates (topic 18).** Write a one-pass pivot of order counts per status per month, then `WITH ROLLUP` subtotals by country and status. Also check what `GROUP_CONCAT` does past `group_concat_max_len`.

**2.8 Views (topic 19).** Create `lab02.v_customer_public` that hides email, and a `WITH CHECK OPTION` view of NEW orders, then try to update a row through it so it leaves the view. Build the materialized-view alternative `lab02.mv_daily_sales` with a refresh you can run again, and an `EVENT` that refreshes it every 10 minutes.

**2.9 Stored programs (topic 20).** Write:
- a procedure `lab02.transfer(from, to, amount)` with a transaction, a guard, and `SIGNAL`;
- a deterministic function `lab02.with_tax(amount)`;
- a trigger that writes `lab02.price_history` when a product price changes.

**2.10 Temporary tables (topic 21).** Load the top-100 customer ids into a temporary table and join it. Then try to reference it twice in one query; what error do you get?

**2.11 JSON (topic 22).** Using `shop.product_attr`:
- Find products with brand `Logi` and tag `wireless`.
- Add a generated column plus an index on `brand`, and a multi-valued index on `tags`. Confirm both with `EXPLAIN`.
- Explode the tags with `JSON_TABLE`.
- Build a JSON document for order 1 with its items.
