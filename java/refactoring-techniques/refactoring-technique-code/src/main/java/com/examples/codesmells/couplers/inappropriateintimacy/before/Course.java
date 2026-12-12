package com.examples.codesmells.couplers.inappropriateintimacy.before;

import java.util.ArrayList;
import java.util.List;

/**
 * Smell: Inappropriate Intimacy — Course and Student change each other's internal fields directly.
 * Neither class can change how it stores its data without breaking the other, and the rules
 * (seat limit, no double enrolment) can be skipped by writing to the fields directly.
 */
public class Course {
    public final String title;
    public int seatsLeft;
    public final List<Student> students = new ArrayList<>();

    public Course(String title, int seats) {
        this.title = title;
        this.seatsLeft = seats;
    }

    public void enroll(Student s) {
        students.add(s);
        seatsLeft--;
        s.courses.add(this);          // reaches into Student
        s.creditsTaken += 5;          // and changes its bookkeeping
    }
}
