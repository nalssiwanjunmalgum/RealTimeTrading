package com.example.trading.common.observability;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface CountConcurrencyConflict {

    /*
     * 동시성 충돌 metric을 어느 application boundary에서 집계했는지 구분하기 위한 이름이다.
     * 예: order.create, order.cancel.
     */
    String component();
}
