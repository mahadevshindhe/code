package com.examples.codesmells.couplers.inappropriateintimacy.after;

import java.util.ArrayList;
import java.util.List;

/**
 * Fix: Encapsulate Field, then Change Bidirectional Association to Unidirectional. Course alone owns
 * enrolment and its rules. Student keeps none of the same data, so there is nothing to keep in sync.
 * Credits are calculated by asking, not stored in two places.
 */
public class Course {
    public static final int CREDITS = 5;

    private final String title;
    private final int capacity;
    private final List<Student> students = new ArrayList<>();

    public Course(String title, int capacity) {
        this.title = title;
        this.capacity = capacity;
    }

    public void enroll(Student s) {
        if (students.contains(s)) {
            throw new IllegalStateException(s.name() + " already enrolled in " + title);
        }
        if (seatsLeft() == 0) {
            throw new IllegalStateException(title + " is full");
        }
        students.add(s);
    }

    public void drop(Student s) {
        students.remove(s);
    }

    public boolean isEnrolled(Student s) {
        return students.contains(s);
    }

    public int seatsLeft() {
        return capacity - students.size();
    }

    public String title() {
        return title;
    }
}
