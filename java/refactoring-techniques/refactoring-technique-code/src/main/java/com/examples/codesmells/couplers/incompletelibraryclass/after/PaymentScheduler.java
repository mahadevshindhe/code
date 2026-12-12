package com.examples.codesmells.couplers.incompletelibraryclass.after;

import java.time.LocalDate;

public class PaymentScheduler {

    public LocalDate dueDate(LocalDate invoiceDate, int businessDays) {
        return new BusinessDate(invoiceDate).plusBusinessDays(businessDays).date();
    }

    public LocalDate nextPaymentRun(LocalDate today) {
        return new BusinessDate(today).nextBusinessDay().date();
    }
}
