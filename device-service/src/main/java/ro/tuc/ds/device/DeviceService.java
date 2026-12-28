package ro.tuc.ds.device;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import ro.tuc.ds.device.Dtos.DeviceRequest;
import ro.tuc.ds.device.Dtos.DeviceResponse;

@Service
public class DeviceService {

    private final DeviceRepository repository;
    private final RestClient restClient;
    private final String userServiceUrl;

    public DeviceService(DeviceRepository repository, RestClient restClient,
                         @Value("${app.user-service.url}") String userServiceUrl) {
        this.repository = repository;
        this.restClient = restClient;
        this.userServiceUrl = userServiceUrl;
    }

    public List<DeviceResponse> findAll() {
        return repository.findAll().stream().map(DeviceResponse::of).toList();
    }

    public List<DeviceResponse> findByUser(UUID userId) {
        return repository.findByUserId(userId).stream().map(DeviceResponse::of).toList();
    }

    public DeviceResponse findById(UUID id) {
        return DeviceResponse.of(get(id));
    }

    public DeviceResponse create(DeviceRequest r) {
        if (r.userId() != null) {
            checkUserExists(r.userId());
        }
        return DeviceResponse.of(repository.save(new Device(UUID.randomUUID(), r.name(), r.description(),
                r.manufacturer(), r.maxConsumption(), r.userId())));
    }

    public DeviceResponse update(UUID id, DeviceRequest r) {
        Device d = get(id);
        if (r.userId() != null && !r.userId().equals(d.getUserId())) {
            checkUserExists(r.userId());
        }
        d.setName(r.name());
        d.setDescription(r.description());
        d.setManufacturer(r.manufacturer());
        d.setMaxConsumption(r.maxConsumption());
        d.setUserId(r.userId());
        return DeviceResponse.of(repository.save(d));
    }

    public void delete(UUID id) {
        get(id);
        repository.deleteById(id);
    }

    public DeviceResponse assign(UUID deviceId, UUID userId) {
        Device d = get(deviceId);
        checkUserExists(userId);
        d.setUserId(userId);
        return DeviceResponse.of(repository.save(d));
    }

    public DeviceResponse unassign(UUID deviceId) {
        Device d = get(deviceId);
        d.setUserId(null);
        return DeviceResponse.of(repository.save(d));
    }

    /** Called by user-service when a user is deleted. */
    @Transactional
    public void unassignAllFromUser(UUID userId) {
        List<Device> devices = repository.findByUserId(userId);
        devices.forEach(d -> d.setUserId(null));
        repository.saveAll(devices);
    }

    private Device get(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Device not found: " + id));
    }

    private void checkUserExists(UUID userId) {
        try {
            restClient.get().uri(userServiceUrl + "/internal/users/{id}", userId).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.NotFound e) {
            throw new ApiException(HttpStatus.NOT_FOUND, "User not found: " + userId);
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "User service unavailable: " + e.getMessage());
        }
    }
}
