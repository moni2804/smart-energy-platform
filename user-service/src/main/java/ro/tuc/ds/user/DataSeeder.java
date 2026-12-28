package ro.tuc.ds.user;

import java.util.UUID;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Demo profiles - ids match the credentials seeded by auth-service. */
@Component
public class DataSeeder implements ApplicationRunner {

    private final UserRepository repository;

    public DataSeeder(UserRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        repository.save(new User(UUID.fromString("11111111-1111-1111-1111-111111111111"),
                "admin", "Administrator", "admin@ems.local", "Cluj-Napoca", 35, "ADMIN"));
        repository.save(new User(UUID.fromString("22222222-2222-2222-2222-222222222222"),
                "client", "Demo Client", "client@ems.local", "Cluj-Napoca", 28, "CLIENT"));
    }
}
