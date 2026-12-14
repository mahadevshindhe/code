# Lab 01 – Foundations (topics 1–10)

Docs: [01-foundations.md](../../docs/01-foundations.md)

```bash
docker compose exec mysql mysql -uroot -proot shop          # from labs/
```

Try each exercise yourself first. Then compare with `solutions.sql`, or run the whole file:
`docker compose exec -T mysql mysql -uroot -proot -t shop < lab-01-foundations/solutions.sql`.
Everything is created in a scratch schema, `lab01`, so the lab can be re-run.

## Exercises

**1.1 Architecture (topic 1).** Show the server version, the available storage engines, the default engine, `max_connections`, and the list of current connections. Which thread is yours?

**1.2 Metadata (topics 2, 3).** Using `information_schema.tables`, list every table in `shop` with its estimated row count and data/index size in MB, largest first.

**1.3 Data types (topic 4).**
- a. Create a table with a `FLOAT` and a `DECIMAL(12,2)` column, insert `0.10` ten times, and `SUM` both columns. Explain the difference.
- b. Store `NOW()` in a `TIMESTAMP` and a `DATETIME` column with `time_zone = '+00:00'`, then read both with `time_zone = '+05:30'`. Which value moved?
- c. Store a time-ordered UUID as `BINARY(16)` and read it back as text.

**1.4 Keys and constraints (topics 5, 6).** Create `lab01.author` and `lab01.book` with a PK, an FK with `ON DELETE RESTRICT`, a `UNIQUE` ISBN, `NOT NULL`, and a `CHECK (pages > 0)`. Then show each of these failing, and note the error numbers:
duplicate ISBN · NULL title · pages = 0 · a book for a missing author · deleting an author who has books.
Finally, change the FK to `ON DELETE CASCADE` and repeat the delete.

**1.5 Normalization (topic 7).** `lab01.raw_enrollment` holds rows like
`('Asha', 'asha@uni.edu', 'Math:Dr. Rao, Physics:Dr. Iyer')`.
Name the normal forms it violates, design a 3NF schema (`student`, `course`, `enrollment`), and migrate the data **with SQL only**. Hint: use `JSON_TABLE` to split the list.

**1.6 Denormalization (topic 8).** Add `orders.item_count` in a scratch copy of 1,000 orders, back-fill it, then write a query that proves it matches `order_item`. Keep it in sync for a new item inside one transaction.

**1.7 ER modelling (topic 9).** Draw the `shop` schema as a Mermaid `erDiagram` with the cardinalities. You can preview it in any Markdown viewer that renders Mermaid. A sample answer is at the bottom of `solutions.sql`.

**1.8 SQL sub-languages (topic 10).** Prove that DDL commits implicitly: start a transaction, insert a row, run a `CREATE TABLE`, then `ROLLBACK`. Is the row still there? Then show that `SAVEPOINT` and `ROLLBACK TO` undo only part of a transaction.

## Check yourself
- Why is `utf8mb4` the only sane character set? (docs, topic 3)
- Why can `UNIQUE(email)` still allow two rows? (docs, topic 6)
- Why is `order_item.unit_price` not a 2NF violation? (docs, topic 7)
