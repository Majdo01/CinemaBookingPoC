# UML – Cinema Booking System

Eleven diagrams, all drawn from the code that exists in this repository. Each
diagram type has its own folder:

```text
docs/uml/
├── README.md
├── c1-system-context/
├── c2-container/
├── c3-component/
├── c4-code/
│   ├── tier-1-presentation/
│   ├── tier-2-application/
│   └── tier-3-data/
├── architecture/
├── class-diagrams/
└── sequence-diagrams/
```

| Folder | Contents |
| --- | --- |
| `c1-system-context/` | C4 System Context diagram |
| `c2-container/` | C4 Container diagram |
| `c3-component/` | C4 Component diagram of the C# REST API |
| `c4-code/tier-1-presentation/` | No C4 Code diagrams yet (empty) |
| `c4-code/tier-2-application/` | Four C4 Code diagrams of the application tier |
| `c4-code/tier-3-data/` | Two C4 Code diagrams of the data tier |
| `architecture/` | Uploaded three-tier architecture image and its corrected version |
| `class-diagrams/` | Consolidated UML class diagram |
| `sequence-diagrams/` | UML sequence diagrams |

Every folder holds the `.puml` source and its `.svg` and `.png` exports. The
file names did not change when the folders were introduced.

| File | What it is |
| --- | --- |
| `c1-system-context/system-context-diagram.puml` / `.svg` / `.png` | C4 System Context diagram: the two user roles and the system |
| `c2-container/container-diagram.puml` / `.svg` / `.png` | C4 Container diagram: Blazor, C# API, Java application, PostgreSQL |
| `c3-component/component-diagram.puml` / `.svg` / `.png` | C4 Component diagram of the C# REST API |
| `c4-code/tier-2-application/code-movie-proposal-management.puml` / `.svg` / `.png` | C4 Code diagram: movie proposal management (Tier 2) |
| `c4-code/tier-2-application/code-voting-management.puml` / `.svg` / `.png` | C4 Code diagram: voting management (Tier 2) |
| `c4-code/tier-2-application/code-reservation-management.puml` / `.svg` / `.png` | C4 Code diagram: reservation management (Tier 2) |
| `c4-code/tier-2-application/code-administrator-authentication.puml` / `.svg` / `.png` | C4 Code diagram: administrator authentication (Tier 2) |
| `c4-code/tier-3-data/code-database-entity-model.puml` / `.svg` / `.png` | C4 Code diagram: database persistence and entity model (Tier 3) |
| `c4-code/tier-3-data/code-repositories-and-migrations.puml` / `.svg` / `.png` | C4 Code diagram: repositories and database migrations (Tier 3) |
| `class-diagrams/class-diagram.puml` / `.svg` / `.png` | One consolidated UML class diagram of the whole system |
| `sequence-diagrams/create-screening-sequence.puml` / `.svg` / `.png` | Create Screening sequence diagram, including the administrator guard and the backend screening rules |

Regenerate the exports after editing a source (PlantUML 1.2025.4 was used;
quarterly releases of `plantuml.jar` from github.com/plantuml/plantuml work).
Run the commands from `docs/uml/`; the paths are relative to that folder:

```bash
cd docs/uml
java -DPLANTUML_LIMIT_SIZE=8192 -jar plantuml.jar -tsvg c1-system-context/system-context-diagram.puml c2-container/container-diagram.puml c3-component/component-diagram.puml c4-code/tier-2-application/code-movie-proposal-management.puml c4-code/tier-2-application/code-voting-management.puml c4-code/tier-2-application/code-reservation-management.puml c4-code/tier-2-application/code-administrator-authentication.puml c4-code/tier-3-data/code-database-entity-model.puml c4-code/tier-3-data/code-repositories-and-migrations.puml class-diagrams/class-diagram.puml sequence-diagrams/create-screening-sequence.puml
java -DPLANTUML_LIMIT_SIZE=8192 -jar plantuml.jar -tpng c1-system-context/system-context-diagram.puml c2-container/container-diagram.puml c3-component/component-diagram.puml c4-code/tier-2-application/code-movie-proposal-management.puml c4-code/tier-2-application/code-voting-management.puml c4-code/tier-2-application/code-reservation-management.puml c4-code/tier-2-application/code-administrator-authentication.puml c4-code/tier-3-data/code-database-entity-model.puml c4-code/tier-3-data/code-repositories-and-migrations.puml class-diagrams/class-diagram.puml sequence-diagrams/create-screening-sequence.puml
```

PlantUML writes each export next to its `.puml` file, so the folder layout stays
the same. Each `.puml` file is standalone and uses no includes, so it can also be
rendered from any other directory when its path is given.

The class diagram selects the ELK layout engine (`!pragma layout elk`, bundled
with PlantUML 1.2025.4) so the three layers stack vertically instead of drifting
side by side. Everything else — black-and-white palette, Arial, rectangular
packages, `«»` stereotypes, multiplicities on every association — is the same
notation the diagram used before.

# C4 diagrams

The C4 diagrams use the official C4 levels (system context, container, component,
code) with the same simple black-and-white style as the UML diagrams: white
rectangles, black borders, short labels. Each C4 box names its level and its real
technology.

## System Context

`c1-system-context/system-context-diagram` shows the software system as one box
and the people who use it:

| Element | What it is |
| --- | --- |
| Student | Anonymous user. Browses screenings, reserves or cancels a seat, and votes for a movie proposal. No account and no login. |
| Administrator | User with an account in the `administrators` table. Signs in, manages screenings, publishes and closes voting sessions, removes proposals, and views reservations. |
| CinemaBookingPoC | The software system: the Blazor web application, the C# REST API, the Java application and its PostgreSQL database. |

There is no external software system. The project has no payment, e-mail,
identity provider or other third-party service, so the diagram has no external
system box. This is checked against the source: the only outbound connections
are from the Blazor client to the C# API, from the C# API to the Java gRPC server,
and from the Java application to PostgreSQL.

## Container

`c2-container/container-diagram` shows the four runnable containers and the real
protocol on each connection:

| Container | Technology | Responsibility |
| --- | --- | --- |
| Blazor Client | ASP.NET Core Blazor Server, .NET 10, `http://localhost:5101` | Renders the student and administrator pages, keeps the administrator token in server memory for the browser tab, and calls the C# REST API. |
| C# REST API | ASP.NET Core Web API, .NET 10, `http://localhost:5287` | Exposes the REST routes, validates requests, checks the ADMIN role on administrator routes, and forwards every call to the Java application over gRPC. |
| Java Application | Spring Boot 4 with Java 25 and gRPC, `localhost:9090` | Implements the gRPC services and the business rules for screenings, reservations, movie proposals and votes. Flyway owns the database schema. |
| PostgreSQL | Database, `localhost:5432`, database `cinema_booking` | Stores screenings, movies, reservations, voting sessions, proposals, votes and administrators. |

Communication shown in the diagram:

| From → To | Protocol |
| --- | --- |
| Student, Administrator → Blazor Client | HTTP(S) in the browser |
| Blazor Client → C# REST API | REST / JSON over HTTP; a bearer token is added on administrator calls by `AdminApiClient` |
| C# REST API → Java Application | gRPC over HTTP/2 on port 9090, with a 10 s deadline on every call |
| Java Application → PostgreSQL | JDBC through Spring Data JPA on port 5432 |

The Blazor client and the C# API never open a database connection. Only the Java
application reads and writes PostgreSQL, which is why the diagram has one arrow
into the database.

## Component (C# REST API)

`c3-component/component-diagram` zooms into the C# REST API, because that
container holds the
routing, the authentication and the gRPC fan-out, and the split is not visible in
the container diagram. It shows real types only:

| Component | Source |
| --- | --- |
| `ScreeningsController`, `ReservationsController`, `AdminReservationsController`, `MoviesController`, `VotingSessionsController`, `MovieVotesController`, `MovieProposalsController`, `AuthController` | `CinemaApi/Controllers/` |
| `ScreeningGrpcService`, `ReservationGrpcService`, `MovieCatalogueGrpcService`, `MovieProposalGrpcService`, `MovieVoteGrpcService`, `VotingResultsGrpcService`, `AdminAuthenticationGrpcService` | `CinemaApi/Services/`; each box names the service interface it implements |
| `JwtTokenService` | `CinemaApi/Services/JwtTokenService.cs`; signs the login token and supplies the validation parameters |
| JWT bearer authentication | The `AddJwtBearer` middleware configured in `CinemaApi/Program.cs`, followed by the `[Authorize(Roles = "ADMIN")]` attributes |

Request validators (`CreateScreeningRequestValidator` and the other classes in
`CinemaApi/Validation`), `GrpcErrorHandler` and the DTOs are left out to keep the
diagram readable. They are listed in the class diagram section below.

## Code (Level 4)

The six code diagrams are grouped by architectural tier inside `c4-code/`, one
folder per tier. Each diagram zooms into one part of the system and shows only
the classes and interfaces that are needed to understand that part.

| Folder | Tier | Diagrams |
| --- | --- | --- |
| `c4-code/tier-1-presentation/` | Tier 1 – Presentation | None yet. The folder is empty on purpose. |
| `c4-code/tier-2-application/` | Tier 2 – Application | Four: movie proposal management, voting management, reservation management, administrator authentication |
| `c4-code/tier-3-data/` | Tier 3 – Data | Two: database persistence and entity model, repositories and database migrations |

### Tier 1 – Presentation

`c4-code/tier-1-presentation/` holds no C4 Code diagram. The Blazor client is
drawn in the container diagram and the class diagram only. No diagram is added
here until a real code-level view of the client exists.

### Tier 2 – Application

The four diagrams in `c4-code/tier-2-application/` expand a component of the C3
component diagram and keep its name in the title. The Java gRPC endpoints are
drawn as outer boxes because the C# components call them; their internal
classes are not part of these diagrams.

#### Movie Proposal Management

`c4-code/tier-2-application/code-movie-proposal-management` expands the `VotingSessionsController`,
`MovieProposalsController`, `IMovieProposalService` and
`MovieProposalGrpcService` boxes of the component diagram. It covers publishing
a voting session with three proposals, closing a session and removing one
proposal, all of them administrator operations.

| Element | Source | Responsibility |
| --- | --- | --- |
| `VotingSessionsController` | `CinemaApi/Controllers/VotingSessionsController.cs` | `POST api/voting-sessions` and `POST api/voting-sessions/{id}/close`; ADMIN role |
| `MovieProposalsController` | `CinemaApi/Controllers/MovieProposalsController.cs` | `DELETE api/movie-proposals/{id}`; ADMIN role |
| `CreateVotingSessionRequestDto`, `CreateMovieProposalDto` | `CinemaApi/DTOs/` | Request body: screening id and the three proposals |
| `CreateVotingSessionRequestValidator` | `CinemaApi/Validation/` | Requires exactly three proposals with different movies and a description of at most 255 characters |
| `IMovieProposalService` | `CinemaApi/Services/IMovieProposalService.cs` | Contract for create, close and remove |
| `MovieProposalGrpcService` | `CinemaApi/Services/MovieProposalGrpcService.cs` | Wraps the generated `MovieProposalServiceClient` with a 10 s deadline |
| `MovieProposalGrpcService` (Java) | `CinemaApplication/.../service/MovieProposalGrpcService.java` | gRPC endpoint; delegates to `MovieProposalService` |

#### Voting Management

`c4-code/tier-2-application/code-voting-management` expands the `VotingSessionsController` vote
route,
the `MovieVotesController`, `IMovieVoteService`, `MovieVoteGrpcService`,
`IVotingResultsService` and `VotingResultsGrpcService` boxes of the component
diagram. The `VotingSessionsController` box appears in this diagram and in the
proposal diagram because the controller owns the proposal routes and the vote
route.

| Element | Source | Responsibility |
| --- | --- | --- |
| `VotingSessionsController` | `CinemaApi/Controllers/VotingSessionsController.cs` | `POST api/voting-sessions/{id}/votes`; checks that the proposal belongs to the session |
| `MovieVotesController` | `CinemaApi/Controllers/MovieVotesController.cs` | Legacy routes `api/movie-votes/proposals`, `POST api/movie-votes` and `GET api/voting-sessions/{id}/results` |
| `SubmitVoteRequestDto` | `CinemaApi/DTOs/SubmitVoteRequestDto.cs` | Request body: proposal id and student e-mail |
| `SubmitVoteRequestValidator` | `CinemaApi/Validation/SubmitVoteRequestValidator.cs` | Proposal id greater than zero, e-mail present, valid and at most 255 characters |
| `IMovieVoteService` | `CinemaApi/Services/IMovieVoteService.cs` | Contract for open proposals, vote and results |
| `MovieVoteGrpcService` | `CinemaApi/Services/MovieVoteGrpcService.cs` | Wraps `MovieVoteServiceClient`, 10 s deadline |
| `IVotingResultsService` | `CinemaApi/Services/IVotingResultsService.cs` | Contract for all voting sessions with their vote counts |
| `VotingResultsGrpcService` | `CinemaApi/Services/VotingResultsGrpcService.cs` | Wraps `VotingResultsServiceClient`, 10 s deadline |
| `MovieVoteGrpcService`, `VotingResultsGrpcService` (Java) | `CinemaApplication/.../service/` | gRPC endpoints; delegate to `MovieVoteService` and `VotingResultsService` |

#### Reservation Management

`c4-code/tier-2-application/code-reservation-management` expands the `ReservationsController`,
`AdminReservationsController`, `IReservationService` and
`ReservationGrpcService` boxes of the component diagram. It covers the public
seat map, the student's own reservations, the administrator read model and the
two reservation rules that the Java service enforces.

| Element | Source | Responsibility |
| --- | --- | --- |
| `ReservationsController` | `CinemaApi/Controllers/ReservationsController.cs` | `GET` and `POST api/screenings/{id}/reservations`, `GET api/reservations/{email}`, `DELETE api/reservations/{id}?email=…` |
| `AdminReservationsController` | `CinemaApi/Controllers/AdminReservationsController.cs` | `GET api/admin/screenings/{id}/reservations` with student details; ADMIN role |
| `CreateReservationRequestDto` | `CinemaApi/DTOs/CreateReservationRequestDto.cs` | Name, e-mail and seat number |
| `CreateReservationRequestValidator` | `CinemaApi/Validation/CreateReservationRequestValidator.cs` | Required fields, e-mail format, 255-character limits |
| `IReservationService` | `CinemaApi/Services/IReservationService.cs` | Contract for create, seats, by e-mail and cancel |
| `ReservationGrpcService` | `CinemaApi/Services/ReservationGrpcService.cs` | Wraps `ScreeningServiceClient`, 10 s deadline |
| `ScreeningGrpcService` (Java) | `CinemaApplication/.../service/ScreeningGrpcService.java` | gRPC endpoint for the reservation RPCs |
| `ReservationService` (Java) | `CinemaApplication/.../service/ReservationService.java` | Domain rules: free seat, one seat per student, screening not started |

#### Administrator Authentication

`c4-code/tier-2-application/code-administrator-authentication` expands the `AuthController`,
`AdminAuthenticationGrpcService`, `JwtTokenService` and JWT bearer
authentication boxes of the component diagram. It shows the credential check
and the token that the rest of the API validates.

| Element | Source | Responsibility |
| --- | --- | --- |
| `AuthController` | `CinemaApi/Controllers/AuthController.cs` | `POST api/auth/login`; answers 401 for a bad e-mail and for a bad password |
| `AdminLoginRequestDto` | `CinemaApi/DTOs/AdminLoginRequestDto.cs` | E-mail and password |
| `AdminLoginRequestValidator` | `CinemaApi/Validation/AdminLoginRequestValidator.cs` | E-mail and password present, length limits |
| `IAdminAuthenticationService` | `CinemaApi/Services/IAdminAuthenticationService.cs` | Contract for the credential check |
| `AdminAuthenticationGrpcService` | `CinemaApi/Services/AdminAuthenticationGrpcService.cs` | Wraps `AdminAuthenticationServiceClient`, 10 s deadline |
| `IJwtTokenService` | `CinemaApi/Services/IJwtTokenService.cs` | Issues `IssuedToken` (`Token`, `ExpiresAt`) |
| `JwtTokenService` | `CinemaApi/Services/JwtTokenService.cs` | Signs the HS256 token and supplies `CreateValidationParameters` |
| `JwtOptions` | `CinemaApi/Options/JwtOptions.cs` | Issuer, audience, signing key and expiry, bound from the `Jwt` section |
| JWT bearer authentication | `CinemaApi/Program.cs` (`AddJwtBearer`) | Validates the token on every administrator route; the role claim feeds `AdminRoles.Admin` |
| `AdminAuthenticationGrpcService` (Java) | `CinemaApplication/.../service/AdminAuthenticationGrpcService.java` | gRPC endpoint; delegates to `AdminAuthenticationService` and `AdminRepository` |

### Tier 3 – Data

The two diagrams in `c4-code/tier-3-data/` open the data layer of the Java
application and the PostgreSQL database.

#### Database Persistence & Entity Model

`c4-code/tier-3-data/code-database-entity-model` is the C4 Code view of Tier 3. It shows the
seven JPA entities, the table each one maps to, the primary keys and every
foreign key, and the constraints that the Flyway migrations create. Hibernate
is drawn as the persistence provider between the entities and PostgreSQL.

| Element | Source | Responsibility |
| --- | --- | --- |
| `MovieEntity` (`movies`) | `CinemaApplication/.../entity/MovieEntity.java` | Catalogue row: `id` PK, `title` UNIQUE |
| `ScreeningEntity` (`screenings`) | `.../entity/ScreeningEntity.java` | `movie_id` FK to `movies` (nullable for legacy rows), `movie_title` kept as legacy column, `start_time`, `room` |
| `ReservationEntity` (`reservations`) | `.../entity/ReservationEntity.java` | `screening_id` FK NOT NULL; UNIQUE (`screening_id`, `seat_number`) and UNIQUE (`screening_id`, `student_email`) |
| `MovieVotingSessionEntity` (`movie_voting_sessions`) | `.../entity/MovieVotingSessionEntity.java` | `screening_id` FK UNIQUE, so one session per screening; CHECK on `status`; `voting_deadline` |
| `MovieProposalEntity` (`movie_proposals`) | `.../entity/MovieProposalEntity.java` | FKs to session and movie; UNIQUE (`voting_session_id`, `proposal_position`) and UNIQUE (`voting_session_id`, `movie_id`); CHECK on `position` and `status` |
| `MovieVoteEntity` (`movie_votes`) | `.../entity/MovieVoteEntity.java` | FKs to session and proposal; UNIQUE (`voting_session_id`, `student_email`) |
| `AdminEntity` (`administrators`) | `.../entity/AdminEntity.java` | `email` UNIQUE, `password_hash` (BCrypt), CHECK `role IN ('ADMIN')`; no seed row |
| Spring Data JPA / Hibernate | `application.properties` | `ddl-auto=validate`, `open-in-view=false`, schema `public`; the only writer of the database |
| `cinema_booking` | PostgreSQL on `localhost:5432` | Holds the tables and `flyway_schema_history` |

#### Repositories & Database Migrations

`c4-code/tier-3-data/code-repositories-and-migrations` is the second Tier 3 diagram. It
shows the seven Spring Data repositories and the entity each one manages, the
Flyway mechanism, the ten migration files grouped by area, and the order in
which startup migrates, validates the schema and creates the repository beans.

| Element | Source | Responsibility |
| --- | --- | --- |
| `ScreeningRepository` | `.../repository/ScreeningRepository.java` | `existsByStartTimeAndRoom`, `existsByStartTimeAndRoomAndIdNot` |
| `ReservationRepository` | `.../repository/ReservationRepository.java` | `findByScreening_IdOrderByIdAsc`, `existsByScreening_IdAndSeatNumber`, `removeByIdAndStudentEmail` (`@Query`) |
| `MovieRepository` | `.../repository/MovieRepository.java` | `findAllByOrderByTitleAsc` |
| `MovieVotingSessionRepository` | `.../repository/MovieVotingSessionRepository.java` | `findByScreening_Id`, `findByStatusOrderByScreening_StartTimeAsc`, `findAllByOrderByScreening_StartTimeDesc` |
| `MovieProposalRepository` | `.../repository/MovieProposalRepository.java` | `findByVotingSession_IdOrderByPositionAsc` |
| `MovieVoteRepository` | `.../repository/MovieVoteRepository.java` | `existsByVotingSession_IdAndStudentEmail`, `countByMovieProposal_Id` |
| `AdminRepository` | `.../repository/AdminRepository.java` | `findByEmailIgnoreCase`, `existsByEmailIgnoreCase` |
| `CinemaApplication` | `.../cinema_application/CinemaApplication.java` | `@EntityScan` on `dk.via.cinema.entity`, `@EnableJpaRepositories` on `dk.via.cinema.repository` |
| Flyway | `application.properties` | `spring.flyway.enabled=true`, `locations=classpath:db/migration`, `schemas=public` |
| Migrations | `CinemaApplication/.../resources/db/migration/` | V1–V2 screenings and seed rows, V3–V4 reservations, V5–V7 voting sessions, proposals and votes, V8 movie catalogue and its foreign keys, V9 administrators, V10 voting deadline and proposal status |
| Hibernate schema validation | `spring.jpa.hibernate.ddl-auto=validate` | Checks the entity mapping against the migrated schema at startup |
| `AdminBootstrap` | `.../config/AdminBootstrap.java` | `ApplicationRunner` that creates the first administrator through `AdminAuthenticationService` and `AdminRepository` |

Ordinary CRUD uses the methods that `JpaRepository` supplies; only the special
reads are declared on the interfaces. Flyway owns the schema, so the diagram
shows no `CREATE TABLE` from Hibernate.

# Architecture diagrams

`architecture/` keeps the uploaded three-tier overview separate from the C4 and
UML diagrams. The original image is kept unchanged, and a corrected version
with a PlantUML source is added next to it.

| File | What it is |
| --- | --- |
| `architecture/architecture.png` | Original uploaded image. Not changed. |
| `architecture/architecture-corrected.puml` / `.svg` / `.png` | Corrected version of the same three-tier view. `architecture-corrected.puml` is the editable source. |

The corrected diagram shows the same three tiers as the original:

| Tier | Contents |
| --- | --- |
| Tier 1 | `CinemaClient` (Blazor Server, `:5101`): `Home.razor`, `ScreeningDto`, `AdminSession` / `AdminApiClient` |
| Tier 2 | `CinemaApi` (ASP.NET Core, `:5287`): REST controllers, JWT bearer authentication for the ADMIN routes, gRPC clients with a 10 s deadline |
| Tier 3 | `cinema-application` (Spring Boot, `:9090`): gRPC server, Spring Data JPA and Flyway; PostgreSQL (`:5432`) with the `cinema_booking` database and its tables |

Connections: HTTP / REST + JSON from the client to the API, with a bearer JWT
on the administrator routes; gRPC from the API to the Java application; JDBC /
JPA from the Java application to PostgreSQL.

## Corrections in `architecture-corrected`

| Element | Original image | Corrected diagram | Evidence in the source |
| --- | --- | --- | --- |
| REST layer | Labelled `Minimal API` | Labelled `REST controllers` | `CinemaApi/Program.cs` calls `AddControllers()` and `MapControllers()`; the eight business controllers are in `CinemaApi/Controllers/`. The only minimal endpoint is the `GET /` health string. |
| Authentication | Not shown | `JWT bearer authentication (ADMIN routes)` in Tier 2 and `bearer JWT on administrator routes` on the HTTP arrow | `CinemaApi/Program.cs` calls `AddJwtBearer`; `AuthController` issues the token and the administrator routes use `[Authorize(Roles = AdminRoles.Admin)]` |
| Client details | `Home.razor`, `ScreeningDto` | The same two items plus `AdminSession` / `AdminApiClient` | `CinemaClient/Services/AdminSession.cs`, `CinemaClient/Services/AdminApiClient.cs`; the token stays in server memory |
| Ports | Not shown | `:5101`, `:5287`, `:9090`, `:5432` | `CinemaClient/Program.cs`, `CinemaApi/Program.cs`, `application.properties` |
| Persistence | `Spring Boot`, `gRPC server`, `JDBC / JPA`, `cinema_booking`, `screenings` | Adds `Spring Data JPA / Flyway` and the full table list | `application.properties` enables Flyway; the repositories and entities are in `dk/via/cinema/repository/` and `dk/via/cinema/entity/` |

The three-tier layout, the tier colours and the direction of the arrows are the
same as in the original image. Every element that was added is present in the
source code; no component, connection or technology is invented.

# Class diagram

`class-diagrams/class-diagram` is one presentation-level diagram with 91 application types in three packages:
Blazor Client (17 classes + 15 view models), C# Web API (32) and Java Backend
(27). The layout is layered: client pages at the top, then the controllers,
service contracts, gRPC clients and DTOs of the API, then the Java gRPC
endpoints, domain services, Spring Data repositories and JPA entities.

## Blazor Client

| Class | Source |
| --- | --- |
| `Home` | `CinemaClient/Components/Pages/Home.razor` |
| `CreateScreening` | `CinemaClient/Components/Pages/Admin/CreateScreening.razor` |
| `EditScreening` | `CinemaClient/Components/Pages/Admin/EditScreening.razor` |
| `CancelScreening` | `CinemaClient/Components/Pages/Admin/CancelScreening.razor` |
| `ProposalManagement` | `CinemaClient/Components/Pages/Admin/ProposalManagement.razor` |
| `Login` | `CinemaClient/Components/Pages/Admin/Login.razor` |
| `RequireAdmin` | `CinemaClient/Components/Pages/Admin/RequireAdmin.razor` |
| `AdminSession`, `AdminApiClient` | `CinemaClient/Services/` |
| `CreateMovieProposals` | `CinemaClient/Components/Pages/Admin/CreateMovieProposals.razor` |
| `VotingResults` | `CinemaClient/Components/Pages/Admin/VotingResults.razor` |
| `ReserveSeat` | `CinemaClient/Components/Pages/Student/ReserveSeat.razor` |
| `CancelReservation` | `CinemaClient/Components/Pages/Student/CancelReservation.razor` |
| `MovieProposals` | `CinemaClient/Components/Pages/Student/MovieProposals.razor` |
| `VoteForMovie` | `CinemaClient/Components/Pages/Student/VoteForMovie.razor` |
| `VotingStatistics` | `CinemaClient/Components/VotingStatistics.razor` |
| `ReservationConfirmationService` | `CinemaClient/Services/ReservationConfirmationService.cs` |
| `ScreeningDto`, `MovieDto`, `MovieProposalDto`, `VotingSessionDto`, `StudentReservationDto`, `ReservedSeatDto`, `ReservationConfirmationDto`, `ReservationResult` | `CinemaClient/Models/` |
| `ReservationFormModel` | `CinemaClient/Models/ReservationFormModel.cs` |
| `ScreeningForm` | `CinemaClient/Components/Pages/Admin/ScreeningForm.cs` |
| `CreateProposalsForm`, `MovieProposalInput` | `CinemaClient/Components/Pages/Admin/CreateProposalsForm.cs` |
| `VoteForm` | `CinemaClient/Components/Pages/Student/VoteForm.cs` |
| `CancelReservationForm` | `CinemaClient/Components/Pages/Student/CancelReservationForm.cs` |
| `AdminLoginForm` | `CinemaClient/Components/Pages/Admin/AdminLoginForm.cs` |

## C# Web API

| Class | Source |
| --- | --- |
| `ScreeningsController` | `CinemaApi/Controllers/ScreeningsController.cs` |
| `ReservationsController` | `CinemaApi/Controllers/ReservationsController.cs` |
| `MoviesController` | `CinemaApi/Controllers/MoviesController.cs` |
| `VotingSessionsController` | `CinemaApi/Controllers/VotingSessionsController.cs` |
| `MovieVotesController` | `CinemaApi/Controllers/MovieVotesController.cs` (legacy routes) |
| `MovieProposalsController` | `CinemaApi/Controllers/MovieProposalsController.cs` |
| `AuthController` | `CinemaApi/Controllers/AuthController.cs` |
| `AdminReservationsController` | `CinemaApi/Controllers/AdminReservationsController.cs` |
| `IScreeningService` | `CinemaApi/Services/IScreeningService.cs` |
| `IReservationService` | `CinemaApi/Services/IReservationService.cs` |
| `IMovieService` | `CinemaApi/Services/IMovieService.cs` |
| `IMovieProposalService` | `CinemaApi/Services/IMovieProposalService.cs` |
| `IMovieVoteService` | `CinemaApi/Services/IMovieVoteService.cs` |
| `IVotingResultsService` | `CinemaApi/Services/IVotingResultsService.cs` |
| `IAdminAuthenticationService`, `IJwtTokenService` | `CinemaApi/Services/` |
| `ScreeningGrpcService` (C#) | `CinemaApi/Services/ScreeningGrpcService.cs` |
| `ReservationGrpcService` | `CinemaApi/Services/ReservationGrpcService.cs` |
| `MovieCatalogueGrpcService` | `CinemaApi/Services/MovieCatalogueGrpcService.cs` |
| `MovieProposalGrpcService` | `CinemaApi/Services/MovieProposalGrpcService.cs` |
| `MovieVoteGrpcService` | `CinemaApi/Services/MovieVoteGrpcService.cs` |
| `VotingResultsGrpcService` | `CinemaApi/Services/VotingResultsGrpcService.cs` |
| `AdminAuthenticationGrpcService` | `CinemaApi/Services/AdminAuthenticationGrpcService.cs` |
| `JwtTokenService` | `CinemaApi/Services/JwtTokenService.cs` |
| `CreateScreeningRequestDto`, `UpdateScreeningRequestDto`, `AdminLoginRequestDto`, `CreateReservationRequestDto`, `CreateVotingSessionRequestDto`, `CreateMovieProposalDto`, `SubmitVoteRequestDto`, `VotingResultDto` | `CinemaApi/DTOs/` |

## Java Backend

| Class | Source |
| --- | --- |
| `ScreeningGrpcService` (Java) | `dk/via/cinema/service/ScreeningGrpcService.java` |
| `MovieCatalogueGrpcService` (Java) | `dk/via/cinema/service/MovieCatalogueGrpcService.java` |
| `MovieProposalGrpcService` (Java) | `dk/via/cinema/service/MovieProposalGrpcService.java` |
| `MovieVoteGrpcService` (Java) | `dk/via/cinema/service/MovieVoteGrpcService.java` |
| `VotingResultsGrpcService` (Java) | `dk/via/cinema/service/VotingResultsGrpcService.java` |
| `AdminAuthenticationGrpcService` (Java) | `dk/via/cinema/service/AdminAuthenticationGrpcService.java` |
| `ScreeningService` | `dk/via/cinema/service/ScreeningService.java` |
| `ReservationService` | `dk/via/cinema/service/ReservationService.java` |
| `MovieService` | `dk/via/cinema/service/MovieService.java` |
| `MovieProposalService` | `dk/via/cinema/service/MovieProposalService.java` |
| `MovieVoteService` | `dk/via/cinema/service/MovieVoteService.java` |
| `VotingResultsService` | `dk/via/cinema/service/VotingResultsService.java` |
| `AdminAuthenticationService` | `dk/via/cinema/service/AdminAuthenticationService.java` |
| `ScreeningRepository`, `ReservationRepository`, `MovieRepository`, `MovieVotingSessionRepository`, `MovieProposalRepository`, `MovieVoteRepository`, `AdminRepository` | `dk/via/cinema/repository/` |
| `ScreeningEntity`, `MovieEntity`, `ReservationEntity`, `MovieVotingSessionEntity`, `MovieProposalEntity`, `MovieVoteEntity`, `AdminEntity` | `dk/via/cinema/entity/` |

## Relationships

| Relationship | Meaning |
| --- | --- |
| `Home`, `CreateScreening`, `EditScreening`, `CancelScreening`, `ProposalManagement`, `Login`, `ReserveSeat`, `CancelReservation`, `MovieProposals`, `VoteForMovie`, `CreateMovieProposals`, `VotingResults` ⇢ controllers | HTTP calls; the label on each arrow names the route(s) the page calls |
| administrator pages ⇢ `RequireAdmin` ⇢ `AdminSession`; pages ⇢ `AdminApiClient` ⇢ `AdminSession` | the guard reads the in-memory session, redirects a signed-out visitor to `admin/login`, and `AdminApiClient` attaches the bearer token to every administrator call; `Login` calls `AuthController` and stores the issued token in `AdminSession` |
| `ScreeningsController` → `IScreeningService`, `ReservationsController` → `IReservationService`, `MoviesController` → `IMovieService`, `VotingSessionsController` → `IMovieProposalService` + `IMovieVoteService` + `IVotingResultsService`, `MovieVotesController` → `IMovieVoteService`, `MovieProposalsController` → `IMovieProposalService`, `AdminReservationsController` → `IReservationService` | constructor-injected services, 1 → 1 |
| `AuthController` → `IAdminAuthenticationService` + `IJwtTokenService`; `AdminAuthenticationGrpcService` ◁·· `IAdminAuthenticationService`; `JwtTokenService` ◁·· `IJwtTokenService` | the controller checks the credentials over gRPC, then `JwtTokenService` signs the ADMIN token that `[Authorize(Roles = AdminRoles.Admin)]` and `RequireAdmin` stand behind |
| `IScreeningService` ◁·· `ScreeningGrpcService` (C#), … | the six C# gRPC wrappers implement the six contracts |
| C# wrappers ⇢ Java gRPC endpoints | gRPC calls to port 9090, labelled with the RPCs each wrapper uses; `AdminAuthenticationGrpcService` uses `Authenticate` |
| Java gRPC endpoints → domain services | constructor injection, 1 → 1 |
| Java domain services → repositories / other services | constructor injection, 1 → 1 (`MovieProposalService` and `VotingResultsService` also use `MovieService` / `MovieVoteService`) |
| repositories — entities | 1 → 0..*, Spring Data manages all rows |
| `ScreeningEntity` → `MovieEntity` | 0..* → 0..1, `@ManyToOne` on `movie_id` (nullable for legacy rows) |
| `ReservationEntity` → `ScreeningEntity` | 0..* → 1, `@ManyToOne` on `screening_id` |
| `MovieVotingSessionEntity` → `ScreeningEntity` | 0..1 → 1, `@OneToOne` on unique `screening_id` |
| `MovieProposalEntity` → `MovieVotingSessionEntity` | 0..* → 1, `@ManyToOne` on `voting_session_id` |
| `MovieProposalEntity` → `MovieEntity` | 0..* → 1, `@ManyToOne` on `movie_id` |
| `MovieVoteEntity` → `MovieVotingSessionEntity` | 0..* → 1, `@ManyToOne` on `voting_session_id` |
| `MovieVoteEntity` → `MovieProposalEntity` | 0..* → 1, `@ManyToOne` on `movie_proposal_id` |
| `CreateProposalsForm` ◆— `MovieProposalInput`, `CreateVotingSessionRequestDto` ◆— `CreateMovieProposalDto` | 1 → 3, the three proposals the forms and the API always carry |

## Seats

There is no `Seat` class and the diagram does not invent one. A seat is the
`seatNumber` string (`A1` … `J12`) of the 10 × 12 seat map that `ReserveSeat`
draws; the database enforces `UNIQUE (screening_id, seat_number)` and
`UNIQUE (screening_id, student_email)`, and the legend in the diagram repeats
this.

## Reservation status

Implemented end to end:

* `Home` reads `GET api/screenings`; `ReserveSeat` reads the screening and
  `GET api/screenings/{screeningId}/reservations`, then posts a reservation to
  the same route.
* `ReservationsController` also exposes `GET api/reservations/{email}` and
  `DELETE api/reservations/{id}?email=…`, which `CancelReservation` uses to
  list a student's reservations and delete one that belongs to that student.
* `GET api/screenings/{screeningId}/reservations` is the public seat map. It
  returns only the reservation id, the screening id and the seat number.
* `GET api/admin/screenings/{screeningId}/reservations` is the administrator
  read model: it requires the ADMIN role and returns the student's name and
  e-mail as well.
* Emails are trimmed and lower-cased by the API and the Java service, so the
  student unique constraint is case-insensitive in practice.
* `GrpcErrorHandler` (not drawn) maps `INVALID_ARGUMENT` to 400, `NOT_FOUND` to
  404, `ALREADY_EXISTS` to 409 and `UNAVAILABLE` to 503; unexpected failures
  stay 502 so no server detail reaches the client.

## Movie voting status

`CreateMovieProposals` posts to `POST api/voting-sessions`, which publishes one
session with exactly three proposals and stores status `OPEN`; `MovieProposals`
and `VoteForMovie` read `GET api/voting-sessions`, and `VoteForMovie` posts to
`POST api/voting-sessions/{votingSessionId}/votes`; `VotingResults` reads the
same collection endpoint and shows the counts through `VotingStatistics`.

One vote per student per voting session (`UNIQUE (voting_session_id,
student_email)`), a repeat vote answers 409, and a vote is final: there is no
update or delete route for a vote, so the diagram shows no such method.

`ProposalManagement` uses two further administrator routes:
`POST api/voting-sessions/{votingSessionId}/close` closes a session and
`DELETE api/movie-proposals/{proposalId}` marks one proposal `REMOVED`. Both
require the ADMIN role and reject a repeated action with 409. The class diagram
shows both routes, the controllers and the service methods.

## Administrator functionality

| Requirement | In the code / diagram |
| --- | --- |
| View all reservations for a screening | `ReservationsController.GetReservations` → `IReservationService.GetReservedSeatsAsync` → `ReservationService.getReservationsForScreening` → `ReservationRepository.findByScreening_IdOrderByIdAsc`. Drawn. |
| Update screening details | `ScreeningsController.UpdateScreening` → `IScreeningService.UpdateScreeningAsync` → `ScreeningService.updateScreening` → `ScreeningRepository.save`. `PUT api/screenings/{id}` requires the ADMIN role. Drawn. |
| Cancel a scheduled screening | `ScreeningsController.CancelScreening` → `IScreeningService.CancelScreeningAsync` → `ScreeningService.cancelScreening` → `ScreeningRepository.delete`. `DELETE api/screenings/{id}` requires the ADMIN role. Drawn. |
| Close a voting session or remove a proposal | `VotingSessionsController.CloseVotingSession` and `MovieProposalsController.RemoveMovieProposal` require the ADMIN role and call `MovieProposalService.closeVotingSession` / `removeMovieProposal` through the gRPC `CloseVotingSession` / `RemoveMovieProposal` RPCs. Closing an already closed session and removing an already removed proposal answer 409. Drawn. |

## Screening rules

Create and update apply the same scheduling rules in `ScreeningService`:

* the start time must be a zone-less ISO-8601 local date-time;
* the start time must be in the future;
* the room is always `Auditorium 2`, the cinema's only room;
* no other screening may use the same room and start time
  (`existsByStartTimeAndRoom` / `existsByStartTimeAndRoomAndIdNot`).

A rejected create answers 400 (`INVALID_ARGUMENT`) or 409
(`FAILED_PRECONDITION`), and the page shows the server's message. Update adds
the reservation, voting-session and started-screening rules that only apply to
an existing screening.

## Deliberately simplified

The diagram is meant for a presentation, so it shows the structure only:

* Generated gRPC classes and protobuf messages (`ScreeningServiceClient`,
  `ScreeningServiceImplBase`, `ScreeningList`, `CreateReservationResponse`, …)
  are not drawn; the Java endpoints are shown with their `«Java gRPC endpoint»`
  stereotype instead.
* Request validators (`CreateScreeningRequestValidator`,
  `CreateReservationRequestValidator`,
  `CreateVotingSessionRequestValidator`, `SubmitVoteRequestValidator`),
  `GrpcErrorHandler` and the domain exceptions (`InvalidRequestException`,
  `ResourceNotFoundException`, `ConflictException`,
  `ScreeningUnavailableException`) are not drawn.
* The pages' private nested records (`SessionState`, `SeatSelection`,
  `SeatCell`, `SeatRow`) and the service records
  (`MovieProposalService.MovieProposalInput`, `PublishedProposals`,
  `MovieVoteService.VotingResult`, `VotingResultsService.VotingSessionResult`)
  are not drawn; the services and pages are shown with the attributes and
  methods that matter at this level.
* `JpaRepository`, `Clock`, `Program.cs`, the navigation menu and the database
  tables are not drawn; the entity attributes show the persisted fields.
* Method signatures are shortened: `CancellationToken` parameters,
  `StreamObserver` parameters, return types of repository query methods and
  the gRPC message return types are omitted. Method names, visibility and
  classes are unchanged.
* No planned or unimplemented class is shown.

# Sequence diagram – Create Screening

`sequence-diagrams/create-screening-sequence` is a black-and-white sequence diagram of the first user story. It shows the
`RequireAdmin` check, the ADMIN role check in the API, and the two backend rules
that reject a start time in the past and a slot that is already booked. The
rejections are drawn as alternatives with the gRPC status and the HTTP status
the API answers with.

| Participant | Source |
| --- | --- |
| Student | actor |
| RequireAdmin | `CinemaClient/Components/Pages/Admin/RequireAdmin.razor`, `Services/AdminSession.cs` |
| Blazor Client | `CinemaClient/Components/Pages/Admin/CreateScreening.razor`, `ScreeningForm.cs` |
| C# Web API | `CinemaApi/Controllers/ScreeningsController.cs`, `Validation/CreateScreeningRequestValidator.cs` |
| C# gRPC Client | `CinemaApi/Services/ScreeningGrpcService.cs` |
| Java gRPC Service | `CinemaApplication/.../service/ScreeningGrpcService.java` |
| Business rules | `CinemaApplication/.../service/ScreeningService.java` |
| Screening Repository | `CinemaApplication/.../repository/ScreeningRepository.java` |
| PostgreSQL | `screenings` table, mapped by `ScreeningEntity` |

The page route is `/admin/screenings/create`. The form is validated,
`startTime` is sent as `yyyy-MM-ddTHH:mm:ss` with the `movieId`, the API checks
the bearer token and the ADMIN role, validates the DTO, and calls
`CreateScreeningAsync` over gRPC with a 10 s deadline. The Java service rejects
a start time that is not in the future and a slot that is already booked, then
saves a `ScreeningEntity`; the response returns as HTTP 201.
