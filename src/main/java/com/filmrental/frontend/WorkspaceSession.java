package com.filmrental.frontend;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.SessionScope;

@Component
@SessionScope
public class WorkspaceSession {
    private final Map<String, Map<String, Draft>> drafts = new LinkedHashMap<>();

    public synchronized Map<String, Draft> records(String workspace) {
        return new LinkedHashMap<>(drafts.getOrDefault(workspace, Map.of()));
    }

    public synchronized void save(String workspace, String key, Map<String, Object> row,
            Map<String, Object> original, boolean archived) {
        Map<String, Draft> records = drafts.computeIfAbsent(workspace, ignored -> new LinkedHashMap<>());
        Draft previous = records.get(key);
        Map<String, Object> baseline = previous == null ? original : previous.original();
        records.put(key, new Draft(Collections.unmodifiableMap(new LinkedHashMap<>(row)),
                Collections.unmodifiableMap(new LinkedHashMap<>(baseline)), archived));
    }

    public record Draft(Map<String, Object> row, Map<String, Object> original, boolean archived) {}
}
