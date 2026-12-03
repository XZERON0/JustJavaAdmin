package com.reightvoid.jja.api;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-model admin settings. Anything left empty falls back to auto-detected defaults.
 */
public class AdminModelConfig {

    private String name;
    private String path;
    private Integer pageSize;

    private final List<String> listDisplay = new ArrayList<>();
    private final List<String> searchFields = new ArrayList<>();
    private final List<String> listFilters = new ArrayList<>();
    private final List<String> hideFields = new ArrayList<>();
    private final List<String> readOnlyFields = new ArrayList<>();

    private boolean allowCreate = true;
    private boolean allowUpdate = true;
    private boolean allowDelete = true;

    public AdminModelConfig name(String name) {
        this.name = name;
        return this;
    }

    public AdminModelConfig path(String path) {
        this.path = path;
        return this;
    }

    public AdminModelConfig pageSize(int pageSize) {
        this.pageSize = pageSize;
        return this;
    }

    /** Columns shown in the table, in order. */
    public AdminModelConfig listDisplay(String... fields) {
        listDisplay.addAll(List.of(fields));
        return this;
    }

    /** Fields the search box looks in. */
    public AdminModelConfig searchFields(String... fields) {
        searchFields.addAll(List.of(fields));
        return this;
    }

    /** Fields that get a filter control above the table. */
    public AdminModelConfig listFilters(String... fields) {
        listFilters.addAll(List.of(fields));
        return this;
    }

    /** Fields removed from the admin completely (API and UI). The id cannot be hidden. */
    public AdminModelConfig hideFields(String... fields) {
        hideFields.addAll(List.of(fields));
        return this;
    }

    /** Fields that are shown but cannot be edited. */
    public AdminModelConfig readOnlyFields(String... fields) {
        readOnlyFields.addAll(List.of(fields));
        return this;
    }

    /** View-only model: disables create, update and delete. */
    public AdminModelConfig readOnly() {
        this.allowCreate = false;
        this.allowUpdate = false;
        this.allowDelete = false;
        return this;
    }

    public AdminModelConfig allowCreate(boolean value) {
        this.allowCreate = value;
        return this;
    }

    public AdminModelConfig allowUpdate(boolean value) {
        this.allowUpdate = value;
        return this;
    }

    public AdminModelConfig allowDelete(boolean value) {
        this.allowDelete = value;
        return this;
    }

    public String getName() { return name; }
    public String getPath() { return path; }
    public Integer getPageSize() { return pageSize; }
    public List<String> getListDisplay() { return listDisplay; }
    public List<String> getSearchFields() { return searchFields; }
    public List<String> getListFilters() { return listFilters; }
    public List<String> getHideFields() { return hideFields; }
    public List<String> getReadOnlyFields() { return readOnlyFields; }
    public boolean isAllowCreate() { return allowCreate; }
    public boolean isAllowUpdate() { return allowUpdate; }
    public boolean isAllowDelete() { return allowDelete; }

    public AdminModelConfig copy() {
        AdminModelConfig copy = new AdminModelConfig();

        copy.name = name;
        copy.path = path;
        copy.pageSize = pageSize;
        copy.listDisplay.addAll(listDisplay);
        copy.searchFields.addAll(searchFields);
        copy.listFilters.addAll(listFilters);
        copy.hideFields.addAll(hideFields);
        copy.readOnlyFields.addAll(readOnlyFields);
        copy.allowCreate = allowCreate;
        copy.allowUpdate = allowUpdate;
        copy.allowDelete = allowDelete;

        return copy;
    }
}
