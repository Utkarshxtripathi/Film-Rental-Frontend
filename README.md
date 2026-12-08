# Film Rental Frontend

A responsive team landing page built with Spring Boot and Thymeleaf. The visible home screen stays focused on the Film Rental System title and five team cards.

## Run locally

Use Java 17 or newer and Maven, then run:

```text
mvn spring-boot:run
```

Open `http://localhost:8081` in a browser. The frontend uses port 8081 so the existing Film Rental System backend can continue using port 8080.

## Workspace links

Each card opens its member's JSON workspace on the backend. The default backend address is `http://localhost:8080`; set `FILM_RENTAL_API_BASE_URL` if it runs elsewhere.

## Team photos

Place the portraits in `src/main/resources/static/assets/team/` using these filenames:

- `utkarsh.jpg`
- `janhavi.jpg`
- `ganesh.jpg`
- `ranjan.jpg`
- `vishwanath.jpg`

Until the photos are added, each card shows the member's initials.

