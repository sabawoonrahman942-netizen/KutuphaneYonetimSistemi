package com.kutuphane.model;

public class LoanedState extends BookState {

    @Override
    public String getStatus() {
        return "LOANED";
    }

    @Override
    public boolean canReturn() {
        return true;
    }
}