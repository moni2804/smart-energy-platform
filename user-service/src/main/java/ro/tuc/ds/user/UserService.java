package ro.tuc.ds.user;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import ro.tuc.ds.user.Dtos.CredentialSync;
import ro.tuc.ds.user.Dtos.InternalUserRequest;
import ro.tuc.ds.user.Dtos.UserRequest;
import ro.tuc.ds.user.Dtos.UserResponse;

@Service
public class UserService {

    private final UserRepository repository;
    private final RestClient restClient;
    private final String authUrl;
    private final String deviceUrl;
    private final SyncPublisher syncPublisher;

    public UserService(UserRepository repository, RestClient restClient,
                       @Value("${app.auth-service.url}") String authUrl,
                       @Value("${app.device-service.url}") String deviceUrl, SyncPublisher syncPublisher) {
        this.repository = repository;
        this.restClient = restClient;
        this.authUrl = authUrl;
        this.deviceUrl = deviceUrl;
        this.syncPublisher = syncPublisher;
    }

    public List<UserResponse> findAll() {
        return repository.findAll().stream().map(UserResponse::of).toList();
    }

    public UserResponse findById(UUID id) {
        return UserResponse.of(get(id));
    }

    /** Admin creates a user: profile saved here, credentials created in auth-service (rolled back on failure). */
    public UserResponse create(UserRequest r) {
        if (r.password() == null || r.password().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Password is required");
        }
        if (repository.existsByUsername(r.username())) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already exists");
        }
        String role = r.role() == null ? "CLIENT" : r.role();
        User user = repository.save(new User(UUID.randomUUID(), r.username(), r.name(), r.email(),
                r.address(), r.age(), role));
        try {
            restClient.post()
                    .uri(authUrl + "/auth/internal/credentials")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new CredentialSync(user.getId(), user.getUsername(), r.password(), role))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            repository.delete(user);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not create credentials: " + e.getMessage());
        }
        syncPublisher.userCreated(user);
        return UserResponse.of(user);
    }

    public UserResponse update(UUID id, UserRequest r) {
        User user = get(id);
        if (!user.getUsername().equals(r.username()) && repository.existsByUsername(r.username())) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already exists");
        }
        String role = r.role() == null ? user.getRole() : r.role();
        try { // credentials first: auth-service validates uniqueness too
            restClient.put()
                    .uri(authUrl + "/auth/internal/credentials/{id}", id)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new CredentialSync(id, r.username(), r.password(), role))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not update credentials: " + e.getMessage());
        }
        user.setUsername(r.username());
        user.setName(r.name());
        user.setEmail(r.email());
        user.setAddress(r.address());
        user.setAge(r.age());
        user.setRole(role);
        User saved = repository.save(user);
        syncPublisher.userUpdated(saved);
        return UserResponse.of(saved);
    }

    /** Deleting a user also removes its credentials and un-assigns its devices. */
    public void delete(UUID id) {
        User user = get(id);
        try {
            restClient.delete().uri(deviceUrl + "/internal/devices/user/{id}", id).retrieve().toBodilessEntity();
            restClient.delete().uri(authUrl + "/auth/internal/credentials/{id}", id).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not clean up related data: " + e.getMessage());
        }
        repository.deleteById(id);
        syncPublisher.userDeleted(user);
    }

    /** Profile created by auth-service after a self-registration. */
    public UserResponse createFromRegistration(InternalUserRequest r) {
        if (repository.existsByUsername(r.username())) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already exists");
        }
        User user = repository.save(new User(r.id(), r.username(), r.name(), r.email(), r.address(), r.age(), r.role()));
        syncPublisher.userCreated(user);
        return UserResponse.of(user);
    }

    private User get(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found: " + id));
    }
}
