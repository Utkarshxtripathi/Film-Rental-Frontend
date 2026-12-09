package com.filmrental.frontend;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class BackendApiClient {
    private final RestClient client;

    public BackendApiClient(RestClient.Builder builder,
            @Value("${film-rental.api-base-url:http://localhost:8080}") String apiBaseUrl) {
        this.client = builder.baseUrl(apiBaseUrl.replaceAll("/+$", "")).build();
    }

    public Object getPage(String path, String search, int page, int size) {
        return client.get()
                .uri(uri -> uri.path(path)
                        .queryParam("search", "{search}")
                        .queryParam("page", page)
                        .queryParam("size", size)
                        .build(search))
                .retrieve()
                .body(Object.class);
    }

    public Object get(String path, Object... variables) {
        return client.get().uri(path, variables).retrieve().body(Object.class);
    }

    public Object post(String path, Object body) {
        return client.post().uri(path).body(body).retrieve().body(Object.class);
    }

    public Object put(String path, Object body, Object... variables) {
        return client.put().uri(path, variables).body(body).retrieve().body(Object.class);
    }

    public Object patch(String path, Object... variables) {
        return client.patch().uri(path, variables).retrieve().body(Object.class);
    }
}
