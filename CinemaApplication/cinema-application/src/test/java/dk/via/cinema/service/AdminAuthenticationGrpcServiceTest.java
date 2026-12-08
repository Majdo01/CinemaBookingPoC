package dk.via.cinema.service;

import dk.via.cinema.entity.AdminEntity;
import dk.via.cinema.grpc.AdminLoginRequest;
import dk.via.cinema.grpc.AdminLoginResponse;
import dk.via.cinema.repository.AdminRepository;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * The gRPC endpoint of administrator sign-in: what a successful call answers,
 * and that a rejected one is the same status with the same message whether the
 * email is unknown or the password is wrong.
 */
@ExtendWith(MockitoExtension.class)
class AdminAuthenticationGrpcServiceTest {

  private static final String EMAIL = "admin@cinema.dk";
  private static final String PASSWORD = "CorrectHorseBattery1";

  @Mock
  private AdminRepository adminRepository;

  private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

  private AdminAuthenticationGrpcService grpcService;

  @BeforeEach
  void setUp() {
    grpcService = new AdminAuthenticationGrpcService(
        new AdminAuthenticationService(adminRepository, passwordEncoder));
  }

  @Test
  void successfulAuthenticationAnswersWithTheIdentityAndRole() {
    when(adminRepository.findByEmailIgnoreCase(EMAIL))
        .thenReturn(Optional.of(admin(3L, EMAIL, PASSWORD)));

    CapturingObserver<AdminLoginResponse> observer = new CapturingObserver<>();

    grpcService.authenticate(request(EMAIL, PASSWORD), observer);

    assertNull(observer.error, "a successful sign-in must not report an error");
    assertTrue(observer.completed);
    assertEquals(1, observer.values.size());

    AdminLoginResponse response = observer.values.get(0);

    assertTrue(response.getSuccess());
    assertEquals(3L, response.getAdminId());
    assertEquals(EMAIL, response.getEmail());
    assertEquals(AdminEntity.ROLE_ADMIN, response.getRole());

    // Nothing secret travels back over the wire.
    String sent = response.toString();
    assertFalse(sent.contains(PASSWORD));
    assertFalse(sent.contains("$2"));
  }

  @Test
  void aWrongPasswordReportsUnauthenticatedWithTheGenericMessage() {
    when(adminRepository.findByEmailIgnoreCase(EMAIL))
        .thenReturn(Optional.of(admin(3L, EMAIL, PASSWORD)));

    CapturingObserver<AdminLoginResponse> observer = new CapturingObserver<>();

    grpcService.authenticate(request(EMAIL, "WrongPassword1"), observer);

    StatusRuntimeException error = observer.status();

    assertEquals(Status.Code.UNAUTHENTICATED, error.getStatus().getCode());
    assertEquals(
        AdminAuthenticationService.INVALID_CREDENTIALS_MESSAGE,
        error.getStatus().getDescription());
    assertTrue(observer.values.isEmpty());
    assertFalse(observer.completed);
  }

  @Test
  void anUnknownEmailReportsTheSameStatusAndMessage() {
    when(adminRepository.findByEmailIgnoreCase("nobody@cinema.dk"))
        .thenReturn(Optional.empty());

    CapturingObserver<AdminLoginResponse> observer = new CapturingObserver<>();

    grpcService.authenticate(request("nobody@cinema.dk", PASSWORD), observer);

    StatusRuntimeException error = observer.status();

    assertEquals(Status.Code.UNAUTHENTICATED, error.getStatus().getCode());
    assertEquals(
        AdminAuthenticationService.INVALID_CREDENTIALS_MESSAGE,
        error.getStatus().getDescription());
  }

  @Test
  void missingCredentialsReportInvalidArgumentWithoutTouchingTheDatabase() {
    CapturingObserver<AdminLoginResponse> observer = new CapturingObserver<>();

    grpcService.authenticate(request("   ", ""), observer);

    assertEquals(Status.Code.INVALID_ARGUMENT, observer.status().getStatus().getCode());

    verifyNoInteractions(adminRepository);
  }

  @Test
  void anUnexpectedFailureReportsInternalWithoutDetails() {
    when(adminRepository.findByEmailIgnoreCase(EMAIL))
        .thenThrow(new DataAccessResourceFailureException("database offline"));

    CapturingObserver<AdminLoginResponse> observer = new CapturingObserver<>();

    grpcService.authenticate(request(EMAIL, PASSWORD), observer);

    StatusRuntimeException error = observer.status();

    assertEquals(Status.Code.INTERNAL, error.getStatus().getCode());
    assertFalse(error.getStatus().getDescription().contains("database offline"));
    assertFalse(observer.completed);
  }

  private static AdminLoginRequest request(String email, String password) {
    return AdminLoginRequest.newBuilder()
        .setEmail(email)
        .setPassword(password)
        .build();
  }

  private AdminEntity admin(long id, String email, String rawPassword) {
    AdminEntity entity = new AdminEntity(
        email,
        passwordEncoder.encode(rawPassword),
        AdminEntity.ROLE_ADMIN);
    ReflectionTestUtils.setField(entity, "id", id);

    return entity;
  }

  /** Minimal observer that records what the endpoint publishes. */
  private static final class CapturingObserver<T>
      implements StreamObserver<T> {

    private final List<T> values = new ArrayList<>();
    private Throwable error;
    private boolean completed;

    @Override
    public void onNext(T value) {
      values.add(value);
    }

    @Override
    public void onError(Throwable throwable) {
      this.error = throwable;
    }

    @Override
    public void onCompleted() {
      this.completed = true;
    }

    private StatusRuntimeException status() {
      assertNotNull(error, "expected the call to fail");
      assertTrue(error instanceof StatusRuntimeException,
          "expected a StatusRuntimeException");
      return (StatusRuntimeException) error;
    }
  }
}
