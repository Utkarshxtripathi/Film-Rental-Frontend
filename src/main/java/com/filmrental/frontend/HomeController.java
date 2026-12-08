package com.filmrental.frontend;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {
    @Value("${film-rental.api-base-url:http://localhost:8080}")
    private String apiBaseUrl;

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("apiBaseUrl", apiBaseUrl.replaceAll("/+$", ""));
        model.addAttribute("members", List.of(
                new TeamMember("films", "Utkarsh", "FILM", "FILM OWNER", "UT", "01", "Film catalogue, cast, categories and copy availability.", "utkarsh.jpg", "portrait-coral"),
                new TeamMember("actors", "Janhavi", "ACTOR", "ACTOR OWNER", "JA", "02", "Actor profiles and the films in their filmography.", "janhavi.jpg", "portrait-blue"),
                new TeamMember("categories", "Ganesh", "CATEGORY", "CATEGORY OWNER", "GA", "03", "Film categories and the titles grouped under each.", "ganesh.jpg", "portrait-gold"),
                new TeamMember("customers", "Ranjan", "CUSTOMER", "CUSTOMER OWNER", "RA", "04", "Customer profiles, rental history and recorded payments.", "ranjan.jpg", "portrait-lilac"),
                new TeamMember("stores", "Vishwanath", "STORE", "STORE OWNER", "VI", "05", "Store summaries, inventory, customers and recent rentals.", "vishwanath.jpg", "portrait-green")));
        return "home";
    }

    public record TeamMember(String key, String name, String table, String role, String initials,
            String number, String description, String photoFile, String portraitClass) {}
}
