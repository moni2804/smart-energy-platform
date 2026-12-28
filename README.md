# Smart Energy Management Platform — Assignment 3

A distributed Energy Management System (EMS) built with Spring Boot microservices, RabbitMQ, MySQL, Docker Compose, and Docker Swarm. Assignment 3 extends the platform with a WebSocket support chat, rule-based and optional Gemini assistance, and device-aware load balancing for replicated monitoring consumers.

## Features

- JWT authentication with `ADMIN` and `CLIENT` roles
- User, device, and device-assignment management
- Independent MySQL databases for authentication, users, devices, and monitoring
- RabbitMQ events for measurements, synchronization, commands, and chat relay
- Hourly energy aggregation and historical consumption views
- Real-time overconsumption notifications sent to the device owner and administrators
- WebSocket customer-support chat with rule-based responses and optional Google Gemini responses
- Consistent-hash load balancing by `device_id` to preserve per-device ordering
- Docker Compose for local development and Docker Swarm for replicated deployment
- Containerized and standalone desktop measurement simulators

## Architecture

| Component | Purpose |
|---|---|
| `auth-service` | Registration, login, JWT issuance, and token validation |
| `user-service` | User profiles and asynchronous user commands |
| `device-service` | Device records, assignments, and asynchronous device commands |
| `monitoring-service` | Measurement ingestion, ownership synchronization, and hourly aggregation |
| `customer-support-service` | WebSocket chat, rule engine, administrator relay, and optional Gemini integration |
| `load-balancer` | Consistent-hash routing to monitoring replicas by device ID |
| `device-simulator` | Containerized producer of synthetic measurements |
| `device-simulator-desktop` | Optional standalone Tkinter measurement producer |
| `frontend` | Browser interface for administrators and clients |
| `rabbitmq` | Message broker for measurements, commands, synchronization, and chat relay |
| `reverse-proxy` | Traefik routing, API gateway, and JWT ForwardAuth |

Each backend service owns its database. Services exchange events through RabbitMQ and do not share database tables.

## Technology Stack

- Java 17 and Spring Boot 3
- Spring Data JPA and Hibernate
- MySQL 8
- RabbitMQ
- Python and Pika
- HTML, CSS, and JavaScript
- Traefik and Nginx
- Docker, Docker Compose, and Docker Swarm
- JWT and BCrypt
- Google Gemini API (optional)

## Requirements

- Docker Desktop or Docker Engine with Docker Compose
- Python 3.10+ and Tkinter only for the optional desktop simulator
- Docker Swarm only for the replicated deployment

Java and Maven are not required on the host when using Docker Compose.

## Local Setup with Docker Compose

1. Copy the environment template:

   ```powershell
   Copy-Item .env.example .env
   ```

2. Edit `.env` and replace the example values with unique local passwords and a JWT secret of at least 32 characters. `GEMINI_API_KEY` is optional; without it, the chat uses its rule-based responses.

3. Build and start the services:

   ```powershell
   docker compose up --build -d
   ```

4. Open the application at [http://localhost](http://localhost). The Traefik dashboard is at [http://localhost:8080](http://localhost:8080), and the RabbitMQ management UI is at [http://localhost:15672](http://localhost:15672).

5. Check service status and logs:

   ```powershell
   docker compose ps
   docker compose logs -f
   ```

The first startup creates the demo `admin` and `client` accounts using `SEED_ADMIN_PASSWORD` and `SEED_CLIENT_PASSWORD` from `.env`. These seed values only apply when the authentication database is empty. The WebSocket chat is available at `/ws`; set `WEBSOCKET_ALLOWED_ORIGINS` to the browser origins used in your environment.

Stop the local stack with `docker compose down`. Add `-v` only when you intend to delete its database and simulator data volumes.

## Desktop Simulator

The desktop producer is optional. Keep the Compose stack and RabbitMQ running, then launch it from the project root on Windows:

```powershell
py -m venv .venv-simulator
.venv-simulator\Scripts\Activate.ps1
py -m pip install -r device-simulator-desktop\requirements.txt
py device-simulator-desktop\simulator_gui.py
```

Enter the RabbitMQ connection settings and a device UUID that exists in the platform. Stop the containerized `device-simulator` if you want to avoid duplicate measurements during desktop testing.

## Docker Swarm

The Swarm deployment uses `docker-stack.yml`. Stop the Compose stack first so its published ports are free. Export the variables from `.env` in the shell, initialize Swarm if it is not already active, and deploy:

```bash
set -a
. ./.env
set +a
docker swarm init
docker stack deploy -c docker-stack.yml ems
docker stack services ems
```

The stack config runs multiple customer-support and monitoring replicas. Monitoring messages are routed by device ID so measurements for one device reach the same consumer. The load balancer remains a single consumer. Each simulator replica handles a separate device partition.

## Security and Configuration

- `.env` is local-only and ignored by Git. Never commit passwords, JWT signing keys, or Gemini API keys.
- The `.env.example` file contains placeholders only. Set a real Gemini key locally if you want AI answers; the key stays on the server and is not sent to the browser.
- The seeded demo account passwords are supplied through environment variables and are not stored in source files.
- Rotate any credential that has been exposed and use separate strong values outside local development.

## Repository Layout

```text
auth-service/                 Authentication API
user-service/                 User management API
device-service/               Device management API
monitoring-service/           Measurement and aggregation API
customer-support-service/     WebSocket chat and AI/rule support
load-balancer/                Device-aware monitoring router
device-simulator/             Containerized measurement producer
device-simulator-desktop/     Optional Tkinter producer
db/                           Database initialization and demo data
dynamic/                      Traefik routes and middleware
frontend/                     Web application
docs/                         Architecture diagrams
docker-compose.yml            Local development stack
docker-stack.yml              Docker Swarm stack
.env.example                  Local configuration template
```
