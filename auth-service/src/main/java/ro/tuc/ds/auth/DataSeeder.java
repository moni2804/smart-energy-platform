package ro.tuc.ds.auth;

import java.util.UUID;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates local demo accounts using passwords supplied through the environment. */
@Component
public class DataSeeder implements ApplicationRunner {

    public static final UUID ADMIN_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    public static final UUID CLIENT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private final CredentialRepository repository;

    public DataSeeder(CredentialRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        String adminPassword = requiredEnvironmentValue("SEED_ADMIN_PASSWORD");
        String clientPassword = requiredEnvironmentValue("SEED_CLIENT_PASSWORD");
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        repository.save(new Credential(ADMIN_ID, "admin", encoder.encode(adminPassword), "ADMIN"));
        repository.save(new Credential(CLIENT_ID, "client", encoder.encode(clientPassword), "CLIENT"));
    }

    private static String requiredEnvironmentValue(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Set " + name + " before starting auth-service with an empty credentials database");
        }
        return value;
    }
}
