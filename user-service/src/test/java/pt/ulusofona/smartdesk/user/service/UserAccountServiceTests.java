package pt.ulusofona.smartdesk.user.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ulusofona.smartdesk.user.domain.Role;
import pt.ulusofona.smartdesk.user.domain.UserAccount;
import pt.ulusofona.smartdesk.user.exception.UserAccountNotFoundException;
import pt.ulusofona.smartdesk.user.repository.UserAccountRepository;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserAccountServiceTests {

    @Mock
    private UserAccountRepository accounts;

    @InjectMocks
    private UserAccountService service;

    private final UserAccount account = new UserAccount("Ana", "ana@example.test", "test-hash", Role.USER);

    @Test
    void findsAccountById() {
        when(accounts.findById(1L)).thenReturn(Optional.of(account));
        assertThat(service.findById(1L)).isSameAs(account);
    }

    @Test
    void reportsMissingId() {
        when(accounts.findById(2L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.findById(2L))
                .isInstanceOf(UserAccountNotFoundException.class);
    }

    @Test
    void normalizesEmailBeforeLookup() {
        when(accounts.findByEmail("ana@example.test")).thenReturn(Optional.of(account));
        assertThat(service.findByEmail(" Ana@EXAMPLE.test ")).isSameAs(account);
    }

    @Test
    void reportsMissingEmailWithoutEchoingIt() {
        when(accounts.findByEmail("unknown@example.test")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.findByEmail("unknown@example.test"))
                .isInstanceOf(UserAccountNotFoundException.class)
                .hasMessage("User account not found");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void checksNormalizedEmail(boolean registered) {
        when(accounts.existsByEmail("ana@example.test")).thenReturn(registered);
        assertThat(service.existsByEmail(" ANA@example.test ")).isEqualTo(registered);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void rejectsInvalidIdBeforeLookup(Long id) {
        assertThatIllegalArgumentException().isThrownBy(() -> service.findById(id));
        verifyNoInteractions(accounts);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void rejectsMissingEmailBeforeLookup(String email) {
        assertThatIllegalArgumentException().isThrownBy(() -> service.findByEmail(email));
        assertThatIllegalArgumentException().isThrownBy(() -> service.existsByEmail(email));
        verifyNoInteractions(accounts);
    }
}
