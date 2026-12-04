package minhdoswe.tickgeek.module.auth.user;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

class UserServiceTest {

    private static final UUID USER_ID = UUID.fromString("0193f0b2-0000-7000-8000-000000000001");

    private final UserRepository users = mock(UserRepository.class);
    private final UserService service = new UserService(users);

    /**
     * Proves the main page gets the account's own name and email.
     * <p>
     * Cases: existing account → its id, email, first and last name
     * (specs/004-complete-registration/research.md R6; spec FR-011).
     */
    @Test
    void returnsTheAccount() {
        // Given: an account
        User user = User.create("ana@example.com", "Ana", "Nguyen");
        User stored = spy(user);
        when(stored.getId()).thenReturn(USER_ID);
        when(users.findById(USER_ID)).thenReturn(Optional.of(stored));

        // When / Then: its fields are returned
        assertThat(service.me(USER_ID)).isEqualTo(new MeResponse(USER_ID, "ana@example.com", "Ana", "Nguyen"));
    }

    /**
     * Proves a token for a deleted account is refused like an ended session.
     * <p>
     * Cases: unknown id → AccountNotFoundException (401 ACCOUNT_NOT_FOUND)
     * (specs/004-complete-registration/contracts/auth-api.md).
     */
    @Test
    void refusesAnUnknownAccount() {
        // Given: no account for the id
        when(users.findById(USER_ID)).thenReturn(Optional.empty());

        // When / Then: the call is refused
        assertThatThrownBy(() -> service.me(USER_ID)).isInstanceOf(AccountNotFoundException.class);
    }
}
