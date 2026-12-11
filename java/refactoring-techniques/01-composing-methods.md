# 1. Composing Methods

Most problems start with methods that are too long. These techniques break them into
small, well-named pieces and remove duplication.

---

## Extract Method

**Problem:** A fragment of code can be grouped together (often has a comment above it).
**Solution:** Move it into its own method with a name that explains its purpose.

```java
// Before
void printOwing() {
    printBanner();
    // print details
    System.out.println("name: " + name);
    System.out.println("amount: " + getOutstanding());
}

// After
void printOwing() {
    printBanner();
    printDetails(getOutstanding());
}

private void printDetails(double outstanding) {
    System.out.println("name: " + name);
    System.out.println("amount: " + outstanding);
}
```
IntelliJ: `Ctrl+Alt+M`.

---

## Inline Method

**Problem:** A method body is as clear as its name.
**Solution:** Replace calls with the body and delete the method.

```java
// Before
int getRating() { return moreThanFiveLateDeliveries() ? 2 : 1; }
boolean moreThanFiveLateDeliveries() { return lateDeliveries > 5; }

// After
int getRating() { return lateDeliveries > 5 ? 2 : 1; }
```
Don't inline methods that subclasses override.

---

## Extract Variable

**Problem:** An expression is hard to understand.
**Solution:** Put parts of it into well-named local variables.

```java
// Before
if (platform.toUpperCase().contains("MAC") &&
    browser.toUpperCase().contains("IE") && resize > 0) { ... }

// After
final boolean isMacOs     = platform.toUpperCase().contains("MAC");
final boolean isIE        = browser.toUpperCase().contains("IE");
final boolean wasResized  = resize > 0;
if (isMacOs && isIE && wasResized) { ... }
```
IntelliJ: `Ctrl+Alt+V`.

---

## Inline Temp

**Problem:** A temp variable just holds a simple expression result and adds nothing.
**Solution:** Replace the variable with the expression.

```java
// Before
double basePrice = order.basePrice();
return basePrice > 1000;

// After
return order.basePrice() > 1000;
```

---

## Replace Temp with Query

**Problem:** A local variable stores an expression result used later in the method.
**Solution:** Move the expression into a method and call it. Enables further Extract Method.

```java
// Before
double calculateTotal() {
    double basePrice = quantity * itemPrice;
    return basePrice > 1000 ? basePrice * 0.95 : basePrice * 0.98;
}

// After
double calculateTotal() {
    return basePrice() > 1000 ? basePrice() * 0.95 : basePrice() * 0.98;
}
private double basePrice() { return quantity * itemPrice; }
```
Only for side-effect-free, cheap expressions.

---

## Split Temporary Variable

**Problem:** One local variable is reused for different purposes.
**Solution:** Use a separate (ideally `final`) variable for each purpose.

```java
// Before
double temp = 2 * (height + width);
System.out.println(temp);
temp = height * width;
System.out.println(temp);

// After
final double perimeter = 2 * (height + width);
System.out.println(perimeter);
final double area = height * width;
System.out.println(area);
```

---

## Remove Assignments to Parameters

**Problem:** A method assigns a new value to a parameter.
**Solution:** Use a local variable instead. (Tip: mark parameters `final`.)

```java
// Before
int discount(int inputVal, int quantity) {
    if (quantity > 50) inputVal -= 2;
    return inputVal;
}

// After
int discount(final int inputVal, final int quantity) {
    int result = inputVal;
    if (quantity > 50) result -= 2;
    return result;
}
```

---

## Replace Method with Method Object

**Problem:** A long method whose local variables are so intertwined that Extract Method is impossible.
**Solution:** Turn the method into its own class; locals become fields; then split freely.

```java
// Before
class Order {
    double price() {
        double primaryBasePrice, secondaryBasePrice, tertiaryBasePrice;
        // long computation using all of them
    }
}

// After
class Order {
    double price() { return new PriceCalculator(this).compute(); }
}

class PriceCalculator {
    private final Order order;
    private double primaryBasePrice, secondaryBasePrice, tertiaryBasePrice;
    PriceCalculator(Order order) { this.order = order; }
    double compute() { /* now split into small private methods */ }
}
```

---

## Substitute Algorithm

**Problem:** You want to replace an algorithm with a clearer one.
**Solution:** Replace the method body with the new algorithm.

```java
// Before
String foundPerson(String[] people) {
    for (String p : people) {
        if (p.equals("Don"))  return "Don";
        if (p.equals("John")) return "John";
        if (p.equals("Kent")) return "Kent";
    }
    return "";
}

// After
String foundPerson(String[] people) {
    List<String> candidates = List.of("Don", "John", "Kent");
    return Arrays.stream(people).filter(candidates::contains).findFirst().orElse("");
}
```
Make sure tests cover the old behavior before swapping.
