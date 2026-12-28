package ro.tuc.ds.auth;

import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class Dtos {

    private Dtos() {
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {
    }

    public record LoginResponse(String token, UUID userId, String username, String role) {
    }

    public record RegisterRequest(
            @NotBlank @Size(min = 3, max = 50) String username,
            @NotBlank @Size(min = 6, max = 100) String password,
            @NotBlank @Size(max = 100) String name,
            @Email String email,
            String address,
            @Min(0) @Max(120) Integer age) {
    }

    /** Used by user-service to create / update credentials (password optional on update). */
    public record InternalCredentialRequest(
            @NotNull UUID id,
            @NotBlank String username,
            String password,
            @NotBlank String role) {
    }

    /** Payload sent to user-service after a self-registration. */
    public record UserProfile(UUID id, String username, String name, String email,
                              String address, Integer age, String role) {
    }
}
