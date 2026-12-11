# 4. Simplifying Conditional Expressions

Conditionals tend to grow more complex over time. These techniques make them readable.

---

## Decompose Conditional

**Problem:** A complex `if-then-else` with dense condition and branches.
**Solution:** Extract the condition and each branch into named methods.

```java
// Before
if (date.isBefore(SUMMER_START) || date.isAfter(SUMMER_END)) {
    charge = quantity * winterRate + winterServiceCharge;
} else {
    charge = quantity * summerRate;
}

// After
charge = isSummer(date) ? summerCharge(quantity) : winterCharge(quantity);
```

---

## Consolidate Conditional Expression

**Problem:** Several conditions lead to the same result.
**Solution:** Combine them into one expression and extract it.

```java
// Before
double disabilityAmount() {
    if (seniority < 2) return 0;
    if (monthsDisabled > 12) return 0;
    if (isPartTime) return 0;
    // compute
}

// After
double disabilityAmount() {
    if (isNotEligibleForDisability()) return 0;
    // compute
}
private boolean isNotEligibleForDisability() {
    return seniority < 2 || monthsDisabled > 12 || isPartTime;
}
```

---

## Consolidate Duplicate Conditional Fragments

**Problem:** The same code appears in every branch.
**Solution:** Move it outside the conditional.

```java
// Before
if (isSpecialDeal()) { total = price * 0.95; send(); }
else                 { total = price * 0.98; send(); }

// After
total = isSpecialDeal() ? price * 0.95 : price * 0.98;
send();
```

---

## Remove Control Flag

**Problem:** A boolean variable controls loop exit.
**Solution:** Use `break`, `continue` or `return`.

```java
// Before
boolean found = false;
for (String p : people) {
    if (!found && p.equals("Don")) { sendAlert(); found = true; }
}

// After
for (String p : people) {
    if (p.equals("Don")) { sendAlert(); break; }
}
```

---

## Replace Nested Conditional with Guard Clauses

**Problem:** Deep nesting hides the normal flow.
**Solution:** Handle special cases first and return early.

```java
// Before
double getPayAmount() {
    double result;
    if (isDead) result = deadAmount();
    else {
        if (isSeparated) result = separatedAmount();
        else {
            if (isRetired) result = retiredAmount();
            else result = normalPayAmount();
        }
    }
    return result;
}

// After
double getPayAmount() {
    if (isDead)      return deadAmount();
    if (isSeparated) return separatedAmount();
    if (isRetired)   return retiredAmount();
    return normalPayAmount();
}
```

---

## Replace Conditional with Polymorphism

**Problem:** A conditional chooses behavior based on object type or a property.
**Solution:** Create subclasses/implementations and move each branch into an overriding method.

```java
// Before
double getSpeed() {
    switch (type) {
        case EUROPEAN:  return getBaseSpeed();
        case AFRICAN:   return getBaseSpeed() - getLoadFactor() * numberOfCoconuts;
        case NORWEGIAN: return isNailed ? 0 : getBaseSpeed(voltage);
        default: throw new IllegalStateException("Unknown bird");
    }
}

// After
abstract class Bird { abstract double getSpeed(); }
class European  extends Bird { double getSpeed() { return getBaseSpeed(); } }
class African   extends Bird { double getSpeed() { return getBaseSpeed() - getLoadFactor() * numberOfCoconuts; } }
class Norwegian extends Bird { double getSpeed() { return isNailed ? 0 : getBaseSpeed(voltage); } }
```
Alternative for simple cases: put the behavior on an `enum` constant (constant-specific method bodies).

---

## Introduce Null Object

**Problem:** Many `if (x == null)` checks with default behavior.
**Solution:** Return a special object implementing the default behavior.

```java
// Before
String plan = (customer == null) ? BillingPlan.basic() : customer.getPlan();

// After
class NullCustomer extends Customer {
    @Override boolean isNull() { return true; }
    @Override BillingPlan getPlan() { return BillingPlan.basic(); }
}
String plan = customer.getPlan();   // customer is never null
```
Java 8+: for return values, `Optional<Customer>` with `.map(Customer::getPlan).orElse(BillingPlan.basic())` is often simpler.

---

## Introduce Assertion

**Problem:** Code silently assumes a condition is true.
**Solution:** Make the assumption explicit with a check.

```java
// Before
double getExpenseLimit() {
    // should have either expense limit or a primary project
    return expenseLimit != NULL_EXPENSE ? expenseLimit : primaryProject.getMemberExpenseLimit();
}

// After
double getExpenseLimit() {
    assert expenseLimit != NULL_EXPENSE || primaryProject != null;   // enabled with -ea
    return expenseLimit != NULL_EXPENSE ? expenseLimit : primaryProject.getMemberExpenseLimit();
}
```
Java `assert` is disabled by default in production. For checks that must always run, use
`Objects.requireNonNull(...)` or throw `IllegalStateException`.
