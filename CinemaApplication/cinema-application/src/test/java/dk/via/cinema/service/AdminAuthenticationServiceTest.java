package dk.via.cinema.service;

import dk.via.cinema.entity.AdminEntity;
import dk.via.cinema.exception.AuthenticationFailedException;
import dk.via.cinema.exception.InvalidRequestException;
import dk.via.cinema.repository.AdminRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Administrator credentials: hashing on creation, BCrypt verification on
 * sign-in, and the same failure for an unknown email and a wrong password.
 *
 * <p>A real BCryptPasswordEncoder is used (with its lowest work factor so the
 * tests stay quick), so these tests prove that a stored hash is checked rather
 * than a stored password.</p>
 */
@ExtendWith(MockitoExtension.class)
class AdminAuthenticationServiceTest {

  private static final String EMAIL = "admin@cinema.dk";
  private static final String PASSWORD = "CorrectHorseBattery1";

  @Mock
  private AdminRepository adminRepository;

  private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

  private AdminAuthenticationService service;

  @BeforeEach
  void setUp() {
    service = new AdminAuthenticationService(adminRepository, passwordEncoder);
  }

  @Test
  void correctCredentialsReturnTheAdministrator() {
    when(adminRepository.findByEmailIgnoreCase(EMAIL))
        .thenReturn(Optional.of(admin(3L, EMAIL, PASSWORD, AdminEntity.ROLE_ADMIN)));

    AdminAuthenticationService.AuthenticatedAdmin result =
        service.authenticate(EMAIL, PASSWORD);

    assertEquals(3L, result.id());
    assertEquals(EMAIL, result.email());
    assertEquals(AdminEntity.ROLE_ADMIN, result.role());
  }

  @Test
  void theEmailIsNormalisedBeforeItIsLookedUp() {
    when(adminRepository.findByEmailIgnoreCase(EMAIL))
        .thenReturn(Optional.of(admin(3L, EMAIL, PASSWORD, AdminEntity.ROLE_ADMIN)));

    service.authenticate("  Admin@CINEMA.dk  ", PASSWORD);

    verify(adminRepository).findByEmailIgnoreCase(EMAIL);
  }

  @Test
  void aWrongPasswordIsRejectedWithTheGenericMessage() {
    when(adminRepository.findByEmailIgnoreCase(EMAIL))
        .thenReturn(Optional.of(admin(3L, EMAIL, PASSWORD, AdminEntity.ROLE_ADMIN)));

    AuthenticationFailedException error = assertThrows(
        AuthenticationFailedException.class,
        () -> service.authenticate(EMAIL, "WrongPassword1"));

    assertEquals(
        AdminAuthenticationService.INVALID_CREDENTIALS_MESSAGE, error.getMessage());
  }

  @Test
  void anUnknownEmailIsRejectedWithTheSameMessage() {
    when(adminRepository.findByEmailIgnoreCase("nobody@cinema.dk"))
        .thenReturn(Optional.empty());

    AuthenticationFailedException error = assertThrows(
        AuthenticationFailedException.class,
        () -> service.authenticate("nobody@cinema.dk", PASSWORD));

    assertEquals(
        AdminAuthenticationService.INVALID_CREDENTIALS_MESSAGE, error.getMessage());
  }

  @Test
  void anUnknownEmailAndAWrongPasswordAreIndistinguishable() {
    when(adminRepository.findByEmailIgnoreCase(EMAIL))
        .thenReturn(Optional.of(admin(3L, EMAIL, PASSWORD, AdminEntity.ROLE_ADMIN)));
    when(adminRepository.findByEmailIgnoreCase("nobody@cinema.dk"))
        .thenReturn(Optional.empty());

    AuthenticationFailedException wrongPassword = assertThrows(
        AuthenticationFailedException.class,
        () -> service.authenticate(EMAIL, "WrongPassword1"));
    AuthenticationFailedException unknownEmail = assertThrows(
        AuthenticationFailedException.class,
        () -> service.authenticate("nobody@cinema.dk", PASSWORD));

    assertEquals(wrongPassword.getMessage(), unknownEmail.getMessage());
  }

  @ParameterizedTest
  @CsvSource({
      "'', CorrectHorseBattery1",
      "'   ', CorrectHorseBattery1",
      "admin@cinema.dk, ''"
  })
  void missingCredentialsAreRejectedAsAnInvalidRequest(
      String email,
      String password) {

    assertThrows(
        InvalidRequestException.class,
        () -> service.authenticate(email, password));

    verifyNoInteractions(adminRepository);
  }

  @Test
  void aNewAdministratorIsStoredAsABcryptHashAndNeverAsAPassword() {
    when(adminRepository.existsByEmailIgnoreCase(EMAIL)).thenReturn(false);
    when(adminRepository.save(any(AdminEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    service.createAdministrator("  Admin@Cinema.dk ", PASSWORD);

    ArgumentCaptor<AdminEntity> captor =
        ArgumentCaptor.forClass(AdminEntity.class);
    verify(adminRepository).save(captor.capture());

    AdminEntity saved = captor.getValue();

    assertEquals(EMAIL, saved.getEmail());
    assertEquals(AdminEntity.ROLE_ADMIN, saved.getRole());

    assertNotEquals(PASSWORD, saved.getPasswordHash());
    assertFalse(saved.getPasswordHash().contains(PASSWORD));
    // BCrypt hashes start with the algorithm marker and contain their own salt.
    assertTrue(saved.getPasswordHash().startsWith("$2"));
    assertTrue(passwordEncoder.matches(PASSWORD, saved.getPasswordHash()));
  }

  @Test
  void twoAccountsWithTheSamePasswordGetDifferentHashes() {
    when(adminRepository.existsByEmailIgnoreCase(any()))
        .thenReturn(false);
    when(adminRepository.save(any(AdminEntity.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));

    AdminEntity first = service.createAdministrator("first@cinema.dk", PASSWORD);
    AdminEntity second = service.createAdministrator("second@cinema.dk", PASSWORD);

    assertNotEquals(first.getPasswordHash(), second.getPasswordHash());
    assertTrue(passwordEncoder.matches(PASSWORD, first.getPasswordHash()));
    assertTrue(passwordEncoder.matches(PASSWORD, second.getPasswordHash()));
  }

  @Test
  void anExistingAddressIsNotGivenASecondAccount() {
    when(adminRepository.existsByEmailIgnoreCase(EMAIL)).thenReturn(true);

    assertThrows(
        InvalidRequestException.class,
        () -> service.createAdministrator(EMAIL, PASSWORD));

    verify(adminRepository, never()).save(any(AdminEntity.class));
  }

  @Test
  void aPasswordShorterThanTheMinimumIsRejected() {
    assertThrows(
        InvalidRequestException.class,
        () -> service.createAdministrator(EMAIL, "short"));

    verify(adminRepository, never()).save(any(AdminEntity.class));
  }

  @Test
  void anInvalidEmailIsRejected() {
    assertThrows(
        InvalidRequestException.class,
        () -> service.createAdministrator("not-an-email", PASSWORD));

    verify(adminRepository, never()).save(any(AdminEntity.class));
  }

  @Test
  void anAccountWithoutTheAdminRoleCannotSignIn() {
    when(adminRepository.findByEmailIgnoreCase(EMAIL))
        .thenReturn(Optional.of(admin(3L, EMAIL, PASSWORD, "STUDENT")));

    AuthenticationFailedException error = assertThrows(
        AuthenticationFailedException.class,
        () -> service.authenticate(EMAIL, PASSWORD));

    assertEquals(
        AdminAuthenticationService.INVALID_CREDENTIALS_MESSAGE, error.getMessage());
  }

  @Test
  void administratorExistsAnswersForTheNormalisedAddress() {
    when(adminRepository.existsByEmailIgnoreCase(EMAIL)).thenReturn(true);

    assertTrue(service.administratorExists("  Admin@Cinema.dk "));
    verify(adminRepository).existsByEmailIgnoreCase(EMAIL);
  }

  private AdminEntity admin(
      long id,
      String email,
      String rawPassword,
      String role) {

    AdminEntity entity = new AdminEntity(
        email, passwordEncoder.encode(rawPassword), role);
    ReflectionTestUtils.setField(entity, "id", id);

    return entity;
  }
}
