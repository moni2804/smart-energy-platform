package ro.tuc.ds.user;

import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class Dtos {

    private Dtos() {
    }

    /** Body for create / update by an administrator. Password is required on create only. */
    public record UserRequest(
            @NotBlank @Size(min = 3, max = 50) String username,
            @NotBlank @Size(max = 100) String name,
            @Email String email,
            String address,
            @Min(0) @Max(120) Integer age,
            @Pattern(regexp = "ADMIN|CLIENT", message = "must be ADMIN or CLIENT") String role,
            String password) {
    }

    /** Used by auth-service after a self-registration (the id is chosen by auth-service). */
    public record InternalUserRequest(
            @NotNull UUID id,
            @NotBlank String username,
            @NotBlank String name,
            String email,
            String address,
            Integer age,
            @NotBlank String role) {
    }

    public record UserResponse(UUID id, String username, String name, String email,
                               String address, Integer age, String role) {
        public static UserResponse of(User u) {
            return new UserResponse(u.getId(), u.getUsername(), u.getName(), u.getEmail(),
                    u.getAddress(), u.getAge(), u.getRole());
        }
    }

    /** Payload sent to auth-service to keep the credentials in sync. */
    public record CredentialSync(UUID id, String username, String password, String role) {
    }
}
