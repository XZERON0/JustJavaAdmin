package com.reightvoid.jja.annotation;

import java.lang.annotation.*;

/**
 * Alternative to the {@code JjaAdmin} Java API: put it on any Spring bean class
 * (e.g. a @Configuration) to configure how an entity appears in the admin.
 * Empty name/path fall back to values derived from the entity class.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Repeatable(AdminModels.class)
public @interface AdminModel {
    Class<?> value();
    String name() default "";
    String path() default "";
    String[] listDisplay() default {};
    String[] searchFields() default {};
    String[] listFilters() default {};
    String[] hideFields() default {};
    String[] readOnlyFields() default {};
}
