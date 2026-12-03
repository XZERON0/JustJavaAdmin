package com.reightvoid.jja.annotation;

import java.lang.annotation.*;

/** Container for repeatable {@link AdminModel}. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface AdminModels {
    AdminModel[] value();
}
