# DS2026 – Assignment 1 – Energy Management System

## 1. Project Overview

The Energy Management System (EMS) is a distributed application built with a microservices architecture. Authenticated users can view and manage smart devices that measure energy consumption.

The system uses the **Request–Reply** communication pattern and runs in Docker containers. The backend components are built with Spring Boot. Each microservice owns a separate MySQL database, and Traefik acts as the reverse proxy and API gateway.

The application supports two roles:

- **ADMIN** – manages users and devices and assigns devices to users.
- **CLIENT** – views the devices assigned to their own account.

## 2. Technologies and Components

| Component | Technologies | Responsibility |
|---|---|---|
| `frontend` | HTML, CSS, JavaScript, Nginx | Web interface for login, registration, and role-specific pages |
| `reverse-proxy` | Traefik v3.6 | Single entry point, HTTP routing, and JWT validation through ForwardAuth |
| `auth-service` | Java, Spring Boot 3, Spring Data JPA, JWT, BCrypt | Registration, authentication, and token issuance and validation |
| `user-service` | Java, Spring Boot 3, Spring Data JPA | User CRUD operations and authentication data synchronization |
| `device-service` | Java, Spring Boot 3, Spring Data JPA | Device CRUD operations and device assignment management |
| Databases | MySQL 8 | Separate storage for authentication, user, and device data |
| Containerization | Docker, Docker Compose | Builds and runs the components in separate containers |

## 3. Requirements

To run the complete system, you need:

- Docker Desktop or Docker Engine;
- Docker Compose (`docker compose` plugin).

You do not need to install Java or Maven locally to run the application with Docker. Java and Maven are used while building the service images.

## 4. Starting the Application

Open a terminal in the project root, where `docker-compose.yml` is located, and run:

```bash
docker compose up --build -d
```

The first build may take a few minutes while Maven downloads the required dependencies.

Check the container status with:

```bash
docker compose ps
```

Follow a service's logs with:

```bash
docker compose logs -f auth-service
```

You can replace `auth-service` with `user-service`, `device-service`, `reverse-proxy`, `frontend`, or a database container name.

### Addresses and Ports

| Component | Address / port | Notes |
|---|---|---|
| Web application | [http://localhost](http://localhost) | User entry point; traffic is routed through Traefik |
| Traefik dashboard | [http://localhost:8080](http://localhost:8080) | Development monitoring interface |
| `auth-db` | `127.0.0.1:3307` | Local access to the authentication database |
| `user-db` | `127.0.0.1:3308` | Local access to the user database |
| `device-db` | `127.0.0.1:3309` | Local access to the device database |

**Important:** `auth-service`, `user-service`, and `device-service` do not publish their ports directly on the host. Other containers can reach them through the Docker `shared-network`; external API requests go through Traefik on port 80. Therefore, addresses such as `http://localhost:8081`, `http://localhost:8082`, and `http://localhost:8083` are not published entry points.

Database ports are bound to `127.0.0.1`, so they are not exposed on every host network interface. Ports 3307–3309 also avoid conflicts with a local MySQL instance using port 3306.

### Stopping the Application

Stop the containers with:

```bash
docker compose down
```

This keeps Docker volumes and database data.

To remove the containers and their database volumes:

```bash
docker compose down -v
```

**Warning:** `-v` deletes persistent data. On the next start, Docker will recreate the volumes and run the SQL initialization scripts against empty databases.

## 5. Demo Accounts

On first startup, the services create demo accounts when the corresponding database has no records. The seeded account names and passwords are defined in the authentication service's `DataSeeder`; avoid using these demo credentials outside a local development environment.

Users can also register from the login page. Public registration creates an account with the `CLIENT` role.

## 6. System Architecture

![Deployment diagram](docs/deployment-diagram.png)

The diagram source is available in PlantUML at `docs/deployment-diagram.puml` and in Graphviz format at `docs/deployment-diagram.dot`.

### Components and Communication

- The browser communicates with Traefik over HTTP. Traefik listens on port 80.
- Traefik routes web interface requests to the `frontend` (Nginx) container.
- Login and registration requests go to `auth-service`.
- Requests to `/api/users` go to `user-service`.
- Requests to `/api/devices` go to `device-service`.
- Each microservice communicates with its own MySQL database.
- Microservices communicate synchronously through REST within the Docker `shared-network`.

### Authentication and Authorization Flow

1. The user submits credentials with `POST /auth/login`.
2. `auth-service` checks the password against the BCrypt hash stored in `auth_db`.
3. If the credentials are valid, the service issues a JWT containing the user ID and information such as the role and username. The configured token lifetime is one hour.
4. The frontend sends the token in the `Authorization: Bearer <token>` header with protected requests.
5. Before forwarding a request to a protected API, Traefik calls the internal `auth-service/auth/validate` endpoint through the ForwardAuth middleware.
6. `auth-service` checks the token signature, expiry, and role permissions. Invalid or expired tokens are rejected, and users without the required permissions are denied access.
7. On success, Traefik forwards the request to the relevant microservice and passes identity headers returned by the authentication service: `X-User-Id`, `X-User-Role`, and `X-Username`.

Gateway access rules:

- `ADMIN` – access to administrative API operations;
- `CLIENT` – access to `GET /api/devices/my` to view their own devices.

The validation endpoint and internal microservice endpoints are not exposed as external routes in Traefik. They are intended for communication within the Docker network.

## 7. Microservice Communication and Synchronization

Each microservice manages its own data and database:

- `auth-service` manages credentials and roles;
- `user-service` manages user profiles;
- `device-service` manages devices and their assignments to users.

Operations involving multiple services use synchronous REST calls:

- **Administrator creates a user:** `user-service` saves the profile and then requests creation of the credentials in `auth-service`. If the second operation fails, the service attempts to roll back the initial change.
- **Client registration:** `auth-service` creates the credentials and then asks `user-service` to create the profile. If profile creation fails, the service attempts to remove the newly created credentials.
- **User update:** credentials (username, role, and optionally password) are updated in `auth-service`, followed by the profile update in `user-service`.
- **User deletion:** assigned devices are unassigned, credentials are deleted, and then the user profile is deleted.
- **Device assignment:** `device-service` checks with `user-service` that the user exists before assigning the device.

The user's UUID is shared by the records in `auth_db.credentials`, `user_db.users`, and the `device_db.devices.user_id` field.

These calls are synchronous and some operations include compensating logic. They do not provide an atomic distributed transaction across all three databases.

## 8. REST API

Except for internal endpoints, the routes below are exposed through Traefik. Access is controlled by authentication and role.

### Auth Service

| Method | Route | Access | Description |
|---|---|---|---|
| `POST` | `/auth/login` | Public | Authenticates a user and returns a JWT and account details |
| `POST` | `/auth/register` | Public | Creates a client account and its associated profile |

Traefik uses `GET /auth/validate` through ForwardAuth. The frontend should not call it directly.

### User Service

| Method | Route | Access | Description |
|---|---|---|---|
| `GET` | `/api/users` | ADMIN | Returns the list of users |
| `GET` | `/api/users/{id}` | ADMIN | Returns the user with the specified ID |
| `POST` | `/api/users` | ADMIN | Creates a user and the associated credentials |
| `PUT` | `/api/users/{id}` | ADMIN | Updates a user's data |
| `DELETE` | `/api/users/{id}` | ADMIN | Deletes a user and handles related data in other services |

### Device Service

| Method | Route | Access | Description |
|---|---|---|---|
| `GET` | `/api/devices` | ADMIN | Returns the list of devices |
| `GET` | `/api/devices/{id}` | ADMIN | Returns a device by ID |
| `GET` | `/api/devices/user/{userId}` | ADMIN | Returns the devices assigned to a user |
| `POST` | `/api/devices` | ADMIN | Creates a device |
| `PUT` | `/api/devices/{id}` | ADMIN | Updates a device |
| `DELETE` | `/api/devices/{id}` | ADMIN | Deletes a device |
| `PUT` | `/api/devices/{id}/assign/{userId}` | ADMIN | Assigns a device to a user |
| `PUT` | `/api/devices/{id}/unassign` | ADMIN | Removes a device assignment |
| `GET` | `/api/devices/my` | CLIENT | Returns devices assigned to the authenticated user |

### OpenAPI / Swagger Documentation

The three microservices include the Springdoc OpenAPI dependency. Their ports are not published on the host, and Traefik does not expose Swagger routes publicly. To access Swagger during development, start the relevant service separately or configure a temporary local route or port mapping. Do not expose microservice ports directly in production.

## 9. Databases and Initialization

The system uses three MySQL 8 containers. Each has a persistent volume and its own SQL initialization script:

| Container | Database | SQL script | Docker volume |
|---|---|---|---|
| `auth-db` | `auth_db` | `db/auth-init.sql` | `auth_db_data` |
| `user-db` | `user_db` | `db/user-init.sql` | `user_db_data` |
| `device-db` | `device_db` | `db/device-init.sql` | `device_db_data` |

Each script is mounted read-only (`:ro`) inside the container at `/docker-entrypoint-initdb.d/init.sql`. The destination name `init.sql` is only the name used inside the container; the host files are the three separate scripts listed above.

Main tables:

- `auth_db.credentials` – `id`, `username`, `password_hash`, `role`;
- `user_db.users` – `id`, `username`, `name`, `email`, `address`, `age`, `role`;
- `device_db.devices` – `id`, `name`, `description`, `manufacturer`, `max_consumption`, `user_id`.

Hibernate uses `ddl-auto=update` to update entity schemas when applications start. Each service's `DataSeeder` adds demo data when its tables are empty. Demo account passwords are stored as BCrypt hashes, not as plaintext in SQL scripts.

## 10. Project Structure

```text
.
├── auth-service/          # Authentication, JWT, and ForwardAuth validation
├── user-service/          # User management
├── device-service/        # Device management and user assignment
├── frontend/              # Web interface (HTML, CSS, JavaScript, and Nginx)
├── db/
│   ├── auth-init.sql      # Initialize auth_db
│   ├── user-init.sql      # Initialize user_db
│   └── device-init.sql    # Initialize device_db
├── docs/
│   ├── deployment-diagram.png
│   ├── deployment-diagram.puml
│   └── deployment-diagram.dot
├── dynamic/
│   └── path.yml           # Traefik routing and ForwardAuth middleware
├── docker-compose.yml     # Containers, network, and volumes
└── traefik.yml            # Main Traefik configuration
```

Each backend microservice follows a layered structure with controllers, services, repositories, entities, and DTOs. API error handling is centralized in `@RestControllerAdvice` classes.

## 11. Configuration and Security Notes

- Traefik uses the `traefik:v3.6` image.
- The `JWT_SECRET` value in `docker-compose.yml` is for demonstration and must be replaced before real use.
- The Traefik dashboard is configured for development with `api.insecure=true`. Do not use this configuration in production.
- MySQL passwords in the Compose file are intended for the lab. Use secrets and strong passwords in a real environment.
- Microservices communicate through Docker service names and internal ports, not through `localhost`.
- Do not publish microservice ports directly on the host if Traefik should remain the only API entry point.

## 12. Submission Checklist

Before submitting:

1. Check that the containers start with `docker compose ps`.
2. Open the application at [http://localhost](http://localhost) and verify that it works.
3. Test authentication for both roles and verify each role's allowed operations.
4. Confirm that backend services are not directly reachable through host-published ports.
5. Push the source code to the GitLab repository using the name required by the assignment: `DS2026_Group_LastName_FirstName_Assignment_Number`.
6. Grant access to the `utcn_dsrl` user or group, as required by the submission instructions.
