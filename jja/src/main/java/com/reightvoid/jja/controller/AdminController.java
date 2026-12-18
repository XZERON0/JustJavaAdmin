package com.reightvoid.jja.controller;

import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.reightvoid.jja.config.JjaProperties;
import com.reightvoid.jja.core.AdminModelService;
import com.reightvoid.jja.core.ModelContext;
import com.reightvoid.jja.data.EntityDataService;
import com.reightvoid.jja.dto.InfoResponse;
import com.reightvoid.jja.dto.ListRequest;
import com.reightvoid.jja.dto.ModelMeta;
import com.reightvoid.jja.dto.ModelSummary;
import com.reightvoid.jja.dto.OptionDto;
import com.reightvoid.jja.dto.PageResponse;
import com.reightvoid.jja.exception.AdminAccessDeniedException;
import com.reightvoid.jja.exception.AdminBadRequestException;
import com.reightvoid.jja.security.AdminAccessPolicy;
import com.reightvoid.jja.security.AdminOperation;

/**
 * REST API of the admin. Base path: ${jja.base-path}/api
 */
@RestController
@RequestMapping("${jja.base-path:/admin}/api")
public class AdminController {

    private static final String FILTER_PREFIX = "f.";

    private final AdminModelService models;
    private final EntityDataService data;
    private final AdminAccessPolicy policy;
    private final JjaProperties properties;

    public AdminController(
            AdminModelService models,
            EntityDataService data,
            AdminAccessPolicy policy,
            JjaProperties properties) {
        this.models = models;
        this.data = data;
        this.policy = policy;
        this.properties = properties;
    }

    @GetMapping("/info")
    public InfoResponse info() {
        authorize(AdminOperation.VIEW, null);
        return new InfoResponse(properties.getTitle(), policy.currentUser(),
                properties.getSecurity().getMode().name().toLowerCase(java.util.Locale.ROOT));
    }

    @GetMapping("/models")
    public List<ModelSummary> models() {
        authorize(AdminOperation.VIEW, null);
        return models.summaries();
    }

    @GetMapping("/models/{model}/meta")
    public ModelMeta meta(@PathVariable String model) {
        ModelContext ctx = models.context(model);
        authorize(AdminOperation.VIEW, ctx);
        return models.meta(ctx);
    }

    /**
     * Query params: page (0-based), size, sort (field), dir (asc|desc), q (search),
     * f.{field}=value (filters).
     */
    @GetMapping("/models/{model}/records")
    public PageResponse<Map<String, Object>> list(
            @PathVariable String model,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "asc") String dir,
            @RequestParam(required = false) String q,
            @RequestParam Map<String, String> params) {

        ModelContext ctx = models.context(model);
        authorize(AdminOperation.VIEW, ctx);

        int pageSize = size == null ? ctx.pageSize() : size;
        pageSize = Math.max(1, Math.min(pageSize, properties.getMaxPageSize()));

        Map<String, String> filters = new HashMap<>();
        params.forEach((key, value) -> {
            if (key.startsWith(FILTER_PREFIX)) {
                filters.put(key.substring(FILTER_PREFIX.length()), value);
            }
        });

        return data.list(ctx, new ListRequest(
                Math.max(0, page), pageSize, sort, dir.equalsIgnoreCase("desc"), q, filters));
    }

    @GetMapping("/models/{model}/records/{id}")
    public Map<String, Object> get(@PathVariable String model, @PathVariable String id) {
        ModelContext ctx = models.context(model);
        authorize(AdminOperation.VIEW, ctx);
        return data.get(ctx, id);
    }

    @PostMapping("/models/{model}/records")
    public ResponseEntity<Map<String, Object>> create(
            @PathVariable String model, @RequestBody Map<String, Object> body) {
        ModelContext ctx = models.context(model);
        authorize(AdminOperation.CREATE, ctx);
        if (!ctx.allowCreate()) {
            throw new AdminAccessDeniedException("Creating " + ctx.name() + " is disabled", false);
        }
        Map<String, Object> created = data.create(ctx, body);
        Object id = created.get(ctx.idField());
        return ResponseEntity
                .created(URI.create(properties.getBasePath() + "/api/models/" + model + "/records/" + id))
                .body(created);
    }

    @PutMapping("/models/{model}/records/{id}")
    public Map<String, Object> update(
            @PathVariable String model, @PathVariable String id, @RequestBody Map<String, Object> body) {
        ModelContext ctx = models.context(model);
        authorize(AdminOperation.UPDATE, ctx);
        if (!ctx.allowUpdate()) {
            throw new AdminAccessDeniedException("Editing " + ctx.name() + " is disabled", false);
        }
        return data.update(ctx, id, body);
    }

    @DeleteMapping("/models/{model}/records/{id}")
    public ResponseEntity<Void> delete(@PathVariable String model, @PathVariable String id) {
        ModelContext ctx = models.context(model);
        authorize(AdminOperation.DELETE, ctx);
        if (!ctx.allowDelete()) {
            throw new AdminAccessDeniedException("Deleting " + ctx.name() + " is disabled", false);
        }
        data.delete(ctx, id);
        return ResponseEntity.noContent().build();
    }

    /** Items for relation selectors. */
    @GetMapping("/models/{model}/options")
    public List<OptionDto> options(
            @PathVariable String model,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "20") int limit) {
        ModelContext ctx = models.context(model);
        authorize(AdminOperation.VIEW, ctx);
        if (limit < 1 || limit > 100) {
            throw new AdminBadRequestException("limit must be between 1 and 100");
        }
        return data.options(ctx, q, limit);
    }

    private void authorize(AdminOperation operation, ModelContext ctx) {
        AdminAccessPolicy.Decision decision =
                policy.decide(operation, ctx == null ? null : ctx.definition());
        switch (decision) {
            case ALLOW -> { }
            case UNAUTHENTICATED -> throw new AdminAccessDeniedException("Authentication required", true);
            case FORBIDDEN -> throw new AdminAccessDeniedException("Access denied", false);
        }
    }
}
