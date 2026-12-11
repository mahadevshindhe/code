# 5. Simplifying Method Calls

Make interfaces between classes simpler and easier to understand.

---

## Rename Method

**Problem:** The name doesn't explain what the method does.
**Solution:** Rename it. (IntelliJ: `Shift+F6` updates all callers.)

```java
// Before
String getsnm();
// After
String getSecondName();
```
For public APIs: keep the old method as `@Deprecated` delegating to the new one during migration.

---

## Add Parameter

**Problem:** A method lacks data it needs.
**Solution:** Add a parameter. Consider first whether the method can get the data itself, or whether Introduce Parameter Object fits better.

---

## Remove Parameter

**Problem:** A parameter isn't used.
**Solution:** Remove it. (Check overrides in subclasses first.)

---

## Separate Query from Modifier

**Problem:** A method returns a value *and* changes state.
**Solution:** Split into a query (no side effects) and a modifier (Command–Query Separation).

```java
// Before
String getTotalAndSetReady() { ready = true; return total(); }

// After
String getTotal() { return total(); }
void setReady()   { ready = true; }
```

---

## Parameterize Method

**Problem:** Several methods do similar things with different literal values.
**Solution:** Merge them into one method with a parameter.

```java
// Before
void fivePercentRaise() { salary *= 1.05; }
void tenPercentRaise()  { salary *= 1.10; }

// After
void raise(double percentage) { salary *= (1 + percentage / 100); }
```

---

## Replace Parameter with Explicit Methods

**Problem:** A method branches on a parameter value to do totally different things.
**Solution:** Create a separate method per branch. (Opposite of Parameterize Method.)

```java
// Before
void setValue(String name, int value) {
    if (name.equals("height")) height = value;
    else if (name.equals("width")) width = value;
}

// After
void setHeight(int arg) { height = arg; }
void setWidth(int arg)  { width = arg; }
```

---

## Preserve Whole Object

**Problem:** You pull several values out of an object and pass them separately.
**Solution:** Pass the whole object.

```java
// Before
int low  = daysTempRange.getLow();
int high = daysTempRange.getHigh();
boolean ok = plan.withinRange(low, high);

// After
boolean ok = plan.withinRange(daysTempRange);
```
Trade-off: creates a dependency on that object's type.

---

## Replace Parameter with Method Call

**Problem:** The caller computes a value and passes it, but the callee could compute it itself.
**Solution:** Let the callee call the method directly; drop the parameter.

```java
// Before
int basePrice = quantity * itemPrice;
double seasonDiscount = getSeasonalDiscount();
double fees = getFees();
double finalPrice = discountedPrice(basePrice, seasonDiscount, fees);

// After
int basePrice = quantity * itemPrice;
double finalPrice = discountedPrice(basePrice);   // calls getSeasonalDiscount()/getFees() inside
```

---

## Introduce Parameter Object

**Problem:** The same group of parameters appears in several methods (Data Clumps).
**Solution:** Replace them with an object.

```java
// Before
double amountInvoicedIn(LocalDate start, LocalDate end);
double amountReceivedIn(LocalDate start, LocalDate end);

// After
record DateRange(LocalDate start, LocalDate end) {
    boolean includes(LocalDate d) { return !d.isBefore(start) && !d.isAfter(end); }
}
double amountInvoicedIn(DateRange range);
double amountReceivedIn(DateRange range);
```
Behavior tends to move into the new object over time (`includes`).

---

## Remove Setting Method

**Problem:** A field should be set only at creation.
**Solution:** Remove the setter, set it in the constructor, make it `final`.

```java
// Before
class Account { private String id; void setId(String id) { this.id = id; } }

// After
class Account {
    private final String id;
    Account(String id) { this.id = id; }
}
```

---

## Hide Method

**Problem:** A method isn't used outside its class (or hierarchy).
**Solution:** Reduce visibility to `private` / `protected` / package-private.

---

## Replace Constructor with Factory Method

**Problem:** A constructor does more than set fields, or must return a subclass / cached instance.
**Solution:** Use a static factory method and make the constructor private.

```java
// Before
Employee e = new Employee(ENGINEER);

// After
class Employee {
    static Employee create(EmployeeType type) {
        return switch (type) {
            case ENGINEER -> new Engineer();
            case MANAGER  -> new Manager();
        };
    }
    protected Employee() { }
}
```
JDK examples: `List.of()`, `Optional.of()`, `Integer.valueOf()`.

---

## Replace Error Code with Exception

**Problem:** A method returns a special value (`-1`, `null`, `false`) to signal an error.
**Solution:** Throw an exception.

```java
// Before
int withdraw(int amount) {
    if (amount > balance) return -1;
    balance -= amount;
    return 0;
}

// After
void withdraw(int amount) {
    if (amount > balance) throw new InsufficientFundsException(amount, balance);
    balance -= amount;
}
```
Prefer unchecked exceptions for programming errors; checked ones only when callers can realistically recover.

---

## Replace Exception with Test

**Problem:** You throw/catch an exception where a simple check would do.
**Solution:** Test the condition first. Exceptions are for exceptional cases, not control flow.

```java
// Before
double getValueForPeriod(int periodNumber) {
    try { return values[periodNumber]; }
    catch (ArrayIndexOutOfBoundsException e) { return 0; }
}

// After
double getValueForPeriod(int periodNumber) {
    if (periodNumber >= values.length) return 0;
    return values[periodNumber];
}
```
