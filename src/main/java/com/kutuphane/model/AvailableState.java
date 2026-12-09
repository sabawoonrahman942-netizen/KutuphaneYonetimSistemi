package com.kutuphane.model;

public class AvailableState extends BookState {

    @Override
    public String getStatus() {
        return "AVAILABLE";
    }

    @Override
    public boolean canBorrow() {
        return true;
    }

    @Override
    public boolean canReserve() {
        return true;
    }
}