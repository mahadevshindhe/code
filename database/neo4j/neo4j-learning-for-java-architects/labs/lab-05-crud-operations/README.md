# Lab 05: CRUD Operations

**Goal:** map nodes with Spring Data Neo4j, implement create, read, update and delete, and see the Cypher behind each call.
**Time:** 60 minutes. **Prerequisite:** Lab 04 (the app runs).

## Code to read

| Layer | File |
|---|---|
| Node entities | `domain/Customer.java`, `domain/Address.java` |
| Repository | `repository/CustomerRepository.java` |
| Service (transactions) | `service/CustomerService.java` |
| DTOs | `dto/CustomerDtos.java` |
| REST | `web/CustomerController.java` |
| Errors | `exception/GlobalExceptionHandler.java` |

All paths are under `spring-boot-project/src/main/java/com/learning/neo4j/crm/`.

### Key mapping annotations

```java
@Node("Customer")
public class Customer {
    @Id @GeneratedValue(UUIDStringGenerator.class) private String id;   // business id, not Neo4j's internal id
    @Version private Long version;                                      // optimistic locking
    @Relationship(type = "LIVES_AT", direction = OUTGOING) private Address address;
}
```

Why `UUIDStringGenerator`, and not Neo4j's internal `elementId`? Internal ids can be **reused after deletion** and change during store copies. Never expose them in APIs.

## Exercise the API (PowerShell)

```powershell
$base = "http://localhost:8080/api/customers"

# CREATE
$body = @{ name = "Zoe"; email = "zoe@example.com"; address = @{ street = "1 High St"; city = "Leeds"; country = "UK" } } | ConvertTo-Json
$zoe = Invoke-RestMethod -Method Post -Uri $base -Body $body -ContentType "application/json"
$zoe

# READ
Invoke-RestMethod "$base/$($zoe.id)"
Invoke-RestMethod "${base}?page=0&size=3"     # ${} needed: '?' is a valid variable-name character in PowerShell

# UPDATE
$upd = @{ name = "Zoe Q"; email = "zoe@example.com"; address = @{ street = "2 High St"; city = "York"; country = "UK" } } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "$base/$($zoe.id)" -Body $upd -ContentType "application/json"

# DELETE (204), then READ again: 404 with a problem-detail body
Invoke-RestMethod -Method Delete -Uri "$base/$($zoe.id)"
try { Invoke-RestMethod "$base/$($zoe.id)" } catch { $_.ErrorDetails.Message }
```

Expected `404` body:

```json
{ "type": "about:blank", "title": "Not Found", "status": 404, "detail": "Customer not found: 7f0c...", "instance": "/api/customers/7f0c..." }
```

Try a **duplicate email** (`alice@example.com`). You get `409 Conflict`, because the uniqueness constraint `customer_email` rejects the write and Spring translates the error into `DataIntegrityViolationException`.

## See the generated Cypher

Set this in `application.yml` and restart:

```yaml
logging.level.org.springframework.data.neo4j.cypher: DEBUG
```

Then compare the logged statements with the hand-written equivalents in [crud-equivalents.cypher](crud-equivalents.cypher), and run that file:

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /labs/lab-05-crud-operations/crud-equivalents.cypher
```

Expected update result: `"Zoe Q", 1, "York"`. The version went from 0 to 1.

## Design notes

- **Entities never leave the service layer.** Controllers return DTO records. This avoids lazy-loading surprises and accidental exposure of graph internals.
- **SDN only manages mapped relationship types.** `Customer` does not map `FRIEND_OF` or `PLACED`, so saving a customer never touches those relationships. This is deliberate, and `CustomerRepositoryIT.savingCustomerKeepsUnmappedRelationships` proves it.
- **Seed data sets `version: 0`.** With `@Version`, a node without a version would look "new" to SDN, and an update would try to `CREATE` it again.

## Checkpoint

- [ ] All five CRUD calls work; duplicate email returns 409
- [ ] You saw the SDN-generated Cypher in the log
