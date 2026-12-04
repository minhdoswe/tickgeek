package minhdoswe.tickgeek.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RegistrationPropertiesTest {

    /**
     * Proves the app refuses to start with a name length limit that would refuse every name.
     * <p>
     * Cases: 0 → startup error; 1 and 50 → accepted (specs/004-complete-registration/research.md R15).
     */
    @Test
    void needsRoomForAtLeastOneCharacter() {
        // When / Then: a limit of 0 is rejected
        assertThatThrownBy(() -> new RegistrationProperties(0)).hasMessageContaining("name-max-length");
        // When / Then: the smallest limit and the default are accepted
        assertThat(new RegistrationProperties(1).nameMaxLength()).isEqualTo(1);
        assertThat(new RegistrationProperties(50).nameMaxLength()).isEqualTo(50);
    }
}
