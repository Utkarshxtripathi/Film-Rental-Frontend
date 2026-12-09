package com.filmrental.frontend;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class WorkspaceController {
    private final BackendApiClient api;
    private final Map<String, Workspace> workspaces;

    public WorkspaceController(BackendApiClient api) {
        this.api = api;
        this.workspaces = Map.of(
                "films", new Workspace("films", "Utkarsh", "Film catalogue, cast, categories and copy availability.", "/api/films", "id", "Film", false,
                        columns("id|ID", "title|Title", "year|Year", "categories|Categories", "rating|Rating", "rentalRate|Rate")),
                "actors", new Workspace("actors", "Janhavi", "Actor profiles and the films in their filmography.", "/api/actors", "id", "Actor", false,
                        columns("id|ID", "firstName|First name", "lastName|Last name", "filmCount|Films")),
                "categories", new Workspace("categories", "Ganesh", "Film categories and the titles grouped under each.", "/api/categories", "name", "Category", true,
                        columns("name|Category", "filmCount|Films")),
                "customers", new Workspace("customers", "Ranjan", "Customer profiles, rental history and recorded payments.", "/api/customers", "customerId", "Customer", true,
                        columns("customerId|ID", "firstName|First name", "lastName|Last name", "email|Email", "storeId|Store", "active|Status", "city|City")),
                "stores", new Workspace("stores", "Vishwanath", "Store summaries, inventory, customers and recent rentals.", "/api/stores", "id", "Store", false,
                        columns("id|ID", "manager|Manager", "city|City", "country|Country", "inventoryCount|Copies", "customerCount|Customers", "rentalCount|Rentals")));
    }

    @GetMapping("/workspace/{memberKey}")
    public String list(@PathVariable String memberKey,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Model model) {
        Workspace workspace = workspace(memberKey);
        int safePage = Math.max(0, page);
        int safeSize = safeSize(size);
        populateList(model, workspace, search, safePage, safeSize);
        model.addAttribute("screenLabel", "Screen 1 · Master table");
        return "workspace";
    }

    @GetMapping("/workspace/{memberKey}/records/{recordKey}")
    public String detail(@PathVariable String memberKey, @PathVariable String recordKey,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Model model) {
        Workspace workspace = workspace(memberKey);
        populateList(model, workspace, search, Math.max(0, page), safeSize(size));
        model.addAttribute("screenLabel", "Record details");
        model.addAttribute("selectedKey", recordKey);
        try {
            populateDetails(model, workspace, recordKey);
            model.addAttribute("hasDetail", true);
        } catch (RuntimeException exception) {
            model.addAttribute("backendError", errorMessage(exception));
            model.addAttribute("hasDetail", false);
        }
        return "workspace";
    }

    @GetMapping("/workspace/{memberKey}/new")
    public String newForm(@PathVariable String memberKey, Model model) {
        Workspace workspace = workspace(memberKey);
        requireWritable(workspace);
        Map<String, Object> values = new LinkedHashMap<>();
        if ("customers".equals(memberKey)) {
            values.putAll(Map.of("firstName", "", "lastName", "", "email", "", "active", true,
                    "storeId", "1", "address", "", "city", "", "country", ""));
        } else {
            values.put("name", "");
        }
        prepareForm(model, workspace, "Screen 2 · Add record", "Add " + workspace.singular(),
                "/workspace/" + memberKey + "/new", "Save record", values, null, "/workspace/" + memberKey);
        return "record-form";
    }

    @PostMapping("/workspace/{memberKey}/new")
    public String create(@PathVariable String memberKey, @RequestParam Map<String, String> form,
            Model model, RedirectAttributes redirect) {
        Workspace workspace = workspace(memberKey);
        requireWritable(workspace);
        Map<String, Object> values = formValues(memberKey, form);
        try {
            Object created = api.post(workspace.apiPath(), requestBody(memberKey, form));
            redirect.addFlashAttribute("notice", workspace.singular() + " added successfully.");
            String key = value(asMap(created), workspace.recordKey());
            if (key == null && "customers".equals(memberKey)) key = value(asMap(created), "id");
            if (key != null) return "redirect:/workspace/" + memberKey + "/records/" + pathSegment(key);
            return "redirect:/workspace/" + memberKey;
        } catch (RuntimeException exception) {
            prepareForm(model, workspace, "Screen 2 · Add record", "Add " + workspace.singular(),
                    "/workspace/" + memberKey + "/new", "Save record", values, errorMessage(exception),
                    "/workspace/" + memberKey);
            return "record-form";
        }
    }

    @GetMapping("/workspace/{memberKey}/records/{recordKey}/edit")
    public String editForm(@PathVariable String memberKey, @PathVariable String recordKey, Model model) {
        Workspace workspace = workspace(memberKey);
        requireWritable(workspace);
        try {
            Map<String, Object> record = asMap(api.get(recordPath(memberKey, recordKey)));
            if ("customers".equals(memberKey)) {
                record.put("firstName", record.getOrDefault("firstName", ""));
                record.put("lastName", record.getOrDefault("lastName", ""));
                record.put("address", record.getOrDefault("address", ""));
                record.put("city", record.getOrDefault("city", ""));
                record.put("country", record.getOrDefault("country", ""));
            }
            prepareForm(model, workspace, "Screen 3 · Edit record", "Edit " + workspace.singular(),
                    "/workspace/" + memberKey + "/records/" + pathSegment(recordKey) + "/edit",
                    "Save changes", record, null,
                    "/workspace/" + memberKey + "/records/" + pathSegment(recordKey));
            return "record-form";
        } catch (RuntimeException exception) {
            model.addAttribute("backendError", errorMessage(exception));
            populateList(model, workspace, "", 0, 10);
            model.addAttribute("screenLabel", "Screen 1 · Master table");
            return "workspace";
        }
    }

    @PostMapping("/workspace/{memberKey}/records/{recordKey}/edit")
    public String update(@PathVariable String memberKey, @PathVariable String recordKey,
            @RequestParam Map<String, String> form, Model model, RedirectAttributes redirect) {
        Workspace workspace = workspace(memberKey);
        requireWritable(workspace);
        try {
            api.put(recordPath(memberKey, recordKey), requestBody(memberKey, form));
            redirect.addFlashAttribute("notice", workspace.singular() + " updated successfully.");
            String destinationKey = "categories".equals(memberKey)
                    ? form.getOrDefault("name", recordKey).trim()
                    : recordKey;
            return "redirect:/workspace/" + memberKey + "/records/" + pathSegment(destinationKey);
        } catch (RuntimeException exception) {
            prepareForm(model, workspace, "Screen 3 · Edit record", "Edit " + workspace.singular(),
                    "/workspace/" + memberKey + "/records/" + pathSegment(recordKey) + "/edit",
                    "Save changes", formValues(memberKey, form), errorMessage(exception),
                    "/workspace/" + memberKey + "/records/" + pathSegment(recordKey));
            return "record-form";
        }
    }

    @PostMapping("/workspace/customers/records/{recordKey}/archive")
    public String archiveCustomer(@PathVariable String recordKey, RedirectAttributes redirect) {
        try {
            api.patch("/api/customers/" + recordKey + "/archive");
            redirect.addFlashAttribute("notice", "Customer archived successfully.");
        } catch (RuntimeException exception) {
            redirect.addFlashAttribute("notice", errorMessage(exception));
        }
        return "redirect:/workspace/customers";
    }

    private void populateList(Model model, Workspace workspace, String search, int page, int size) {
        model.addAttribute("workspace", workspace);
        model.addAttribute("search", search);
        model.addAttribute("size", size);
        model.addAttribute("columns", workspace.columns());
        try {
            Map<String, Object> response = asMap(api.getPage(workspace.apiPath(), search, page, size));
            List<Map<String, Object>> rows = asMaps(response.get("content"));
            long total = number(response.getOrDefault("total", response.get("totalElements")), rows.size());
            int pageSize = (int) number(response.get("size"), size);
            int currentPage = (int) number(response.get("page"), page);
            int totalPages = (int) number(response.get("totalPages"), Math.max(1, (int) Math.ceil((double) total / Math.max(1, pageSize))));
            model.addAttribute("rows", rows);
            model.addAttribute("page", currentPage);
            model.addAttribute("total", total);
            model.addAttribute("totalPages", Math.max(1, totalPages));
            model.addAttribute("hasRows", !rows.isEmpty());
        } catch (RuntimeException exception) {
            model.addAttribute("rows", List.of());
            model.addAttribute("page", page);
            model.addAttribute("total", 0);
            model.addAttribute("totalPages", 1);
            model.addAttribute("hasRows", false);
            model.addAttribute("backendError", errorMessage(exception));
        }
    }

    private void populateDetails(Model model, Workspace workspace, String key) {
        List<DetailField> fields = new ArrayList<>();
        List<RelatedSection> sections = new ArrayList<>();
        String title;
        switch (workspace.key()) {
            case "films" -> {
                Map<String, Object> film = asMap(api.get("/api/films/" + positiveId(key)));
                title = text(film, "title", "Film details");
                addFields(fields, film, "Film ID|id", "Title|title", "Release year|year", "Categories|categories",
                        "Rating|rating", "Rental rate|rentalRate", "Language|language", "Length|length", "Description|description");
                sections.add(section("Cast", columns("firstName|First name", "lastName|Last name"), asMaps(api.get("/api/films/" + key + "/actors"))));
                sections.add(section("Categories", columns("name|Category"), asMaps(api.get("/api/films/" + key + "/categories"))));
                sections.add(section("Copy availability", columns("city|City", "country|Country", "totalCopies|Copies", "availableCopies|Available", "checkedOutCopies|Checked out"), asMaps(api.get("/api/films/" + key + "/inventory"))));
            }
            case "actors" -> {
                Map<String, Object> actor = asMap(api.get("/api/actors/" + positiveId(key)));
                title = (text(actor, "firstName", "") + " " + text(actor, "lastName", "")).trim();
                addFields(fields, actor, "Actor ID|id", "First name|firstName", "Last name|lastName", "Film count|filmCount");
                sections.add(section("Filmography", columns("title|Film", "year|Year", "category|Category", "rating|Rating", "rentalRate|Rate"), asMaps(api.get("/api/actors/" + key + "/films"))));
            }
            case "categories" -> {
                String encoded = pathSegment(key);
                Map<String, Object> category = asMap(api.get("/api/categories/" + encoded));
                title = text(category, "name", key);
                addFields(fields, category, "Category|name", "Film count|filmCount");
                sections.add(section("Films in this category", columns("title|Film", "year|Year", "rating|Rating", "rentalRate|Rate"), asMaps(api.get("/api/categories/" + encoded + "/films"))));
            }
            case "customers" -> {
                Map<String, Object> response = asMap(api.get("/api/customers/" + positiveId(key) + "/details"));
                Map<String, Object> customer = asMap(response.get("profile"));
                title = (text(customer, "firstName", "") + " " + text(customer, "lastName", "")).trim();
                addFields(fields, customer, "Customer ID|customerId", "First name|firstName", "Last name|lastName", "Email|email", "Status|active", "Store|storeId", "Address|address", "City|city", "Country|country", "Created|createDate");
                sections.add(section("Rental history", columns("rentalId|Rental ID", "filmTitle|Film", "rentalDate|Rented", "returnDate|Returned"), asMaps(response.get("rentals"))));
                sections.add(section("Payment history", columns("paymentId|Payment ID", "rentalId|Rental ID", "amount|Amount", "paymentDate|Date"), asMaps(response.get("payments"))));
            }
            case "stores" -> {
                Map<String, Object> store = asMap(api.get("/api/stores/" + positiveId(key) + "/summary"));
                title = text(store, "manager", "Store details");
                addFields(fields, store, "Store ID|id", "Manager|manager", "Address|address", "City|city", "Country|country", "Inventory copies|inventoryCount", "Customers|customerCount", "Rentals|rentalCount");
                sections.add(section("Inventory", columns("filmTitle|Film", "totalCopies|Copies", "availableCopies|Available"), asMaps(api.get("/api/stores/" + key + "/inventory"))));
                sections.add(section("Customers", columns("id|Customer ID", "name|Customer", "email|Email", "active|Status"), asMaps(api.get("/api/stores/" + key + "/customers"))));
                sections.add(section("Recent rentals", columns("id|Rental ID", "customer|Customer", "filmTitle|Film", "rentalDate|Rented", "returnDate|Returned"), asMaps(api.get("/api/stores/" + key + "/rentals"))));
            }
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        model.addAttribute("detailTitle", title.isBlank() ? workspace.singular() + " details" : title);
        model.addAttribute("detailFields", fields);
        model.addAttribute("relatedSections", sections);
    }

    private void prepareForm(Model model, Workspace workspace, String screen, String title,
            String action, String submitLabel, Map<String, Object> values, String error, String cancelUrl) {
        List<FormField> fields = "customers".equals(workspace.key())
                ? List.of(new FormField("firstName", "First name", "text", true, "", ""),
                        new FormField("lastName", "Last name", "text", true, "", ""),
                        new FormField("email", "Email (optional)", "email", false, "", ""),
                        new FormField("storeId", "Store ID (optional)", "number", false, "", "1"),
                        new FormField("address", "Address (optional)", "text", false, "", ""),
                        new FormField("city", "City (optional)", "text", false, "", ""),
                        new FormField("country", "Country (optional)", "text", false, "", ""),
                        new FormField("active", "Active customer", "checkbox", false, "", "true"))
                : List.of(new FormField("name", "Category name", "text", true, "Up to 25 characters", ""));
        model.addAttribute("workspace", workspace);
        model.addAttribute("screenLabel", screen);
        model.addAttribute("formTitle", title);
        model.addAttribute("formAction", action);
        model.addAttribute("submitLabel", submitLabel);
        model.addAttribute("formFields", fields);
        model.addAttribute("values", values);
        model.addAttribute("formError", error);
        model.addAttribute("cancelUrl", cancelUrl);
    }

    private Map<String, Object> requestBody(String memberKey, Map<String, String> form) {
        if ("categories".equals(memberKey)) return Map.of("name", form.getOrDefault("name", "").trim());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("firstName", form.getOrDefault("firstName", "").trim());
        body.put("lastName", form.getOrDefault("lastName", "").trim());
        body.put("email", form.getOrDefault("email", "").trim());
        body.put("active", Boolean.parseBoolean(form.getOrDefault("active", "false")));
        body.put("storeId", integer(form.get("storeId"), 1));
        body.put("address", form.getOrDefault("address", "").trim());
        body.put("city", form.getOrDefault("city", "").trim());
        body.put("country", form.getOrDefault("country", "").trim());
        return body;
    }

    private Map<String, Object> formValues(String memberKey, Map<String, String> form) {
        Map<String, Object> values = new LinkedHashMap<>(form);
        values.put("active", Boolean.parseBoolean(form.getOrDefault("active", "false")));
        return values;
    }

    private String recordPath(String memberKey, String recordKey) {
        return "categories".equals(memberKey)
                ? "/api/categories/" + pathSegment(recordKey)
                : "/api/customers/" + positiveId(recordKey);
    }

    private Workspace workspace(String key) {
        Workspace workspace = workspaces.get(key);
        if (workspace == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return workspace;
    }

    private void requireWritable(Workspace workspace) {
        if (!workspace.canCreate()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private static int safeSize(int size) { return (size == 5 || size == 10 || size == 20) ? size : 10; }
    private static int integer(String value, int fallback) {
        try { return Integer.parseInt(value); } catch (RuntimeException ignored) { return fallback; }
    }
    private static String pathSegment(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20"); }
    private static String positiveId(String value) {
        try {
            int id = Integer.parseInt(value);
            if (id > 0) return Integer.toString(id);
        } catch (NumberFormatException ignored) { }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Record ID must be a positive number.");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> ? new LinkedHashMap<>((Map<String, Object>) value) : new LinkedHashMap<>();
    }
    private static List<Map<String, Object>> asMaps(Object value) {
        if (!(value instanceof List<?> items)) return List.of();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : items) if (item instanceof Map<?, ?>) result.add(asMap(item));
        return result;
    }
    private static long number(Object value, long fallback) {
        if (value instanceof Number number) return number.longValue();
        try { return Long.parseLong(String.valueOf(value)); } catch (RuntimeException ignored) { return fallback; }
    }
    private static String text(Map<String, Object> value, String key, String fallback) {
        Object result = value.get(key);
        return result == null ? fallback : String.valueOf(result);
    }
    private static String value(Map<String, Object> values, String key) {
        Object result = values.get(key);
        return result == null ? null : String.valueOf(result);
    }
    private static void addFields(List<DetailField> fields, Map<String, Object> values, String... definitions) {
        for (String definition : definitions) {
            String[] pair = definition.split("\\|", 2);
            Object value = values.get(pair[1]);
            if (value != null && !String.valueOf(value).isBlank()) fields.add(new DetailField(pair[0], String.valueOf(value)));
        }
    }
    private static List<Column> columns(String... definitions) {
        return java.util.Arrays.stream(definitions).map(definition -> {
            String[] pair = definition.split("\\|", 2);
            return new Column(pair[0], pair[1]);
        }).toList();
    }
    private static RelatedSection section(String title, List<Column> columns, List<Map<String, Object>> rows) {
        return new RelatedSection(title, columns, rows);
    }
    private static String errorMessage(RuntimeException exception) {
        if (exception instanceof RestClientResponseException response) {
            return "The backend returned " + response.getStatusCode().value() + " " + response.getStatusText() + ".";
        }
        if (exception instanceof ResourceAccessException) {
            return "Could not reach the backend. Check that it is running and that the API address is correct.";
        }
        return "The backend could not complete this request.";
    }

    private record Column(String key, String label) {}
    private record DetailField(String label, String value) {}
    private record RelatedSection(String title, List<Column> columns, List<Map<String, Object>> rows) {}
    private record FormField(String key, String label, String type, boolean required, String placeholder, String defaultValue) {}
    private record Workspace(String key, String owner, String description, String apiPath, String recordKey,
            String singular, boolean canCreate, List<Column> columns) {}
}
