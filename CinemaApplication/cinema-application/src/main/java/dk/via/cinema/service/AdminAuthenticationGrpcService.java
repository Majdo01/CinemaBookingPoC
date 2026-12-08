package dk.via.cinema.service;

import dk.via.cinema.exception.AuthenticationFailedException;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.grpc.AdminAuthenticationServiceGrpc;
import dk.via.cinema.grpc.AdminLoginRequest;
import dk.via.cinema.grpc.AdminLoginResponse;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The gRPC endpoint for administrator sign-in.
 *
 * <p>It forwards the submitted email and password to
 * {@link AdminAuthenticationService} and answers with the administrator's id,
 * email and role. The password and its hash are never part of a response.</p>
 */
@Service
public class AdminAuthenticationGrpcService
    extends AdminAuthenticationServiceGrpc.AdminAuthenticationServiceImplBase {

  private static final Logger log =
      LoggerFactory.getLogger(AdminAuthenticationGrpcService.class);

  private final AdminAuthenticationService adminAuthenticationService;

  public AdminAuthenticationGrpcService(
      AdminAuthenticationService adminAuthenticationService) {
    this.adminAuthenticationService = adminAuthenticationService;
  }

  @Override
  public void authenticate(
      AdminLoginRequest request,
      StreamObserver<AdminLoginResponse> responseObserver) {

    try {
      AdminAuthenticationService.AuthenticatedAdmin admin =
          adminAuthenticationService.authenticate(
              request.getEmail(), request.getPassword());

      AdminLoginResponse response = AdminLoginResponse.newBuilder()
          .setSuccess(true)
          .setMessage("Administrator authenticated.")
          .setAdminId(admin.id() == null ? 0L : admin.id())
          .setEmail(admin.email())
          .setRole(admin.role())
          .build();

      responseObserver.onNext(response);
      responseObserver.onCompleted();

    } catch (InvalidRequestException exception) {
      fail(responseObserver, Status.INVALID_ARGUMENT
          .withDescription(exception.getMessage()));

    } catch (AuthenticationFailedException exception) {
      // Same status and message for an unknown email and a wrong password.
      fail(responseObserver, Status.UNAUTHENTICATED
          .withDescription(AdminAuthenticationService.INVALID_CREDENTIALS_MESSAGE));

    } catch (Exception exception) {
      // The cause stays in the log; the client gets nothing internal.
      log.error("Authenticating an administrator failed", exception);
      fail(responseObserver, Status.INTERNAL
          .withDescription("The administrator could not be authenticated."));
    }
  }

  private static void fail(
      StreamObserver<?> responseObserver,
      Status status) {
    responseObserver.onError(status.asRuntimeException());
  }
}
