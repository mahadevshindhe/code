# 3. Organizing Data

Replace primitives with meaningful objects, encapsulate state and simplify associations.

---

## Self Encapsulate Field

**Problem:** You access a private field directly inside the class.
**Solution:** Use a getter/setter even internally — lets subclasses override access (lazy init, validation).

```java
// Before
boolean includes(int arg) { return arg >= low && arg <= high; }

// After
boolean includes(int arg) { return arg >= getLow() && arg <= getHigh(); }
protected int getLow()  { return low; }
protected int getHigh() { return high; }
```

---

## Replace Data Value with Object

**Problem:** A field holds a primitive that has grown behavior (Primitive Obsession).
**Solution:** Make it a class.

```java
// Before
class Order { String customer; }

// After
record Customer(String name) { }
class Order { Customer customer; }
```

---

## Change Value to Reference

**Problem:** Many equal copies of the same object, but you need one shared instance (changes must be seen everywhere).
**Solution:** Replace the copies with a single instance from a registry/repository.

```java
// Before
Order order = new Order(new Customer("Alice"));

// After
Order order = new Order(customerRepository.findByName("Alice"));
```

---

## Change Reference to Value

**Problem:** A reference object is small and rarely changes; managing its lifecycle is overkill.
**Solution:** Make it an immutable value object with `equals`/`hashCode`.

```java
// Java 16+: a record is a ready-made value object
record Currency(String code) { }
new Currency("USD").equals(new Currency("USD")); // true
```

---

## Replace Array with Object

**Problem:** An array holds elements of different meaning (`row[0]` = name, `row[1]` = wins).
**Solution:** Replace with an object with named fields.

```java
// Before
String[] row = new String[2];
row[0] = "Liverpool"; row[1] = "15";

// After
record Performance(String name, int wins) { }
Performance row = new Performance("Liverpool", 15);
```

---

## Duplicate Observed Data

**Problem:** Domain data lives inside a GUI/presentation class.
**Solution:** Move the data to a domain class and keep them in sync via Observer (listeners, property change events). In modern apps: separate model from view (MVC/MVVM).

---

## Change Unidirectional Association to Bidirectional

**Problem:** Two classes need each other but only one has a link.
**Solution:** Add the back-pointer; let one side own the update.

```java
class Customer {
    private final Set<Order> orders = new HashSet<>();
    void addOrder(Order o) { o.setCustomer(this); }        // delegates to owner
    Set<Order> friendOrders() { return orders; }           // package-private helper
}
class Order {
    private Customer customer;
    void setCustomer(Customer c) {
        if (customer != null) customer.friendOrders().remove(this);
        customer = c;
        if (customer != null) customer.friendOrders().add(this);
    }
}
```
JPA: `@OneToMany(mappedBy = "customer")` + `@ManyToOne` — keep both sides in sync.

---

## Change Bidirectional Association to Unidirectional

**Problem:** A two-way link exists but one side doesn't need it.
**Solution:** Remove the unused direction — simpler code, fewer memory leaks, easier serialization (no JSON cycles).

---

## Replace Magic Number with Symbolic Constant

**Problem:** Code uses a literal with special meaning.
**Solution:** Name it.

```java
// Before
double potentialEnergy(double mass, double height) { return mass * height * 9.81; }

// After
static final double GRAVITATIONAL_CONSTANT = 9.81;
double potentialEnergy(double mass, double height) { return mass * height * GRAVITATIONAL_CONSTANT; }
```
For a set of related values, use an `enum`.

---

## Encapsulate Field

**Problem:** A field is `public`.
**Solution:** Make it `private` and add accessors.

```java
// Before
public String name;

// After
private String name;
public String getName() { return name; }
public void setName(String name) { this.name = name; }
```

---

## Encapsulate Collection

**Problem:** A getter returns the internal mutable collection; callers can modify it.
**Solution:** Return an unmodifiable view and provide add/remove methods.

```java
class Person {
    private final List<Course> courses = new ArrayList<>();
    public List<Course> getCourses() { return Collections.unmodifiableList(courses); }
    public void addCourse(Course c)    { courses.add(c); }
    public void removeCourse(Course c) { courses.remove(c); }
}
```

---

## Replace Type Code with Class

**Problem:** A field holds a type code (`int`/`String`) that doesn't affect behavior.
**Solution:** Use an `enum` — the compiler then checks valid values.

```java
// Before
public static final int O = 0, A = 1, B = 2, AB = 3;
private int bloodGroup;

// After
enum BloodGroup { O, A, B, AB }
private BloodGroup bloodGroup;
```

---

## Replace Type Code with Subclasses

**Problem:** A type code directly drives behavior (`if (type == ENGINEER) ...`) and never changes after creation.
**Solution:** Create a subclass per type and move the behavior into it.

```java
// Before
class Employee { int type; double pay() { switch (type) { ... } } }

// After
abstract class Employee { abstract double pay(); }
class Engineer extends Employee { double pay() { ... } }
class Manager  extends Employee { double pay() { ... } }
```
Java 17+: consider a `sealed interface` hierarchy.

---

## Replace Type Code with State/Strategy

**Problem:** Type code affects behavior, but the type can change at runtime or you can't subclass.
**Solution:** Replace the code with a state/strategy object you can swap.

```java
interface EmployeeType { double pay(Employee e); }
class EngineerType implements EmployeeType { public double pay(Employee e) { return e.salary(); } }
class ManagerType  implements EmployeeType { public double pay(Employee e) { return e.salary() + e.bonus(); } }

class Employee {
    private EmployeeType type;                     // can change at runtime (promotion)
    void setType(EmployeeType t) { this.type = t; }
    double pay() { return type.pay(this); }
}
```

---

## Replace Subclass with Fields

**Problem:** Subclasses differ only in methods returning constants.
**Solution:** Replace the methods with fields in the parent and delete the subclasses.

```java
// Before
abstract class Person { abstract char getCode(); }
class Male   extends Person { char getCode() { return 'M'; } }
class Female extends Person { char getCode() { return 'F'; } }

// After
class Person {
    private final char code;
    private Person(char code) { this.code = code; }
    static Person male()   { return new Person('M'); }
    static Person female() { return new Person('F'); }
    char getCode() { return code; }
}
```
