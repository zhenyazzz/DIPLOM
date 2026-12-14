package com.portfolio.domain.reference.support;

import org.springframework.stereotype.Component;

@Component
public class SingleCurrencyPolicy {

    public static final boolean MULTI_CURRENCY = false;

    public SingleCurrencyPolicy() {
        if (MULTI_CURRENCY) {
            throw new IllegalStateException(
                    "v1 uses a single currency and does not expose currency reference data");
        }
    }
}
