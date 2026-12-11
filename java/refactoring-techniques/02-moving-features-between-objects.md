# 2. Moving Features between Objects

Decide where responsibilities belong and move fields/methods there safely.

---

## Move Method

**Problem:** A method uses another class more than its own (Feature Envy).
**Solution:** Move it to that class; leave a delegating call or update callers.

```java
// Before
class Account {
    AccountType type; int daysOverdrawn;
    double overdraftCharge() {
        if (type.isPremium()) { ... } else return daysOverdrawn * 1.75;
    }
}

// After
class AccountType {
    double overdraftCharge(int daysOverdrawn) {
        if (isPremium()) { ... } else return daysOverdrawn * 1.75;
    }
}
class Account {
    double overdraftCharge() { return type.overdraftCharge(daysOverdrawn); }
}
```
IntelliJ: `F6`.

---

## Move Field

**Problem:** A field is used more by another class than by its own.
**Solution:** Create the field in the target class and redirect all users.

```java
// Before
class Account { private double interestRate; AccountType type; }

// After
class AccountType { private double interestRate; double getInterestRate() { return interestRate; } }
class Account   { AccountType type; double interestRate() { return type.getInterestRate(); } }
```

---

## Extract Class

**Problem:** One class does the work of two.
**Solution:** Create a new class and move the related fields and methods into it.

```java
// Before
class Person {
    String name;
    String officeAreaCode;
    String officeNumber;
    String getTelephoneNumber() { return "(" + officeAreaCode + ") " + officeNumber; }
}

// After
class Person {
    String name;
    final TelephoneNumber officeTelephone = new TelephoneNumber();
    String getTelephoneNumber() { return officeTelephone.toString(); }
}

class TelephoneNumber {
    String areaCode, number;
    @Override public String toString() { return "(" + areaCode + ") " + number; }
}
```
With Java 16+, small value classes like this are good candidates for `record`.

---

## Inline Class

**Problem:** A class does almost nothing (Lazy Class).
**Solution:** Move all its features into another class and delete it. (Opposite of Extract Class.)

---

## Hide Delegate

**Problem:** The client calls `a.getB().doX()` — it knows too much about the object graph.
**Solution:** Add a delegating method on the server to hide the chain.

```java
// Before
Person manager = john.getDepartment().getManager();

// After
class Person {
    Person getManager() { return department.getManager(); }
}
Person manager = john.getManager();
```
Fixes *Message Chains*. Apply with moderation — too much creates a Middle Man.

---

## Remove Middle Man

**Problem:** A class has too many methods that simply delegate.
**Solution:** Let the client call the delegate directly. (Opposite of Hide Delegate.)

```java
// Before
class Person { Person getManager() { return department.getManager(); } /* + 20 more */ }

// After
class Person { Department getDepartment() { return department; } }
Person manager = john.getDepartment().getManager();
```

---

## Introduce Foreign Method

**Problem:** A library class lacks a method you need and you can't modify it.
**Solution:** Write the method in the client class, taking the library object as a parameter.

```java
// Before
Date nextDay = new Date(previousEnd.getYear(), previousEnd.getMonth(), previousEnd.getDate() + 1);

// After
Date nextDay = nextDay(previousEnd);

// Foreign method: should live in Date
private static Date nextDay(Date arg) {
    return new Date(arg.getYear(), arg.getMonth(), arg.getDate() + 1);
}
```
Modern Java: `LocalDate.plusDays(1)` already exists — check the library first.

---

## Introduce Local Extension

**Problem:** You need several extra methods on a library class you can't change.
**Solution:** Create a subclass or a wrapper that contains them.

```java
// Subclass approach
class MfDate extends java.util.Date {
    MfDate(long millis) { super(millis); }
    MfDate nextDay() { return new MfDate(getTime() + 86_400_000L); }
}

// Wrapper approach (works for final classes like String / LocalDate)
final class BusinessDate {
    private final LocalDate date;
    BusinessDate(LocalDate date) { this.date = date; }
    BusinessDate nextWorkingDay() { /* skip weekends */ }
    LocalDate toLocalDate() { return date; }
}
```
