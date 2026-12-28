package ro.tuc.ds.auth;

import java.util.UUID;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the demo accounts on the first start (admin/admin123, client/client123). */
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
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        repository.save(new Credential(ADMIN_ID, "admin", encoder.encode("admin123"), "ADMIN"));
        repository.save(new Credential(CLIENT_ID, "client", encoder.encode("client123"), "CLIENT"));
    }
}
