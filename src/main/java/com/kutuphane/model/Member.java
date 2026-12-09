package com.kutuphane.model;

public class Member extends User {
    private double debt;

    public Member(int id, String username, String password, String fullName, double debt) {
        super(id, username, password, fullName, "UYE");
        this.debt = debt;
    }

    public double getDebt() {
        return debt;
    }

    public void setDebt(double debt) {
        this.debt = debt;
    }
}