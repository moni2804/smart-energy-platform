package ro.tuc.ds.auth;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.jsonwebtoken.Claims;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import ro.tuc.ds.auth.Dtos.LoginRequest;
import ro.tuc.ds.auth.Dtos.LoginResponse;
import ro.tuc.ds.auth.Dtos.RegisterRequest;

@RestController
@RequestMapping("/auth")
@Tag(name = "Authentication")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "Login: validates credentials and returns a JWT (200) or 401")
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @Operation(summary = "Register a new CLIENT account (201), 409 if the username exists")
    @PostMapping("/register")
    public ResponseEntity<Map<String, UUID>> register(@Valid @RequestBody RegisterRequest request) {
        UUID id = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", id));
    }

    @Operation(summary = "Called by the API gateway (Traefik ForwardAuth) for every protected request. "
            + "Input: Authorization header + X-Forwarded-Method/Uri. Returns 200 (+ X-User-* headers), 401 or 403")
    @GetMapping("/validate")
    public ResponseEntity<Void> validate(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestHeader(value = "X-Forwarded-Method", defaultValue = "GET") String method,
            @RequestHeader(value = "X-Forwarded-Uri", defaultValue = "/") String uri) {
        Claims claims = authService.authenticate(authorization);
        String role = claims.get("role", String.class);
        authService.authorize(role, method, uri);
        return ResponseEntity.ok()
                .header("X-User-Id", claims.getSubject())
                .header("X-User-Role", role)
                .header("X-Username", claims.get("username", String.class))
                .build();
    }
}
