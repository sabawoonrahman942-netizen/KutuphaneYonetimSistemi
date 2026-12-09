package com.kutuphane.model;

public class DamagedState extends BookState {

    @Override
    public String getStatus() {
        return "DAMAGED";
    }
}