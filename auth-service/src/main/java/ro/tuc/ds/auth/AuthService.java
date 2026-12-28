package ro.tuc.ds.auth;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import ro.tuc.ds.auth.Dtos.InternalCredentialRequest;
import ro.tuc.ds.auth.Dtos.LoginRequest;
import ro.tuc.ds.auth.Dtos.LoginResponse;
import ro.tuc.ds.auth.Dtos.RegisterRequest;
import ro.tuc.ds.auth.Dtos.UserProfile;

@Service
public class AuthService {

    private final CredentialRepository repository;
    private final JwtService jwtService;
    private final RestClient restClient;
    private final String userServiceUrl;
    private final PasswordEncoder encoder = new BCryptPasswordEncoder();

    public AuthService(CredentialRepository repository, JwtService jwtService, RestClient restClient,
                       @Value("${app.user-service.url}") String userServiceUrl) {
        this.repository = repository;
        this.jwtService = jwtService;
        this.restClient = restClient;
        this.userServiceUrl = userServiceUrl;
    }

    // ------------------------------------------------------------ login / register

    public LoginResponse login(LoginRequest request) {
        Credential c = repository.findByUsername(request.username())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid username or password"));
        if (!encoder.matches(request.password(), c.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
        return new LoginResponse(jwtService.generate(c.getId(), c.getUsername(), c.getRole()),
                c.getId(), c.getUsername(), c.getRole());
    }

    /** Self-registration: always creates a CLIENT; the profile is created in user-service. */
    public UUID register(RegisterRequest r) {
        if (repository.existsByUsername(r.username())) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already exists");
        }
        UUID id = UUID.randomUUID();
        repository.save(new Credential(id, r.username(), encoder.encode(r.password()), "CLIENT"));
        try {
            restClient.post()
                    .uri(userServiceUrl + "/internal/users")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new UserProfile(id, r.username(), r.name(), r.email(), r.address(), r.age(), "CLIENT"))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            repository.deleteById(id); // keep both databases consistent
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not create the user profile: " + e.getMessage());
        }
        return id;
    }

    // ------------------------------------------------- used by the API gateway (ForwardAuth)

    public Claims authenticate(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith("Bearer ")) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Missing or malformed Authorization header");
        }
        try {
            return jwtService.parse(authorizationHeader.substring(7));
        } catch (JwtException | IllegalArgumentException e) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid or expired token");
        }
    }

    /** ADMIN may do everything; CLIENT may only read its own devices. */
    public void authorize(String role, String method, String uri) {
        String path = uri == null ? "" : uri.split("\\?")[0];
        if ("ADMIN".equals(role)) {
            return;
        }
        if ("CLIENT".equals(role) && "GET".equalsIgnoreCase(method)
                && (path.matches("/api/devices/my/?")
                || path.matches("/api/monitoring/history/?"))) {
            return;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "You are not allowed to access this resource");
    }

    // ------------------------------------------------- internal (called by user-service)

    public void createCredential(InternalCredentialRequest r) {
        if (r.password() == null || r.password().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Password is required");
        }
        if (repository.existsByUsername(r.username())) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already exists");
        }
        repository.save(new Credential(r.id(), r.username(), encoder.encode(r.password()), r.role()));
    }

    public void updateCredential(UUID id, InternalCredentialRequest r) {
        Credential c = repository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Credential not found"));
        if (!c.getUsername().equals(r.username()) && repository.existsByUsername(r.username())) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already exists");
        }
        c.setUsername(r.username());
        c.setRole(r.role());
        if (r.password() != null && !r.password().isBlank()) {
            c.setPasswordHash(encoder.encode(r.password()));
        }
        repository.save(c);
    }

    public void deleteCredential(UUID id) {
        repository.deleteById(id);
    }
}
