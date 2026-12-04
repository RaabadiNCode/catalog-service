package com.rnc.catalogservice.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;

public record Money(BigDecimal amount, String currency) {
    public Money {
        if (amount == null || amount.signum() <= 0 || (long) amount.precision() - amount.scale() > 15) {
            throw new InvalidCatalogException("price.amount", "Must be positive with at most 15 integral digits");
        }
        int scale;
        try {
            if (currency == null || !currency.matches("[A-Z]{3}")) throw new IllegalArgumentException();
            scale = Currency.getInstance(currency).getDefaultFractionDigits();
            if (scale < 0 || scale > 4) throw new IllegalArgumentException();
        } catch (IllegalArgumentException error) {
            throw new InvalidCatalogException("price.currency", "Must be a supported currency code");
        }
        try {
            if (amount.stripTrailingZeros().scale() > scale) throw new ArithmeticException();
            amount = amount.setScale(scale, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException error) {
            throw new InvalidCatalogException("price.amount", "Must not require currency rounding");
        }
    }
}
