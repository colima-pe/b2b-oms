package com.colima.oms.model.enums;

// Countries oms accepts, with the currency of their orders
public enum Country {
    PE("PEN"), CO("COP"), AR("ARS"), MX("MXN");

    private final String currency;

    Country(String currency) {
        this.currency = currency;
    }

    public String currency() {
        return currency;
    }
}
