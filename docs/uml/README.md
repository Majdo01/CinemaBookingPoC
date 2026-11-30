# UML – Cinema Booking System

Two diagrams, both drawn from the code that exists in this repository:

| File | What it is |
| --- | --- |
| `class-diagram.puml` / `.svg` / `.png` | One consolidated UML class diagram of the whole system |
| `create-screening-sequence.puml` / `.svg` / `.png` | Create Screening sequence diagram (unchanged) |

Regenerate the exports after editing a source (PlantUML 1.2025.4 was used;
quarterly releases of `plantuml.jar` from github.com/plantuml/plantuml work):

```bash
java -DPLANTUML_LIMIT_SIZE=8192 -jar plantuml.jar -tsvg class-diagram.puml create-screening-sequence.puml
java -DPLANTUML_LIMIT_SIZE=8192 -jar plantuml.jar -tpng class-diagram.puml create-screening-sequence.puml
```

# Class diagram

One presentation-level diagram with 14 application classes in three packages:
Blazor Client, C# Web API and Java Backend. The layout is layered: the client at
the top, then the API, then the Java service and its persistence classes.

| Class | Package | Source |
| --- | --- | --- |
| `Home` | Blazor Client | `CinemaClient/Components/Pages/Home.razor` |
| `CreateScreening` | Blazor Client | `CinemaClient/Components/Pages/Admin/CreateScreening.razor` |
| `ReserveSeat` | Blazor Client | `CinemaClient/Components/Pages/Student/ReserveSeat.razor` |
| `ScreeningsController` | C# Web API | `CinemaApi/Controllers/ScreeningsController.cs` |
| `ReservationsController` | C# Web API | `CinemaApi/Controllers/ReservationsController.cs` |
| `IScreeningService` | C# Web API | `CinemaApi/Services/IScreeningService.cs` |
| `IReservationService` | C# Web API | `CinemaApi/Services/IReservationService.cs` |
| `ScreeningGrpcService` (C#) | C# Web API | `CinemaApi/Services/ScreeningGrpcService.cs` |
| `ReservationGrpcService` | C# Web API | `CinemaApi/Services/ReservationGrpcService.cs` |
| `ScreeningGrpcService` (Java) | Java Backend | `dk/via/cinema/service/ScreeningGrpcService.java` |
| `ScreeningRepository` | Java Backend | `dk/via/cinema/repository/ScreeningRepository.java` |
| `ReservationRepository` | Java Backend | `dk/via/cinema/repository/ReservationRepository.java` |
| `ScreeningEntity` | Java Backend | `dk/via/cinema/entity/ScreeningEntity.java` |
| `ReservationEntity` | Java Backend | `dk/via/cinema/entity/ReservationEntity.java` |

## Relationships

| Relationship | Meaning |
| --- | --- |
| `Home`, `CreateScreening`, `ReserveSeat` ⇢ `ScreeningsController` | HTTP calls to `api/screenings` |
| `ReserveSeat` ⇢ `ReservationsController` | HTTP calls to the reservation endpoints |
| `ScreeningsController` → `IScreeningService` | injected service, 1 → 1 |
| `ReservationsController` → `IReservationService` | injected service, 1 → 1 |
| `IScreeningService` ◁·· `ScreeningGrpcService` | the C# wrapper implements the interface |
| `IReservationService` ◁·· `ReservationGrpcService` | the C# wrapper implements the interface |
| C# wrappers ⇢ Java `ScreeningGrpcService` | gRPC calls to port 9090 |
| Java `ScreeningGrpcService` → both repositories | constructor injection, 1 → 1 |
| `ScreeningRepository` — `ScreeningEntity` | 1 → 0..*, Spring Data manages all rows |
| `ReservationRepository` — `ReservationEntity` | 1 → 0..*, Spring Data manages all rows |
| `ReservationEntity` → `ScreeningEntity` | 0..* → 1, `@ManyToOne` on `screening_id` |

## Deliberately simplified

The diagram is meant for a presentation, so it shows the structure only:

* Generated gRPC classes and protobuf messages (`ScreeningServiceClient`,
  `ScreeningServiceImplBase`, `ScreeningList`, `CreateReservationResponse`, …)
  are not drawn.
* Request DTOs, `CreateScreeningRequestValidator`,
  `CreateReservationRequestValidator` and `GrpcErrorHandler` are not drawn.
* `ScreeningForm`, `ReservedSeatDto`, `JpaRepository` and the two database
  tables are not drawn; the entity attributes show the persisted fields.
* Method signatures are shortened: `CancellationToken` parameters,
  `StreamObserver` parameters and the gRPC message return types are omitted.
  Method names, visibility and classes are unchanged.
* No planned or unimplemented class is shown.

## Reservation status

The reservation feature is implemented end to end:

* `ReserveSeat` calls `GET` and `POST api/screenings/{screeningId}/reservations`.
  `ReservationsController` exposes exactly those two routes.
* A reservation stores the seat plus the student's first name, last name and
  email. `V4__add_student_details_to_reservations.sql` adds the columns and a
  unique constraint on `(screening_id, student_email)`, next to the existing
  `(screening_id, seat_number)` constraint.
* Emails are trimmed and lower-cased by the API and the Java service, so the
  student unique constraint is case-insensitive in practice.
* `GrpcErrorHandler` (not drawn) maps `INVALID_ARGUMENT` to 400, `NOT_FOUND` to
  404, `ALREADY_EXISTS` to 409 and `UNAVAILABLE` to 503; unexpected failures
  stay 502 so no server detail reaches the client.

Not drawn: `ReservationFormModel` (client-side validation) and the reservation
sequence, which the task did not cover.

# Sequence diagram – Create Screening

A black-and-white sequence diagram of the first user story only. It is unchanged
by the class-diagram work.

| Participant | Source |
| --- | --- |
| Student | actor |
| Blazor Client | `CinemaClient/Components/Pages/Admin/CreateScreening.razor`, `ScreeningForm.cs` |
| C# Web API | `CinemaApi/Controllers/ScreeningsController.cs`, `Validation/CreateScreeningRequestValidator.cs` |
| C# gRPC Client | `CinemaApi/Services/ScreeningGrpcService.cs` |
| Java gRPC Service | `CinemaApplication/.../service/ScreeningGrpcService.java` |
| Screening Repository | `CinemaApplication/.../repository/ScreeningRepository.java` |
| PostgreSQL | `screenings` table, mapped by `ScreeningEntity` |

The form is validated, `startTime` is sent as `yyyy-MM-ddTHH:mm:ss`, the API
validates the DTO, calls `CreateScreeningAsync` over gRPC with a 10 s deadline,
the Java service saves a `ScreeningEntity` and the response returns as HTTP 201.

Known label inconsistency: step 1 of `create-screening-sequence.puml` says the
page is `/screenings/create`; the implemented route is
`/admin/screenings/create`. The diagram was left unchanged as instructed.
