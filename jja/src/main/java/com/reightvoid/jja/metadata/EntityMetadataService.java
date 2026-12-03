package com.reightvoid.jja.metadata;

import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Member;
import java.sql.Time;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.metamodel.Attribute;
import jakarta.persistence.metamodel.EntityType;
import jakarta.persistence.metamodel.MapAttribute;
import jakarta.persistence.metamodel.PluralAttribute;
import jakarta.persistence.metamodel.SingularAttribute;

/**
 * Reads the JPA metamodel and turns it into admin-friendly metadata.
 */
public class EntityMetadataService {

    private final EntityManagerFactory entityManagerFactory;
    private final Map<Class<?>, EntityMetadata> cache = new ConcurrentHashMap<>();

    public EntityMetadataService(EntityManagerFactory entityManagerFactory) {
        this.entityManagerFactory = entityManagerFactory;
    }

    public EntityMetadata getMetadata(Class<?> entityClass) {
        return cache.computeIfAbsent(entityClass, this::build);
    }

    private EntityMetadata build(Class<?> entityClass) {
        EntityType<?> entity = entityManagerFactory.getMetamodel().entity(entityClass);

        List<FieldMetadata> fields = new ArrayList<>();
        String idField = null;

        for (Attribute<?, ?> attribute : entity.getAttributes()) {
            FieldMetadata field = createFieldMetadata(attribute);
            fields.add(field);
            if (field.id()) {
                idField = field.name();
            }
        }

        // id first, the rest in declaration-ish order
        fields.sort((a, b) -> Boolean.compare(b.id(), a.id()));

        return new EntityMetadata(
                entity.getName(),
                entityClass.getSimpleName(),
                idField,
                List.copyOf(fields));
    }

    private FieldMetadata createFieldMetadata(Attribute<?, ?> attribute) {
        Member member = attribute.getJavaMember();
        AnnotatedElement element = member instanceof AnnotatedElement ae ? ae : null;

        Class<?> javaType = attribute.getJavaType();
        Class<?> targetType = javaType;
        boolean collection = attribute.isCollection();

        if (attribute instanceof PluralAttribute<?, ?, ?> plural) {
            targetType = plural.getElementType().getJavaType();
        }

        boolean id = false;
        boolean version = false;
        if (attribute instanceof SingularAttribute<?, ?> singular) {
            id = singular.isId();
            version = singular.isVersion();
        }

        Column column = annotation(element, Column.class);
        JoinColumn joinColumn = annotation(element, JoinColumn.class);
        Basic basic = annotation(element, Basic.class);
        ManyToOne manyToOne = annotation(element, ManyToOne.class);
        OneToOne oneToOne = annotation(element, OneToOne.class);
        boolean lob = element != null && element.isAnnotationPresent(Lob.class);
        boolean generated = element != null && element.isAnnotationPresent(GeneratedValue.class);

        boolean nullable = true;
        if (id || javaType.isPrimitive()) {
            nullable = false;
        } else if (column != null) {
            nullable = column.nullable();
        } else if (joinColumn != null) {
            nullable = joinColumn.nullable();
        } else if (basic != null) {
            nullable = basic.optional();
        }
        if (manyToOne != null && !manyToOne.optional()) {
            nullable = false;
        }
        if (oneToOne != null && !oneToOne.optional()) {
            nullable = false;
        }

        RelationshipMetadata relationship = createRelationship(attribute, targetType, element);
        String fieldType = resolveFieldType(attribute, javaType, relationship, column, lob);

        boolean readOnly = version
                || (id && generated)
                || fieldType.equals("object")
                || (relationship != null && relationship.inverse())
                || (fieldType.equals("collection") && relationship == null);

        boolean textual = fieldType.equals("string") || fieldType.equals("text");
        Integer length = textual && column != null ? column.length() : null;
        boolean decimal = fieldType.equals("number");
        Integer precision = decimal && column != null && column.precision() > 0 ? column.precision() : null;
        Integer scale = decimal && column != null && column.precision() > 0 ? column.scale() : null;

        List<String> enumValues = null;
        if (javaType.isEnum()) {
            enumValues = new ArrayList<>();
            for (Object constant : javaType.getEnumConstants()) {
                enumValues.add(((Enum<?>) constant).name());
            }
        }

        return new FieldMetadata(
                attribute.getName(),
                toLabel(attribute.getName()),
                javaType.getSimpleName(),
                fieldType,
                id,
                version,
                nullable,
                generated,
                collection,
                readOnly,
                length,
                precision,
                scale,
                enumValues,
                relationship);
    }

    private RelationshipMetadata createRelationship(
            Attribute<?, ?> attribute, Class<?> targetType, AnnotatedElement element) {

        Attribute.PersistentAttributeType type = attribute.getPersistentAttributeType();

        if (type == Attribute.PersistentAttributeType.BASIC
                || type == Attribute.PersistentAttributeType.EMBEDDED
                || type == Attribute.PersistentAttributeType.ELEMENT_COLLECTION) {
            return null;
        }

        boolean inverse = false;
        if (element != null) {
            OneToMany otm = element.getAnnotation(OneToMany.class);
            ManyToMany mtm = element.getAnnotation(ManyToMany.class);
            OneToOne oto = element.getAnnotation(OneToOne.class);
            inverse = (otm != null && !otm.mappedBy().isEmpty())
                    || (mtm != null && !mtm.mappedBy().isEmpty())
                    || (oto != null && !oto.mappedBy().isEmpty());
        }

        return new RelationshipMetadata(
                type.name(),
                targetType.getSimpleName(),
                targetType.getName(),
                attribute.isCollection(),
                inverse,
                null);
    }

    private String resolveFieldType(
            Attribute<?, ?> attribute,
            Class<?> javaType,
            RelationshipMetadata relationship,
            Column column,
            boolean lob) {

        if (relationship != null) {
            return "relationship";
        }
        if (attribute instanceof MapAttribute<?, ?, ?>) {
            return "object";
        }
        if (attribute.isCollection() || Collection.class.isAssignableFrom(javaType)) {
            return "collection"; // @ElementCollection
        }
        if (attribute.getPersistentAttributeType() == Attribute.PersistentAttributeType.EMBEDDED) {
            return "object";
        }
        if (javaType.isEnum()) {
            return "enum";
        }
        if (javaType == String.class || javaType == Character.class || javaType == char.class) {
            boolean longText = lob || (column != null && column.length() > 255);
            return longText ? "text" : "string";
        }
        if (javaType == Boolean.class || javaType == boolean.class) {
            return "boolean";
        }
        if (isIntegral(javaType)) {
            return "integer";
        }
        if (Number.class.isAssignableFrom(javaType)
                || javaType == double.class || javaType == float.class) {
            return "number";
        }
        if (javaType == LocalDate.class || javaType == java.sql.Date.class) {
            return "date";
        }
        if (javaType == LocalTime.class || javaType == Time.class) {
            return "time";
        }
        if (java.util.Date.class.isAssignableFrom(javaType)
                || java.time.temporal.Temporal.class.isAssignableFrom(javaType)) {
            return "datetime";
        }
        if (javaType == java.util.UUID.class) {
            return "string";
        }
        return "object";
    }

    private boolean isIntegral(Class<?> t) {
        return t == int.class || t == long.class || t == short.class || t == byte.class
                || t == Integer.class || t == Long.class || t == Short.class || t == Byte.class
                || t == java.math.BigInteger.class;
    }

    private <A extends java.lang.annotation.Annotation> A annotation(AnnotatedElement element, Class<A> type) {
        return element == null ? null : element.getAnnotation(type);
    }

    private String toLabel(String name) {
        String spaced = name.replaceAll("([a-z0-9])([A-Z])", "$1 $2");
        return spaced.substring(0, 1).toUpperCase() + spaced.substring(1);
    }
}
