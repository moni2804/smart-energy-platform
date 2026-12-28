# Smart Energy Management Platform

A distributed Energy Management System (EMS) for managing smart devices, collecting energy measurements, and exploring consumption history. The platform is implemented as independent services connected through REST and RabbitMQ.

## Architecture

![Deployment architecture](docs/deployment-diagram.png)

### Services

| Component | Responsibility |
|---|---|
| `auth-service` | Registration, login, JWT issuance, and token validation |
| `user-service` | User profiles and user synchronization events |
| `device-service` | Device management, assignments, and device synchronization |
| `monitoring-service` | Measurement ingestion, ownership synchronization, and hourly aggregation |
| `frontend` | Browser interface for administrators and clients |
| `device-simulator` | Containerized producer of synthetic measurements |
| `device-simulator-desktop` | Optional standalone desktop measurement producer |
| `rabbitmq` | Measurement and service synchronization message broker |
| `reverse-proxy` | Traefik HTTP routing and JWT ForwardAuth |

Each backend service owns a separate MySQL database. Docker volumes persist database data.

## Technology Stack

- Java 17, Spring Boot 3, Spring Data JPA, and Hibernate
- MySQL 8
- RabbitMQ
- Python and Pika
- HTML, CSS, and JavaScript
- Nginx
- Traefik v3.6
- Docker and Docker Compose
- JWT and BCrypt

## Features

- User registration and JWT authentication
- `ADMIN` and `CLIENT` roles
- User and smart-device management, including device assignments
- REST APIs for synchronous requests
- RabbitMQ events for asynchronous synchronization and measurement delivery
- Asynchronous administrative user and device commands with status polling
- Synthetic measurements and hourly consumption aggregation
- Historical consumption views with date and device filters

## Communication

REST handles authentication, validation, and CRUD requests. External requests pass through Traefik; protected routes use the authentication service through ForwardAuth.

RabbitMQ carries measurements through `device.measurements.queue`. The `ems.synchronization` topic exchange distributes user and device lifecycle events to the durable `device.synchronization.queue` and `monitoring.synchronization.queue` queues. Administrative commands return `202 Accepted` with a `commandId`; the frontend polls until the command succeeds or fails.

## Requirements

- Docker Desktop or Docker Engine with Docker Compose
- Python 3.10+ and Tkinter only if you want to run the optional desktop simulator

Java and Maven are not required on the host when using Docker Compose.

## Run with Docker Compose

1. Create a local environment file:

   ```powershell
   Copy-Item .env.example .env
   ```

   Replace every placeholder with a unique local value, including MySQL and RabbitMQ passwords, the admin and client seed passwords, and a JWT signing secret of at least 32 characters. The seed accounts use the usernames `admin` and `client`; their passwords come only from your local `.env`. Keep `.env` private; it is excluded from Git.

2. Build and start the services:

   ```powershell
   docker compose up --build -d
   ```

3. Open the frontend at [http://localhost](http://localhost). The Traefik dashboard is available at [http://localhost:8080](http://localhost:8080).

4. Follow service startup and diagnose issues with:

   ```powershell
   docker compose ps
   docker compose logs -f
   ```

Stop the stack with `docker compose down`. Add `-v` only when you also intend to delete the database volumes and their data.

## Desktop Measurement Simulator

The desktop producer is optional and can run outside Docker while the Compose stack and RabbitMQ are available. From the repository root on Windows:

```powershell
py -m venv .venv-simulator
.venv-simulator\Scripts\Activate.ps1
py -m pip install -r device-simulator-desktop\requirements.txt
py device-simulator-desktop\simulator_gui.py
```

If PowerShell blocks environment activation, call `.venv-simulator\Scripts\python.exe` directly to install the requirements and launch `device-simulator-desktop\simulator_gui.py`. Enter the RabbitMQ connection settings in the GUI, along with a device UUID that exists in the platform. A user UUID is optional and should match the device assignment when provided. The producer publishes persistent JSON measurements to `device.measurements.queue`; its default interval is 600 seconds. Stop the containerized `device-simulator` with `docker compose stop device-simulator` to avoid duplicate measurements during desktop testing.

## Repository Layout

```text
auth-service/                 Authentication API
user-service/                 User management API
device-service/               Device management API
monitoring-service/           Measurement and aggregation API
device-simulator/             Containerized measurement producer
device-simulator-desktop/     Optional Tkinter producer
db/                           Database initialization scripts
dynamic/                      Traefik dynamic routing configuration
frontend/                     Web application
docs/                         Architecture documentation
docker-compose.yml            Local multi-service deployment
traefik.yml                   Traefik static configuration
.env.example                  Local configuration template
```

## Configuration and Security

Copy `.env.example` to `.env` and replace its example values before starting the stack. Do not commit `.env`, real credentials, signing keys, or production secrets. Use separate strong credentials outside local development and rotate any credential that has been exposed.
