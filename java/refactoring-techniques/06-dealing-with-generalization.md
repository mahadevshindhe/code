# 6. Dealing with Generalization

Move functionality along the inheritance hierarchy, create new classes/interfaces,
and swap inheritance for delegation (and back).

---

## Pull Up Field

**Problem:** Two subclasses have the same field.
**Solution:** Move it to the superclass.

```java
// Before
class Salesman extends Employee { protected String name; }
class Engineer extends Employee { protected String name; }

// After
class Employee { protected String name; }
```

---

## Pull Up Method

**Problem:** Subclasses have methods doing the same thing.
**Solution:** Make them identical, then move to the superclass.

```java
// Before
class Salesman extends Employee { String getName() { return name; } }
class Engineer extends Employee { String getName() { return name; } }

// After
class Employee { String getName() { return name; } }
```

---

## Pull Up Constructor Body

**Problem:** Subclass constructors share mostly identical code.
**Solution:** Move the common part into a superclass constructor and call `super(...)`.

```java
// Before
class Manager extends Employee {
    Manager(String name, String id, int grade) {
        this.name = name; this.id = id; this.grade = grade;
    }
}

// After
class Employee {
    protected Employee(String name, String id) { this.name = name; this.id = id; }
}
class Manager extends Employee {
    Manager(String name, String id, int grade) { super(name, id); this.grade = grade; }
}
```

---

## Push Down Method

**Problem:** A superclass method is relevant only to some subclasses.
**Solution:** Move it into those subclasses.

```java
// Before
class Employee { int getQuota() { ... } }

// After
class Salesman extends Employee { int getQuota() { ... } }
```

---

## Push Down Field

**Problem:** A superclass field is used only by some subclasses.
**Solution:** Move it into those subclasses.

---

## Extract Subclass

**Problem:** A class has features used only in some instances.
**Solution:** Create a subclass for those cases.

```java
// Before
class JobItem {
    boolean isLabor; Employee employee;     // only meaningful when isLabor == true
    double unitPrice() { return isLabor ? employee.getRate() : unitPrice; }
}

// After
class JobItem      { double unitPrice() { return unitPrice; } }
class LaborItem extends JobItem {
    Employee employee;
    @Override double unitPrice() { return employee.getRate(); }
}
```

---

## Extract Superclass

**Problem:** Two classes share common fields and methods.
**Solution:** Create a shared superclass and move the common parts there.

```java
// Before
class Department { String getName(); double getTotalAnnualCost(); int getHeadCount(); }
class Employee   { String getName(); double getAnnualCost();      String getId(); }

// After
abstract class Party {
    protected String name;
    String getName() { return name; }
    abstract double getAnnualCost();
}
class Department extends Party { ... }
class Employee   extends Party { ... }
```
Java has single inheritance — if the class already extends something, use Extract Interface instead.

---

## Extract Interface

**Problem:** Several clients use the same subset of a class's methods, or two classes share part of their interface.
**Solution:** Move that subset into an interface.

```java
interface Billable {
    double getRate();
    boolean hasSpecialSkill();
}
class Employee implements Billable { ... }
class Contractor implements Billable { ... }

double charge(Billable b, int days) { return b.getRate() * days; }
```
Good for testability (mock the interface) and dependency inversion. Use `default` methods to share behavior.

---

## Collapse Hierarchy

**Problem:** A subclass is practically the same as its superclass.
**Solution:** Merge them into one class.

---

## Form Template Method

**Problem:** Subclasses implement algorithms with the same steps in the same order, differing in details.
**Solution:** Move the algorithm skeleton to the superclass; subclasses override only the varying steps.

```java
abstract class Statement {
    // template method: final so the order can't be changed
    public final String value(Customer c) {
        StringBuilder sb = new StringBuilder(header(c));
        for (Rental r : c.getRentals()) sb.append(eachRental(r));
        sb.append(footer(c));
        return sb.toString();
    }
    protected abstract String header(Customer c);
    protected abstract String eachRental(Rental r);
    protected abstract String footer(Customer c);
}
class TextStatement extends Statement { /* plain-text steps */ }
class HtmlStatement extends Statement { /* HTML steps */ }
```
See the Template Method pattern in `../design-patterns`.

---

## Replace Inheritance with Delegation

**Problem:** A subclass uses only part of the superclass, or inherits methods that make no sense (Refused Bequest).
**Solution:** Hold the former superclass in a field and delegate. *"Favor composition over inheritance."*

```java
// Before — a Stack is NOT a Vector, but inherits add(int, E), remove(int) ...
class MyStack<E> extends Vector<E> {
    void push(E e) { addElement(e); }
    E pop() { E e = lastElement(); removeElementAt(size() - 1); return e; }
}

// After
class MyStack<E> {
    private final Deque<E> elements = new ArrayDeque<>();
    void push(E e)  { elements.push(e); }
    E pop()         { return elements.pop(); }
    int size()      { return elements.size(); }
    boolean isEmpty() { return elements.isEmpty(); }
}
```

---

## Replace Delegation with Inheritance

**Problem:** A class has many simple methods that delegate to *all* methods of another class.
**Solution:** Make it a subclass of that class instead.
Only when it is a true *is-a* relationship and the delegate isn't shared with other objects;
otherwise prefer the delegation (or Remove Middle Man).
