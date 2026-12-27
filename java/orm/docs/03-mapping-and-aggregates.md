# 3. Mapping and Aggregate Design

The most important mapping decision is which associations *not* to create.

## Draw aggregates first

An **aggregate** is a group of objects that must be consistent together, changed through one root.

```text
┌─ PurchaseOrder (root) ─┐
│  OrderLine  OrderLine  │ ── customerId ──► Customer (another aggregate)
└────────────────────────┘
```

| Relationship | Map as | Cascade and orphan removal |
|---|---|---|
| Inside the aggregate | `@OneToMany` / `@ManyToOne` | yes |
| To another aggregate | an id (`Long customerId`) | never |
| Value with no identity | `@Embeddable` record | not applicable |

Referring by id prevents accidental loading across the model, stops cascades from leaking, and keeps a later service split possible. The cost is an explicit second query or a join in the read model. Keep the foreign key constraint in the database either way.

## Associations

- `@ManyToOne` and `@OneToOne` are eager by default. Set `LAZY` everywhere.
- The side **without** `mappedBy` owns the foreign key. Changing only the inverse side saves nothing.
- Expose methods such as `addLine`, not a mutable collection.
- Avoid `@ManyToMany` when the link may gain data (a date, a role). Map the link as an entity.
- Avoid collections that grow without limit. A customer's million events are a query, not a field.

## Identifiers

| Strategy | Batch inserts | Notes |
|---|---|---|
| `SEQUENCE` with `allocationSize` | yes | best default on PostgreSQL and Oracle |
| `IDENTITY` | no in Hibernate | the id exists only after the insert |
| UUID | yes | generated anywhere; prefer time-ordered values for index locality |
| Natural key | yes | only if it truly never changes |

## Inheritance

| Strategy | Read cost | Constraints | Choose when |
|---|---|---|---|
| Single table (default) | no joins | subclass columns nullable | few subclass fields, frequent polymorphic queries |
| Joined | join per subclass | full `NOT NULL` | many subclass fields, integrity matters |
| Table per class | `UNION` for polymorphic reads | full, but no foreign key to the base type | rarely |
| `@MappedSuperclass` | none | not applicable | sharing columns, no polymorphism |

Before choosing any of them, ask whether an enum plus composition would do.

## Review checklist

- [ ] Each entity belongs to exactly one aggregate
- [ ] No cascade crosses an aggregate boundary
- [ ] All to-one associations are lazy
- [ ] Enums are stored as strings, or as codes through a converter
- [ ] Money has an explicit precision and a currency

**Practise:** [Lab 03](../labs/lab-03-mapping/README.md). **More detail:** [JPA mapping](../../jpa-and-jta/02-jpa-mapping.md).
