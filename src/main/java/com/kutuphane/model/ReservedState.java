package com.kutuphane.model;

public class ReservedState extends BookState {

    @Override
    public String getStatus() {
        return "RESERVED";
    }
}