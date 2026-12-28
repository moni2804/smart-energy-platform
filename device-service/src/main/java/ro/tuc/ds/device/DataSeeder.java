package ro.tuc.ds.device;

import java.util.UUID;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Demo devices - two of them assigned to the demo client seeded by the other services. */
@Component
public class DataSeeder implements ApplicationRunner {

    private static final UUID CLIENT_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private final DeviceRepository repository;

    public DataSeeder(DeviceRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        repository.save(new Device(UUID.randomUUID(), "Smart Meter Living", "Living room meter", "Siemens", 5.5, CLIENT_ID));
        repository.save(new Device(UUID.randomUUID(), "Smart Meter Kitchen", "Kitchen meter", "Schneider", 3.2, CLIENT_ID));
        repository.save(new Device(UUID.randomUUID(), "Smart Meter Garage", "Garage meter (unassigned)", "ABB", 7.8, null));
    }
}
