package com.kutuphane.model;

public abstract class BookState {

    public abstract String getStatus();

    public boolean canBorrow() {
        return false;
    }

    public boolean canReturn() {
        return false;
    }

    public boolean canReserve() {
        return false;
    }
}