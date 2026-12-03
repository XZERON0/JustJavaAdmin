package com.reightvoid.jja.data;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.hibernate.Hibernate;

import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.EntityType;
import jakarta.persistence.metamodel.SingularAttribute;

/**
 * Human-readable text for an entity row: name / title / ... or "Entity #id".
 */
public class LabelResolver {

    private static final List<String> PREFERRED =
            List.of("name", "title", "label", "username", "fullName", "email", "code", "slug");

    private final EntityManagerFactory emf;
    private final Map<Class<?>, Optional<String>> cache = new ConcurrentHashMap<>();

    public LabelResolver(EntityManagerFactory emf) {
        this.emf = emf;
    }

    public String label(Object entity) {
        if (entity == null) {
            return null;
        }
        Object real = Hibernate.unproxy(entity);
        Class<?> cls = real.getClass();
        EntityType<?> type = emf.getMetamodel().entity(cls);
        Object id = emf.getPersistenceUnitUtil().getIdentifier(real);

        Optional<String> attrName = labelAttributeName(cls);
        if (attrName.isPresent()) {
            Object v = JpaAttributeAccess.get(real, type.getAttribute(attrName.get()));
            if (v != null && !v.toString().isBlank()) {
                return v.toString();
            }
        }
        return type.getName() + " #" + id;
    }

    /** Name of the string attribute used as label, if any. */
    public Optional<String> labelAttributeName(Class<?> entityClass) {
        return cache.computeIfAbsent(entityClass, cls -> {
            EntityType<?> type = emf.getMetamodel().entity(cls);
            for (String name : PREFERRED) {
                if (isString(type, name)) {
                    return Optional.of(name);
                }
            }
            for (Attribute<?, ?> a : type.getAttributes()) {
                if (a instanceof SingularAttribute<?, ?> s && !s.isId()
                        && s.getPersistentAttributeType() == Attribute.PersistentAttributeType.BASIC
                        && s.getJavaType() == String.class) {
                    return Optional.of(a.getName());
                }
            }
            return Optional.empty();
        });
    }

    private boolean isString(EntityType<?> type, String name) {
        try {
            Attribute<?, ?> a = type.getAttribute(name);
            return a.getJavaType() == String.class
                    && a.getPersistentAttributeType() == Attribute.PersistentAttributeType.BASIC;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
