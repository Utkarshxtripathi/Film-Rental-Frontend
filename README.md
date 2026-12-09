# Film Rental Frontend

A Spring Boot and Thymeleaf frontend for the five Film Rental System workspaces. The home page keeps the existing five-member design; each workspace now loads records from the backend API.

## Run locally

Use Java 17 or newer and Maven, then run:

```text
mvn spring-boot:run
```

Open `http://localhost:8081` in a browser. The frontend uses port 8081 so the existing Film Rental System backend can continue using port 8080.

## Workspaces and screens

Each member card opens a searchable, paginated table with a record detail view:

- **Utkarsh:** films, cast, categories and store availability
- **Janhavi:** actors and filmographies
- **Ganesh:** categories and their films; add and rename categories
- **Ranjan:** customers, rentals and payments; add, edit and archive customers
- **Vishwanath:** stores, inventory, customers and recent rentals

The frontend server calls the backend, so browser CORS configuration is not needed. The default backend address is `http://localhost:8080`; set `FILM_RENTAL_API_BASE_URL` if it runs elsewhere. Start the MySQL-backed backend before opening a workspace.

## Team photos

Place the portraits in `src/main/resources/static/assets/team/` using these filenames:

- `utkarsh.jpg`
- `janhavi.jpg`
- `ganesh.jpg`
- `ranjan.jpg`
- `vishwanath.jpg`

Until the photos are added, each card shows the member's initials.
