package com.kutuphane.model;

public class LostState extends BookState {

    @Override
    public String getStatus() {
        return "LOST";
    }
}