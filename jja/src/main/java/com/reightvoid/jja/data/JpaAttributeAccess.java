package com.reightvoid.jja.data;

import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;

import jakarta.persistence.metamodel.Attribute;

/**
 * Reads and writes entity attributes through the member (field or getter)
 * that the JPA provider itself uses.
 */
public final class JpaAttributeAccess {

    private JpaAttributeAccess() {
    }

    public static Object get(Object entity, Attribute<?, ?> attribute) {
        Member member = attribute.getJavaMember();
        try {
            if (member instanceof Field field) {
                field.setAccessible(true);
                return field.get(entity);
            }
            if (member instanceof Method method) {
                method.setAccessible(true);
                return method.invoke(entity);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot read '" + attribute.getName() + "'", e);
        }
        throw new IllegalStateException("Unsupported member for '" + attribute.getName() + "'");
    }

    public static void set(Object entity, Attribute<?, ?> attribute, Object value) {
        Member member = attribute.getJavaMember();
        try {
            if (member instanceof Field field) {
                field.setAccessible(true);
                field.set(entity, value);
                return;
            }
            if (member instanceof Method getter) {
                String name = attribute.getName();
                String setterName = "set" + Character.toUpperCase(name.charAt(0)) + name.substring(1);
                Method setter = findSetter(entity.getClass(), setterName, attribute.getJavaType());
                setter.setAccessible(true);
                setter.invoke(entity, value);
                return;
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot write '" + attribute.getName() + "'", e);
        }
        throw new IllegalStateException("Unsupported member for '" + attribute.getName() + "'");
    }

    private static Method findSetter(Class<?> type, String name, Class<?> paramType)
            throws NoSuchMethodException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == 1) {
                    return m;
                }
            }
        }
        throw new NoSuchMethodException(type.getName() + "." + name + "(" + paramType.getName() + ")");
    }
}
