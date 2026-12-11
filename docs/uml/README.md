# UML – Cinema Booking System

Two diagrams, both drawn from the code that exists in this repository:

| File | What it is |
| --- | --- |
| `class-diagram.puml` / `.svg` / `.png` | One consolidated UML class diagram of the whole system |
| `create-screening-sequence.puml` / `.svg` / `.png` | Create Screening sequence diagram, including the administrator guard and the backend screening rules |

Regenerate the exports after editing a source (PlantUML 1.2025.4 was used;
quarterly releases of `plantuml.jar` from github.com/plantuml/plantuml work):

```bash
java -DPLANTUML_LIMIT_SIZE=8192 -jar plantuml.jar -tsvg class-diagram.puml create-screening-sequence.puml
java -DPLANTUML_LIMIT_SIZE=8192 -jar plantuml.jar -tpng class-diagram.puml create-screening-sequence.puml
```

The class diagram selects the ELK layout engine (`!pragma layout elk`, bundled
with PlantUML 1.2025.4) so the three layers stack vertically instead of drifting
side by side. Everything else — black-and-white palette, Arial, rectangular
packages, `«»` stereotypes, multiplicities on every association — is the same
notation the diagram used before.

# Class diagram

One presentation-level diagram with 91 application types in three packages:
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

A black-and-white sequence diagram of the first user story. It shows the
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
