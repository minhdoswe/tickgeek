package minhdoswe.tickgeek.module.auth.user;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository users;

    public UserService(UserRepository users) {
        this.users = users;
    }

    @Transactional(readOnly = true)
    public MeResponse me(UUID userId) {
        User user = users.findById(userId).orElseThrow(AccountNotFoundException::new);
        return new MeResponse(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName());
    }
}
