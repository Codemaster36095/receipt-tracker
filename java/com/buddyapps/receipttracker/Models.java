package com.buddyapps.receipttracker;

/** Plain data holders shared by the database, screens and exporters. */
class Category {
    long id;
    String name;
    String icon;
    String color;
    String[] keywords = new String[0];
}

class Expense {
    String id;
    String merchant;
    String purchaseDate;
    long totalMinor;
    Long taxMinor;
    boolean taxIncluded;
    String currency;
    String baseCurrency;
    Double fxRate;
    Long baseTotalMinor;
    Long categoryId;
    Category category;
    String paymentMethod;
    String notes;
    String source = "manual";
    String receiptPath;
    String createdAt;
    String updatedAt;

    boolean isRefund() {
        long v = baseTotalMinor != null ? baseTotalMinor : totalMinor;
        return v < 0;
    }

    boolean isUnconverted(String base) {
        return !currency.equals(base) && baseTotalMinor == null;
    }
}
