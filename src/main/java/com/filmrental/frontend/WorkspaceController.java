package com.filmrental.frontend;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class WorkspaceController {
    private static final Map<String, Workspace> WORKSPACES = Map.of(
            "films", new Workspace("films", "Utkarsh", "Film catalogue, cast, categories and copy availability.",
                    "Film", "id", "title", true,
                    columns("title|Title", "year|Year", "categories|Genre", "rating|Rating", "active|Status"),
                    List.of(field("title", "Title", "text", true), field("year", "Release year", "number", true),
                            field("categories", "Genre", "text", false), field("rating", "Rating", "text", false),
                            field("description", "Description", "textarea", false), field("active", "Status", "status", false))),
            "actors", new Workspace("actors", "Janhavi", "Actor profiles and the films in their filmography.",
                    "Actor", "id", "firstName", true,
                    columns("id|ID", "firstName|First name", "lastName|Last name", "filmCount|Films"),
                    List.of(field("firstName", "First name", "text", true), field("lastName", "Last name", "text", true))),
            "categories", new Workspace("categories", "Ganesh", "Film categories and the titles grouped under each.",
                    "Category", "name", "name", false, columns("name|Category", "filmCount|Films"),
                    List.of(field("name", "Category name", "text", true))),
            "customers", new Workspace("customers", "Ranjan", "Customer profiles, rental history and recorded payments.",
                    "Customer", "customerId", "firstName", false,
                    columns("customerId|ID", "firstName|First name", "lastName|Last name", "email|Email", "storeId|Store", "active|Status", "city|City"),
                    List.of(field("firstName", "First name", "text", true), field("lastName", "Last name", "text", true),
                            field("email", "Email", "email", false), field("storeId", "Store ID", "number", false),
                            field("address", "Address", "text", false), field("city", "City", "text", false),
                            field("country", "Country", "text", false), field("active", "Status", "status", false))),
            "stores", new Workspace("stores", "Vishwanath", "Store summaries, inventory, customers and recent rentals.",
                    "Store", "id", "manager", true,
                    columns("id|ID", "manager|Manager", "city|City", "country|Country", "inventoryCount|Copies", "customerCount|Customers", "rentalCount|Rentals"),
                    List.of(field("manager", "Manager", "text", true), field("address", "Address", "text", false),
                            field("city", "City", "text", true), field("country", "Country", "text", false))));

    private final BackendApiClient api;
    private final WorkspaceSession session;

    public WorkspaceController(BackendApiClient api, WorkspaceSession session) {
        this.api = api;
        this.session = session;
    }

    @GetMapping("/workspace/{memberKey}")
    public String list(@PathVariable String memberKey,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size, Model model) {
        populateWorkspace(model, workspace(memberKey), search, page, size);
        return "workspace";
    }

    @GetMapping("/workspace/{memberKey}/records/{recordKey}")
    public String detail(@PathVariable String memberKey, @PathVariable String recordKey,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size, Model model) {
        Workspace workspace = workspace(memberKey);
        TablePage table = populateWorkspace(model, workspace, search, page, size);
        Map<String, Object> selected = populateDetails(model, workspace, recordKey);
        if (selected != null && model.containsAttribute("notice")) {
            model.addAttribute("savedKey", recordKey);
            if (table.rows().stream().noneMatch(row -> recordKey.equals(key(workspace, row)))) {
                List<Map<String, Object>> withSavedRecord = new ArrayList<>();
                withSavedRecord.add(selected);
                withSavedRecord.addAll(table.rows());
                model.addAttribute("rows", withSavedRecord);
            }
        }
        return "workspace";
    }

    @GetMapping("/workspace/{memberKey}/records/{recordKey}/related")
    public String related(@PathVariable String memberKey, @PathVariable String recordKey,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size, Model model) {
        Workspace workspace = workspace(memberKey);
        model.addAttribute("workspace", workspace);
        model.addAttribute("relatedPage", true);
        model.addAttribute("screenLabel", "Screen 4 · Related records");
        model.addAttribute("search", search);
        model.addAttribute("page", Math.max(0, page));
        model.addAttribute("size", safeSize(size));
        populateDetails(model, workspace, recordKey);
        return "workspace";
    }

    @GetMapping("/workspace/{memberKey}/new")
    public String newForm(@PathVariable String memberKey, Model model) {
        return form(model, workspace(memberKey), null, Map.of("active", true, "storeId", 1), null);
    }

    @PostMapping("/workspace/{memberKey}/new")
    public String create(@PathVariable String memberKey, @RequestParam Map<String, String> submitted,
            Model model, RedirectAttributes redirect) {
        return save(workspace(memberKey), null, submitted, model, redirect);
    }

    @GetMapping("/workspace/{memberKey}/records/{recordKey}/edit")
    public String editForm(@PathVariable String memberKey, @PathVariable String recordKey, Model model,
            RedirectAttributes redirect) {
        Workspace workspace = workspace(memberKey);
        try {
            return form(model, workspace, recordKey, readRecord(workspace, recordKey), null);
        } catch (RestClientException | ResponseStatusException exception) {
            redirect.addFlashAttribute("detailError", errorMessage(exception));
            return redirectToRecord(redirect, workspace, recordKey);
        }
    }

    @PostMapping("/workspace/{memberKey}/records/{recordKey}/edit")
    public String update(@PathVariable String memberKey, @PathVariable String recordKey,
            @RequestParam Map<String, String> submitted, Model model, RedirectAttributes redirect) {
        return save(workspace(memberKey), recordKey, submitted, model, redirect);
    }

    private String save(Workspace workspace, String recordKey, Map<String, String> submitted,
            Model model, RedirectAttributes redirect) {
        try {
            Map<String, Object> values = formValues(workspace, submitted);
            String savedKey;
            if (workspace.sessionOnly()) {
                savedKey = saveDraft(workspace, recordKey, values);
            } else {
                Object saved;
                if (recordKey == null) {
                    saved = api.post(workspace.apiPath(), values);
                } else {
                    if ("customers".equals(workspace.key())) {
                        preserveUnchangedAddress(values, readRecord(workspace, recordKey));
                    }
                    saved = api.put(workspace.apiPath() + "/{key}", values, recordKey);
                }
                savedKey = key(workspace, asMap(saved));
                if (savedKey == null) {
                    redirect.addFlashAttribute("notice", "Saved. Refresh the table to find the record.");
                    return "redirect:/workspace/" + workspace.key();
                }
            }
            redirect.addFlashAttribute("notice", workspace.singular() + (recordKey == null ? " added." : " updated."));
            return redirectToRecord(redirect, workspace, savedKey);
        } catch (RestClientException | IllegalArgumentException | ResponseStatusException exception) {
            return form(model, workspace, recordKey, submitted, errorMessage(exception));
        }
    }

    @PostMapping("/workspace/{memberKey}/records/{recordKey}/archive")
    public String archive(@PathVariable String memberKey, @PathVariable String recordKey,
            RedirectAttributes redirect) {
        Workspace workspace = workspace(memberKey);
        if (!workspace.canArchive()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        try {
            if (workspace.sessionOnly()) {
                Map<String, Object> row = readRecord(workspace, recordKey);
                session.save(memberKey, recordKey, row, row, true);
                redirect.addFlashAttribute("notice", workspace.singular() + " archived.");
                return "redirect:/workspace/" + memberKey;
            }
            api.patch("/api/customers/{id}/archive", recordKey);
            redirect.addFlashAttribute("notice", "Customer archived.");
        } catch (RestClientException | ResponseStatusException exception) {
            redirect.addFlashAttribute("detailError", errorMessage(exception));
        }
        return redirectToRecord(redirect, workspace, recordKey);
    }

    private String saveDraft(Workspace workspace, String recordKey, Map<String, Object> values) {
        Map<String, Object> row = new LinkedHashMap<>();
        Map<String, Object> original = Map.of();
        String savedKey = recordKey;
        if (recordKey != null) {
            original = readRecord(workspace, recordKey);
            row.putAll(original);
        } else {
            savedKey = "draft-" + UUID.randomUUID();
            row.put(workspace.idField(), savedKey);
            workspace.columns().stream()
                    .filter(column -> column.key().endsWith("Count"))
                    .forEach(column -> row.put(column.key(), 0));
        }
        row.putAll(values);
        session.save(workspace.key(), savedKey, row, original, false);
        return savedKey;
    }

    private Map<String, Object> readRecord(Workspace workspace, String recordKey) {
        if (workspace.sessionOnly()) {
            WorkspaceSession.Draft draft = session.records(workspace.key()).get(recordKey);
            if (draft != null && !draft.archived()) return draft.row();
            if (draft != null || isDraft(recordKey)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This record is no longer in your workspace.");
            }
        }
        Map<String, Object> row = asMap(api.get(workspace.apiPath() + "/{key}", recordKey));
        if (key(workspace, row) == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found.");
        }
        return row;
    }

    private TablePage populateWorkspace(Model model, Workspace workspace, String search, int page, int size) {
        model.addAttribute("workspace", workspace);
        model.addAttribute("relatedPage", false);
        model.addAttribute("screenLabel", "Screen 1 · Master table");
        model.addAttribute("search", search);
        int pageSize = safeSize(size);
        model.addAttribute("size", pageSize);
        int requestedPage = Math.min(Math.max(0, page), 1_000_000);
        Map<String, WorkspaceSession.Draft> changes = workspace.sessionOnly()
                ? session.records(workspace.key()) : Map.of();
        TablePage table;
        try {
            table = changes.isEmpty() ? readPage(workspace, search, requestedPage, pageSize)
                    : mergeChanges(workspace, search, requestedPage, pageSize, changes);
        } catch (RestClientException exception) {
            model.addAttribute("backendError", errorMessage(exception));
            table = paginate(matchingDrafts(workspace, search, changes), requestedPage, pageSize);
        }
        model.addAttribute("rows", table.rows());
        model.addAttribute("page", table.page());
        model.addAttribute("total", table.total());
        model.addAttribute("totalPages", table.totalPages());
        return table;
    }

    private TablePage readPage(Workspace workspace, String search, int page, int size) {
        Map<String, Object> result = asMap(api.getPage(workspace.apiPath(), search, page, size));
        List<Map<String, Object>> rows = asMaps(result.get("content"));
        long total = number(result.getOrDefault("total", result.get("totalElements")), rows.size());
        int pages = totalPages(total, size);
        int currentPage = Math.min((int) number(result.get("page"), page), pages - 1);
        if (page >= pages && rows.isEmpty() && total > 0) {
            return readPage(workspace, search, currentPage, size);
        }
        return new TablePage(rows, currentPage, total, pages);
    }

    private TablePage mergeChanges(Workspace workspace, String search, int page, int size,
            Map<String, WorkspaceSession.Draft> changes) {
        List<Map<String, Object>> merged = matchingDrafts(workspace, search, changes);
        int batchSize = Math.max(size, 10);
        TablePage batch = readPage(workspace, search, 0, batchSize);
        long replaced = changes.values().stream()
                .map(WorkspaceSession.Draft::original)
                .filter(row -> !row.isEmpty() && matches(workspace, search, row))
                .count();
        long total = Math.max(0, batch.total() - replaced) + merged.size();
        int pages = totalPages(total, size);
        int current = Math.min(page, pages - 1);
        int end = (current + 1) * size;
        addUnchangedRows(workspace, changes, merged, batch);
        int batches = batch.totalPages();
        for (int index = 1; index < batches && merged.size() < end; index++) {
            batch = readPage(workspace, search, index, batchSize);
            if (batch.page() != index) break;
            addUnchangedRows(workspace, changes, merged, batch);
        }
        if (merged.size() < end) return paginate(merged, current, size);
        return new TablePage(merged.subList(current * size, end), current, total, pages);
    }

    private static void addUnchangedRows(Workspace workspace, Map<String, WorkspaceSession.Draft> changes,
            List<Map<String, Object>> destination, TablePage batch) {
        batch.rows().stream().filter(row -> !changes.containsKey(key(workspace, row))).forEach(destination::add);
    }

    private static List<Map<String, Object>> matchingDrafts(Workspace workspace, String search,
            Map<String, WorkspaceSession.Draft> changes) {
        List<Map<String, Object>> matches = new ArrayList<>();
        for (WorkspaceSession.Draft draft : changes.values()) {
            if (!draft.archived() && matches(workspace, search, draft.row())) matches.add(0, draft.row());
        }
        return matches;
    }

    private static boolean matches(Workspace workspace, String search, Map<String, Object> row) {
        String term = search.strip().toLowerCase(Locale.ROOT);
        List<String> fields = switch (workspace.key()) {
            case "films" -> List.of(text(row, "title"), text(row, "description"), text(row, "categories"));
            case "actors" -> List.of(text(row, "firstName") + " " + text(row, "lastName"));
            case "stores" -> List.of(text(row, "manager") + " " + text(row, "city"));
            default -> List.of();
        };
        return fields.stream().anyMatch(value -> value.toLowerCase(Locale.ROOT).contains(term));
    }

    private Map<String, Object> populateDetails(Model model, Workspace workspace, String recordKey) {
        try {
            Map<String, Object> row = readRecord(workspace, recordKey);
            List<DetailField> fields = new ArrayList<>();
            List<RelatedSection> sections = new ArrayList<>();
            switch (workspace.key()) {
                case "films" -> {
                    addFields(fields, row, "Release year|year", "Genre|categories", "Rating|rating",
                            "Rental rate|rentalRate", "Language|language", "Length (minutes)|length", "Status|active", "Description|description");
                    sections.add(section(workspace, recordKey, "actors", "Cast", "firstName|First name", "lastName|Last name"));
                    sections.add(section(workspace, recordKey, "categories", "Linked categories", "name|Category"));
                    sections.add(section(workspace, recordKey, "inventory", "Copy availability", "city|City", "country|Country",
                            "totalCopies|Copies", "availableCopies|Available", "checkedOutCopies|Checked out"));
                }
                case "actors" -> {
                    addFields(fields, row, "Actor ID|id", "Films|filmCount");
                    sections.add(section(workspace, recordKey, "films", "Filmography", "title|Film", "year|Year",
                            "category|Category", "rating|Rating", "rentalRate|Rate"));
                }
                case "categories" -> {
                    addFields(fields, row, "Films|filmCount");
                    sections.add(section(workspace, recordKey, "films", "Films in this category", "title|Film", "year|Year",
                            "rating|Rating", "rentalRate|Rate"));
                }
                case "customers" -> {
                    addFields(fields, row, "Customer ID|customerId", "Email|email", "Status|active", "Store|storeId",
                            "Address|address", "City|city", "Country|country", "Created|createDate");
                    sections.add(section(workspace, recordKey, "rentals", "Rental history", "rentalId|Rental ID", "filmTitle|Film",
                            "rentalDate|Rented", "returnDate|Returned"));
                    sections.add(section(workspace, recordKey, "payments", "Payment history", "paymentId|Payment ID",
                            "rentalId|Rental ID", "amount|Amount", "paymentDate|Paid"));
                }
                case "stores" -> {
                    addFields(fields, row, "Store ID|id", "Manager|manager", "Address|address", "City|city", "Country|country",
                            "Inventory copies|inventoryCount", "Customers|customerCount", "Rentals|rentalCount");
                    sections.add(section(workspace, recordKey, "inventory", "Inventory", "filmTitle|Film",
                            "totalCopies|Copies", "availableCopies|Available"));
                    sections.add(section(workspace, recordKey, "customers", "Customers", "id|Customer ID",
                            "name|Customer", "email|Email", "active|Status"));
                    sections.add(section(workspace, recordKey, "rentals", "Recent rentals", "id|Rental ID", "customer|Customer",
                            "filmTitle|Film", "rentalDate|Rented", "returnDate|Returned"));
                }
                default -> throw new IllegalStateException("Unexpected workspace: " + workspace.key());
            }
            model.addAttribute("selectedKey", recordKey);
            model.addAttribute("detailTitle", recordTitle(workspace, row));
            model.addAttribute("detailFields", fields);
            model.addAttribute("relatedSections", sections);
            model.addAttribute("draftRecord", workspace.sessionOnly() && isDraft(recordKey));
            model.addAttribute("canArchiveSelected", workspace.canArchive()
                    && (workspace.sessionOnly() || !Boolean.FALSE.equals(row.get("active"))));
            return row;
        } catch (RestClientException | ResponseStatusException exception) {
            model.addAttribute("detailError", errorMessage(exception));
            return null;
        }
    }

    private RelatedSection section(Workspace workspace, String key, String endpoint, String title, String... fields) {
        List<Column> columns = columns(fields);
        if (workspace.sessionOnly() && isDraft(key)) return new RelatedSection(title, columns, List.of(), false);
        try {
            List<Map<String, Object>> rows = asMaps(api.get(workspace.apiPath() + "/{key}/" + endpoint, key));
            return new RelatedSection(title, columns, rows, false);
        } catch (RestClientException exception) {
            return new RelatedSection(title, columns, List.of(), true);
        }
    }

    private String form(Model model, Workspace workspace, String recordKey,
            Map<String, ?> values, String error) {
        boolean creating = recordKey == null;
        model.addAttribute("workspace", workspace);
        model.addAttribute("recordKey", recordKey);
        model.addAttribute("screenLabel", creating ? "Screen 2 · Add record" : "Screen 3 · Update record");
        model.addAttribute("formTitle", (creating ? "Add " : "Edit ") + workspace.singular());
        model.addAttribute("submitLabel", creating ? "Save record" : "Save changes");
        model.addAttribute("values", values);
        model.addAttribute("formError", error);
        return "record-form";
    }

    private static Map<String, Object> formValues(Workspace workspace, Map<String, String> submitted) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (FormField field : workspace.formFields()) {
            String value = submitted.getOrDefault(field.key(), "").strip();
            if (field.required() && value.isEmpty()) {
                throw new IllegalArgumentException(field.label() + " is required.");
            }
            if ("name".equals(field.key()) && (value.length() > 25 || value.contains("/") || value.contains("\\"))) {
                throw new IllegalArgumentException("Use at most 25 characters and leave out slashes in the category name.");
            }
            Object parsed = switch (field.type()) {
                case "number" -> value.isEmpty() ? null : positiveNumber(field.label(), value);
                case "status" -> Boolean.parseBoolean(value);
                default -> value;
            };
            values.put(field.key(), parsed);
        }
        return values;
    }

    private static void preserveUnchangedAddress(Map<String, Object> values, Map<String, Object> original) {
        List<String> addressFields = List.of("address", "city", "country");
        if (addressFields.stream().allMatch(key -> Objects.equals(text(original, key).strip(), text(values, key)))) {
            addressFields.forEach(values::remove);
        }
    }

    private static int positiveNumber(String label, String value) {
        try {
            int number = Integer.parseInt(value);
            if (number > 0) return number;
        } catch (NumberFormatException ignored) {
            // Use the field label in the validation message.
        }
        throw new IllegalArgumentException(label + " must be a positive whole number.");
    }

    private static String redirectToRecord(RedirectAttributes redirect, Workspace workspace, String key) {
        redirect.addAttribute("memberKey", workspace.key());
        redirect.addAttribute("recordKey", key);
        return "redirect:/workspace/{memberKey}/records/{recordKey}";
    }

    private static Workspace workspace(String key) {
        Workspace workspace = WORKSPACES.get(key);
        if (workspace == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return workspace;
    }

    private static int safeSize(int size) {
        return size == 5 || size == 20 ? size : 10;
    }

    private static TablePage paginate(List<Map<String, Object>> rows, int page, int size) {
        int pages = totalPages(rows.size(), size);
        int current = Math.min(page, pages - 1);
        int from = current * size;
        return new TablePage(rows.subList(from, Math.min(from + size, rows.size())), current, rows.size(), pages);
    }

    private static int totalPages(long total, int size) {
        return (int) Math.max(1, Math.ceil((double) total / size));
    }

    private static boolean isDraft(String recordKey) {
        return recordKey.startsWith("draft-");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> ? (Map<String, Object>) value : Map.of();
    }

    private static List<Map<String, Object>> asMaps(Object value) {
        if (!(value instanceof List<?> items)) return List.of();
        return items.stream().filter(Map.class::isInstance).map(WorkspaceController::asMap).toList();
    }

    private static long number(Object value, long fallback) {
        return value instanceof Number number ? number.longValue() : fallback;
    }

    private static String text(Map<String, Object> row, String field) {
        return Objects.toString(row.get(field), "");
    }

    private static String recordTitle(Workspace workspace, Map<String, Object> row) {
        return switch (workspace.key()) {
            case "customers", "actors" -> (text(row, "firstName") + " " + text(row, "lastName")).strip();
            case "stores" -> "Store " + (isDraft(key(workspace, row)) ? "· " + text(row, "city") : key(workspace, row) + " · " + text(row, "city"));
            default -> text(row, workspace.labelField());
        };
    }

    private static String key(Workspace workspace, Map<String, Object> row) {
        return Objects.toString(row.get(workspace.idField()), null);
    }

    private static void addFields(List<DetailField> fields, Map<String, Object> row, String... definitions) {
        for (String definition : definitions) {
            String[] pair = definition.split("\\|", 2);
            Object value = row.get(pair[1]);
            if (value == null && "active".equals(pair[1])) value = true;
            if (value == null || value.toString().isBlank() || value.toString().startsWith("draft-") && pair[1].equals("id")) continue;
            String display = value instanceof Boolean active ? (active ? "Active" : "Inactive") : value.toString();
            fields.add(new DetailField(pair[0], display));
        }
    }

    private static List<Column> columns(String... definitions) {
        return java.util.Arrays.stream(definitions).map(definition -> {
            String[] pair = definition.split("\\|", 2);
            return new Column(pair[0], pair[1]);
        }).toList();
    }

    private static FormField field(String key, String label, String type, boolean required) {
        return new FormField(key, label, type, required);
    }

    private static String errorMessage(RuntimeException exception) {
        if (exception instanceof IllegalArgumentException) return exception.getMessage();
        if (exception instanceof ResponseStatusException response) return response.getReason();
        if (exception instanceof ResourceAccessException) {
            return "Could not reach the backend. Check that it is running and that the API address is correct.";
        }
        if (exception instanceof RestClientResponseException response) {
            return switch (response.getStatusCode().value()) {
                case 400 -> "The backend rejected these values. Check the form and try again.";
                case 404 -> "This record could not be found.";
                case 409 -> "A record with these values already exists.";
                default -> "The backend could not complete this request.";
            };
        }
        return "The backend could not complete this request.";
    }

    private record Column(String key, String label) {}
    private record DetailField(String label, String value) {}
    private record RelatedSection(String title, List<Column> columns, List<Map<String, Object>> rows, boolean unavailable) {
        public List<Map<String, Object>> preview() {
            return rows.subList(0, Math.min(5, rows.size()));
        }
    }
    private record FormField(String key, String label, String type, boolean required) {}
    private record TablePage(List<Map<String, Object>> rows, int page, long total, int totalPages) {}
    private record Workspace(String key, String owner, String description, String singular, String idField,
            String labelField, boolean sessionOnly, List<Column> columns, List<FormField> formFields) {
        public String apiPath() {
            return "/api/" + key;
        }

        public boolean canArchive() {
            return sessionOnly || "customers".equals(key);
        }
    }
}
