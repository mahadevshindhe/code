package com.examples.codesmells.couplers.inappropriateintimacy.before;

import java.util.ArrayList;
import java.util.List;

public class Student {
    public final String name;
    public final List<Course> courses = new ArrayList<>();
    public int creditsTaken;

    public Student(String name) {
        this.name = name;
    }

    public void dropCourse(Course c) {
        courses.remove(c);
        creditsTaken -= 5;
        c.students.remove(this);      // reaches into Course
        c.seatsLeft++;                // and changes its seat count
    }
}
