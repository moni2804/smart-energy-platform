# DS2026 – Assignment 3 – Energy Management System

## 1. Project Overview

The Energy Management System (EMS) is a distributed application built with a microservices architecture. It allows authenticated users to manage smart energy metering devices, monitor their consumption, and communicate with the administration through a real-time customer support interface.

Assignment 3 extends the asynchronous EMS developed in Assignment 2. The system combines synchronous **Request–Reply** communication through REST with asynchronous **Point-to-Point** and **Publish–Subscribe** messaging through RabbitMQ. It also introduces WebSocket communication, AI-assisted customer support, and load balancing across multiple Monitoring Service replicas. The graded deployment is orchestrated with Docker Swarm, while Docker Compose is provided for local development.

The application supports two roles:

- **ADMIN** – manages user accounts and devices, assigns devices to users, receives support messages, and replies to clients.
- **CLIENT** – views the devices assigned to their account, checks hourly consumption history, receives notifications, and communicates with customer support.

## 2. Technologies and Components

| Component | Technologies | Responsibility |
|---|---|---|
| `frontend` | HTML, CSS, JavaScript, Nginx | Browser interface for authentication, administration, device management, consumption history, chat, and notifications |
| `reverse-proxy` | Traefik v3.6 | Single public entry point, HTTP routing, WebSocket routing, and JWT validation through ForwardAuth |
| `auth-service` | Java 17, Spring Boot 3, Spring Data JPA, JWT, BCrypt | User registration, login, credential verification, token generation, and token validation |
| `user-service` | Java 17, Spring Boot 3, Spring Data JPA, RabbitMQ | User CRUD operations, credential coordination, and user synchronization events |
| `device-service` | Java 17, Spring Boot 3, Spring Data JPA, RabbitMQ | Device CRUD operations, device assignments, and user/device synchronization |
| `monitoring-service` | Java 17, Spring Boot 3, Spring Data JPA, RabbitMQ | Measurement ingestion, hourly consumption aggregation, history queries, and overconsumption detection; deployed as three Swarm replicas |
| `customer-support-service` | Java 17, Spring Boot 3, WebSocket, RabbitMQ, Google Gemini API | Real-time client–admin chat, rule-based chatbot, AI-assisted answers, and live notifications; deployed as two Swarm replicas |
| `load-balancer` | Python, Pika, RabbitMQ | Consumes the central measurement queue and distributes measurements to Monitoring replicas using consistent hashing based on `device_id` |
| `device-simulator` | Python, Pika, RabbitMQ | Generates synthetic energy measurements; three Swarm replicas simulate separate device partitions |
| `device-simulator-desktop` | Python, Tkinter, Pika | Optional standalone desktop application for manually publishing measurements to RabbitMQ |
| Message broker | RabbitMQ 3.13 | Measurement queues, command queues, synchronization exchanges, chat relay, and notification delivery |
| Databases | MySQL 8 | Separate persistent database for Auth, User, Device, and Monitoring services |
| Containerization | Docker, Docker Compose, Docker Swarm | Builds, runs, and orchestrates the application services |

## 3. Requirements

To build and run the complete application, the following tools are required:

- Docker Desktop or Docker Engine;
- Docker Compose v2 (`docker compose`);
- Docker Swarm support for the graded deployment;
- Python 3.10+ and Tkinter only if the optional desktop simulator is used.

Java and Maven do not need to be installed on the host when using Docker. The backend Dockerfiles build the Spring Boot applications and package them into container images.

For AI-assisted answers, a Google Gemini API key is optional. Without a key, the rule-based chatbot and forwarding of unanswered questions to an administrator remain available.

## 4. Starting the Application

### 4.1. Local deployment with Docker Compose

Open a terminal in the project root, where `docker-compose.yml` is located. Create the local environment file:

```powershell
# Windows PowerShell
Copy-Item .env.example .env
```

```bash
# Linux / macOS
cp .env.example .env
```

Update the optional configuration values in `.env`, especially `GEMINI_API_KEY` if AI responses are required. The default simulator interval is 600 seconds (10 minutes). For a faster demonstration, set:

```env
SIMULATOR_INTERVAL_SECONDS=10
```

Build and start the application:

```bash
docker compose up --build -d
```

Check the status of the containers:

```bash
docker compose ps
```

Follow the logs of a specific service:

```bash
docker compose logs -f customer-support-service
```

The Compose configuration runs two Monitoring Service instances, two device simulators, one Customer Support Service instance, and one Load Balancer instance. It is intended for local development and testing; the graded multi-replica deployment is described in Section 11.

### 4.2. Application addresses and ports

| Component | Address / port | Description |
|---|---|---|
| Web application | [http://localhost](http://localhost) | Main application entry point through Traefik |
| Traefik Dashboard | [http://localhost:8080](http://localhost:8080) | Development dashboard |
| RabbitMQ AMQP | `localhost:5672` | Message broker connection |
| RabbitMQ Management | [http://localhost:15672](http://localhost:15672) | RabbitMQ management interface; local Compose credentials are `dsuser` / `dspassword` |
| `auth-db` | `localhost:3307` | Authentication database, for local administration |
| `user-db` | `localhost:3308` | User database, for local administration |
| `device-db` | `localhost:3309` | Device database, for local administration |
| `monitoring-db` | `localhost:3310` | Monitoring database, for local administration |

The MySQL ports are bound to `127.0.0.1` in Docker Compose. Inside the Docker network, services connect to databases through their service names and port `3306`. Backend API ports are not published directly on the host; external HTTP requests pass through Traefik on port `80`.

### 4.3. Stopping the application

Stop the Compose deployment:

```bash
docker compose down
```

This removes the containers and network but preserves named volumes and database data.

To also delete the persistent volumes:

```bash
docker compose down -v
```

**Warning:** `-v` permanently removes the database and simulator state stored in the Compose volumes. Use it only when a complete data reset is intended.

## 5. Demo Accounts

On the first startup, the backend services seed demonstration data when their corresponding tables are empty. The default demonstration accounts are:

| Username | Password | Role | Permissions |
|---|---|---|---|
| `admin` | `admin123` | `ADMIN` | Manage users and devices, assign devices, receive client messages, and reply to clients |
| `client` | `client123` | `CLIENT` | View assigned devices and consumption history, use customer support, and receive notifications |

New users can also register from the login page. Public registration creates a `CLIENT` account. Demonstration credentials are intended only for local laboratory use.

## 6. System Architecture

![Deployment diagram](docs/deployment_diagram.png)

The UML deployment diagram is available in PNG format at `docs/deployment-diagram.png`. Its editable source files are `docs/deployment-diagram.puml` (PlantUML) and `docs/deployment-diagram.dot` (Graphviz).

The architecture contains the frontend, Traefik reverse proxy, four backend microservices, four independent MySQL databases, RabbitMQ, the measurement Load Balancer, and the device simulators. The Swarm deployment runs three Monitoring replicas, three simulator replicas, two Customer Support replicas, and one Load Balancer replica.

### 6.1. Main request flow

- The browser sends HTTP requests to Traefik, which listens on port `80`.
- Traefik routes frontend requests to the Nginx container.
- Authentication requests are routed to `auth-service`.
- User management requests are routed to `user-service`.
- Device management requests are routed to `device-service`.
- Consumption history requests are routed to `monitoring-service`.
- WebSocket connections on `/ws` are routed to `customer-support-service`.
- Each backend service accesses only its own MySQL database.
- RabbitMQ provides asynchronous communication between services and producers.

### 6.2. Authentication and authorization flow

1. The user submits credentials through `POST /auth/login`.
2. `auth-service` verifies the password against the BCrypt hash stored in `auth_db`.
3. If the credentials are valid, the service generates a JWT containing the user's identity and role.
4. The frontend sends the token in the `Authorization: Bearer <token>` header for protected HTTP requests.
5. Traefik invokes the internal Auth Service validation endpoint through the ForwardAuth middleware before forwarding protected requests.
6. The Auth Service validates the token signature, expiration, and permissions.
7. If validation succeeds, Traefik forwards the request to the destination service and passes the validated identity information in request headers.

The main access rules are:

- `ADMIN` – access to administrative user and device operations;
- `CLIENT` – access to the client's own devices and consumption history, as well as customer support.

The internal validation endpoint and internal microservice endpoints are intended for communication inside the Docker network and are not exposed as public API routes.

## 7. Microservice Communication and Synchronization

The application uses REST for synchronous operations and RabbitMQ for asynchronous events and commands.

### 7.1. REST communication

REST is used when a service needs an immediate response, for example:

- login and token validation;
- user registration and credential coordination between Auth Service and User Service;
- validation that a user exists before a device is assigned;
- CRUD requests and consumption history queries.

### 7.2. RabbitMQ synchronization events

User and device lifecycle changes are published as JSON events through the durable topic exchange `ems.synchronization`. The exchange routes events to the interested services through durable queues.

| Operation | Event | Consumer responsibility |
|---|---|---|
| Create user | `USER_CREATED` | Device and Monitoring services receive the user lifecycle event and update their local synchronization data where applicable |
| Update user | `USER_UPDATED` | Device Service updates its locally synchronized user information |
| Delete user | `USER_DELETED` | Device and Monitoring services remove or update related local associations |
| Create device | `DEVICE_CREATED` | Monitoring Service stores the device ownership information required for history queries |
| Update or assign device | `DEVICE_UPDATED` | Monitoring Service updates the device ownership information |
| Delete device | `DEVICE_DELETED` | Monitoring Service removes the corresponding ownership record |

The main synchronization queues are `device.synchronization.queue` and `monitoring.synchronization.queue`. Publishers include an event identifier, event type, entity identifier, and relevant attributes in the JSON message.

These events keep service-owned data synchronized without allowing one microservice to access another microservice's database directly. Event processing is asynchronous; it does not create an atomic distributed transaction across the databases.

### 7.3. Asynchronous administrative commands

Administrative create, update, and delete operations for users and devices are submitted through REST and executed asynchronously by RabbitMQ consumers. The API responds with HTTP `202 Accepted` and a `commandId`. The frontend polls the corresponding command-status endpoint until the command reaches `SUCCEEDED` or `FAILED`.

The command queues are:

- `user.commands.queue`;
- `device.commands.queue`.

Command processing is separate from the synchronization events published after successful database operations.

### 7.4. Measurement delivery

The device simulators publish persistent JSON measurements to `device.measurements.queue`. The Load Balancer is the single consumer of this central queue and forwards each measurement to one of the Monitoring replica queues. Monitoring consumes the assigned messages, updates hourly totals in `monitoring_db`, and publishes an overconsumption event when the configured hourly maximum is exceeded.

## 8. Monitoring and Consumption History

The Monitoring Service receives energy measurements and stores aggregated consumption per device and hour. Timestamps are interpreted using the `Europe/Bucharest` time zone so that the daily history corresponds to the local calendar date, including daylight-saving time changes.

The client dashboard provides:

- a list of the devices assigned to the authenticated client;
- a date selector for historical consumption;
- an hourly consumption chart, with values expressed in kWh;
- an optional device filter to display the history of a specific device.

The history endpoint is:

```http
GET /api/monitoring/history?date=YYYY-MM-DD
```

An optional `deviceId` query parameter filters the results to one device:

```http
GET /api/monitoring/history?date=YYYY-MM-DD&deviceId=UUID
```

If `deviceId` is omitted, the endpoint returns the aggregate history for the client's devices.

### 8.1. Overconsumption notifications

Monitoring compares the hourly energy total of a device with its configured `max_consumption` value. When the hourly total exceeds the threshold, Monitoring publishes an `OVERCONSUMPTION` event through the RabbitMQ notification exchange. An alert is generated once per device and hour when the threshold is crossed.

The notification contains the device identifier, owner identifier, hour, measured consumption, configured maximum, and timestamp. Customer Support delivers the notification in real time to the device owner and administrators; it is not broadcast to unrelated clients.

## 9. Customer Support Service

The Customer Support Service adds real-time communication between clients and administrators through a WebSocket endpoint at `/ws`.

### 9.1. WebSocket chat

- An authenticated client can send a message to customer support.
- Each client message is forwarded to the administrators together with the client's UUID and username.
- An administrator can reply to a selected client.
- Replies are delivered to the corresponding client in real time.
- The frontend reconnects automatically if the WebSocket connection is interrupted.

The browser establishes the connection using the JWT as a query parameter because the standard browser WebSocket API does not allow setting an arbitrary `Authorization` header:

```text
/ws?token=<JWT>
```

The Customer Support Service validates the token with the Auth Service before accepting the connection.

### 9.2. Rule-based chatbot

The `RuleEngine` contains 15 keyword-based rules for common questions about greetings, login, passwords, devices, alerts, consumption history, assignments, accounts, and notifications. Text matching supports Romanian input without requiring diacritics.

When a message matches a rule, the service returns the corresponding predefined answer. If no rule matches, the question can be sent to the AI assistant when Gemini is configured; otherwise it is forwarded to the administrators for a manual response.

### 9.3. AI-assisted answers

The `AiAssistant` component integrates the Google Gemini API. The API key is read from the server-side `GEMINI_API_KEY` environment variable and is never sent to the browser. The model can be selected using `GEMINI_MODEL`.

AI support is optional. When no API key is configured, the rule-based chatbot and administrator handoff continue to work. The Customer Support startup logs indicate whether AI support is enabled or disabled.

### 9.4. Synchronization between Customer Support replicas

In Docker Swarm, two Customer Support replicas can handle separate WebSocket sessions. RabbitMQ fanout exchanges relay chat messages and notifications between the replicas so that a message received by one instance can be delivered to a client or administrator connected to another instance.

The relevant exchanges are:

- `ems.chat.relay` – relays chat messages between Customer Support replicas;
- `ems.notifications` – distributes Monitoring notifications to Customer Support replicas.

## 10. Load Balancing

The Load Balancer distributes measurements from the central `device.measurements.queue` to the dedicated queues of the Monitoring replicas.

The implementation uses **consistent hashing based on `device_id`**, rather than round-robin distribution. This provides two important properties:

- measurements belonging to the same device are routed to the same Monitoring replica;
- different devices can be distributed across the available Monitoring replicas.

Keeping measurements for one device on the same replica preserves the processing order and avoids concurrent updates to the same hourly aggregation from different replicas.

In Swarm, each Monitoring task uses its task slot to select its queues:

| Monitoring task slot | Measurement queue | Synchronization queue |
|---|---|---|
| `1` | `monitoring.ingest.1` | `monitoring.synchronization.queue.1` |
| `2` | `monitoring.ingest.2` | `monitoring.synchronization.queue.2` |
| `3` | `monitoring.ingest.3` | `monitoring.synchronization.queue.3` |

The `MONITORING_REPLICAS` value configured in the Load Balancer must match the number of Monitoring Service replicas.

## 11. Docker Swarm Deployment

Docker Compose is used for local development. The graded deployment is defined in `docker-stack.yml` and uses Docker Swarm services, overlay networking, persistent volumes, and Swarm configs.

### 11.1. Build the images

From the project root, build the application images:

```bash
docker compose build
```

### 11.2. Initialize Docker Swarm

Initialize Swarm once on the Docker host if it has not already been initialized:

```bash
docker swarm init
```

### 11.3. Configure optional environment variables

Docker Stack deployment does not automatically load the `.env` file. Set the required variables in the shell before deployment if you want to configure Gemini, the simulator interval, or allowed WebSocket origins.

PowerShell example:

```powershell
$env:GEMINI_API_KEY="your-gemini-api-key"
$env:GEMINI_MODEL="gemini-3.5-flash-lite"
$env:SIMULATOR_INTERVAL_SECONDS="10"
$env:WEBSOCKET_ALLOWED_ORIGINS="http://localhost,http://127.0.0.1"
```

On Linux/macOS, use `export VARIABLE=value` for the corresponding variables. The Gemini key is optional; the simulator interval defaults to 600 seconds.

### 11.4. Deploy the stack

Deploy the application under the stack name `ems`:

```bash
docker stack deploy -c docker-stack.yml ems
```

Check the deployed services and tasks:

```bash
docker stack services ems
docker stack ps ems
```

The expected replica counts for the main scalable services are:

| Swarm service | Replicas |
|---|---:|
| `ems_monitoring-service` | 3 |
| `ems_device-simulator` | 3 |
| `ems_customer-support-service` | 2 |
| `ems_load-balancer` | 1 |

The Load Balancer intentionally runs as a single replica because it is the single consumer of the central measurement queue.

### 11.5. Scaling Monitoring

To change the number of Monitoring replicas, update both `monitoring-service.deploy.replicas` and the `MONITORING_REPLICAS` environment variable of the Load Balancer in `docker-stack.yml`. The Monitoring queue names are generated from the Swarm task slot. Redeploy the stack after editing the file:

```bash
docker stack deploy -c docker-stack.yml ems
```

The number of simulator replicas and `SIMULATOR_COUNT` must also match. Each simulator uses its Swarm task slot and device partitioning to avoid publishing duplicate measurements for the same device.

### 11.6. Swarm deployment notes

- Docker Swarm does not support Compose's `depends_on` startup conditions. Services may start before their databases or RabbitMQ are ready and are configured to restart until dependencies become available.
- Traefik configuration and SQL initialization scripts are distributed using Docker Swarm configs.
- The Swarm deployment uses an overlay network named `shared-network`.
- MySQL ports are not published in the Swarm stack. Use `docker exec` inside the database container for administrative operations and database dumps.
- For a multi-node Swarm cluster, build and push the images to a container registry, then update the image references in `docker-stack.yml` so every node can pull them.

### 11.7. Useful monitoring commands

```bash
docker service logs -f ems_load-balancer
docker service logs -f ems_monitoring-service
docker service logs -f ems_customer-support-service
docker service logs -f ems_device-simulator
```

To inspect RabbitMQ queues from the RabbitMQ container:

```bash
docker exec $(docker ps -q -f name=ems_rabbitmq) rabbitmqctl list_queues name messages consumers
```

To remove the Swarm stack:

```bash
docker stack rm ems
```

Removing the stack does not automatically remove the named volumes. Manage persistent volumes separately if a complete reset is required.

## 12. Databases and Initialization

The system uses four MySQL 8 databases. Each backend service owns its database and has a dedicated initialization script.

| Container | Database | Initialization script | Docker volume |
|---|---|---|---|
| `auth-db` | `auth_db` | `db/auth-init.sql` | `auth_db_data` |
| `user-db` | `user_db` | `db/user-init.sql` | `user_db_data` |
| `device-db` | `device_db` | `db/device-init.sql` | `device_db_data` |
| `monitoring-db` | `monitoring_db` | `db/monitoring-init.sql` | `monitoring_db_data` |

The main tables include:

- `auth_db.credentials` – user credentials, password hashes, and roles;
- `user_db.users` – user profile information;
- `device_db.devices` – device information, maximum consumption, and user assignment;
- `monitoring_db.hourly_consumption` – hourly energy totals per device;
- `monitoring_db.device_owners` – locally synchronized device ownership information.

Docker Compose mounts the SQL scripts read-only into `/docker-entrypoint-initdb.d/`. Docker Swarm distributes the scripts using Swarm configs. The initialization scripts are executed by MySQL when the corresponding data directory is empty. Existing named volumes are not reinitialized on every startup.

Hibernate updates entity schemas when the services start. Demonstration data is inserted by the backend seeders when the corresponding tables are empty.

### 12.1. Database dumps

The SQL files in `db/` are initialization scripts, not necessarily a dump of the current running databases. To create database dumps from a running Compose deployment, execute:

```powershell
New-Item -ItemType Directory -Force db\dumps

docker compose exec -T auth-db mysqldump -uroot -proot --databases auth_db > db/dumps/auth_db.sql
docker compose exec -T user-db mysqldump -uroot -proot --databases user_db > db/dumps/user_db.sql
docker compose exec -T device-db mysqldump -uroot -proot --databases device_db > db/dumps/device_db.sql
docker compose exec -T monitoring-db mysqldump -uroot -proot --databases monitoring_db > db/dumps/monitoring_db.sql
```

For a Swarm deployment, run `mysqldump` inside the relevant database container using `docker exec`.

## 13. Project Structure

```text
.
├── auth-service/                 # Authentication, JWT, and ForwardAuth validation
├── user-service/                 # User management and synchronization events
├── device-service/               # Device management and assignments
├── monitoring-service/            # Measurement ingestion and hourly aggregation
├── customer-support-service/      # WebSocket chat, chatbot, AI, and notifications
├── load-balancer/                 # Consistent-hash measurement distribution
├── device-simulator/              # Containerized measurement producers
├── device-simulator-desktop/      # Optional standalone Tkinter producer
├── frontend/                      # Browser application and Nginx configuration
├── db/                             # MySQL initialization scripts and sample data
├── dynamic/                        # Traefik dynamic routing configurations
├── docs/                           # UML deployment diagram and source files
├── docker-compose.yml              # Local development deployment
├── docker-stack.yml                # Docker Swarm deployment
├── traefik.yml                     # Traefik configuration for Compose
├── traefik-swarm.yml               # Traefik configuration for Swarm
└── .env.example                    # Local environment variable template
```

Each Spring Boot microservice uses a layered structure with controllers, services, repositories, entities, and DTOs. API exception handling is centralized in exception handler classes.

## 14. Configuration and Security Notes

- Replace demonstration passwords and signing keys before using the application outside the laboratory environment.
- Keep `.env` private and do not commit real API keys, passwords, or JWT signing secrets to Git.
- Configure a strong `JWT_SECRET` and unique database and RabbitMQ credentials for a non-demo deployment.
- The Traefik dashboard is configured for development with insecure access. Do not expose it publicly in a production environment.
- WebSocket connections are authenticated during the handshake. The service validates the JWT before accepting the session.
- `WEBSOCKET_ALLOWED_ORIGINS` restricts the origins allowed to establish WebSocket connections.
- The WebSocket message size is limited, and frontend chat messages are rendered as text rather than HTML.
- Notification delivery is restricted to the device owner and administrators.
- The Gemini API key is stored on the server and must never be embedded in frontend code.
- For production deployment, use HTTPS/WSS, Docker secrets, strong credentials, and appropriate access-log settings.

## 15. Demonstration Scenario

The following scenario demonstrates the main Assignment 3 features:

1. Log in as a client and open the customer support panel.
2. Send a common question, such as a greeting or a question about viewing devices. The rule-based chatbot returns a predefined answer.
3. Send a question that is not covered by the rules. If `GEMINI_API_KEY` is configured, the AI assistant generates an answer; otherwise, the message is forwarded to the administrators.
4. Open another browser session and log in as an administrator. Verify that the client message appears together with the client's identifier, then reply to that client.
5. Set `SIMULATOR_INTERVAL_SECONDS=10` for a faster test or lower a device's maximum consumption. Verify that an overconsumption notification is delivered to the device owner and administrators when the hourly threshold is exceeded.
6. Inspect the Load Balancer logs and verify that measurements from the same device are consistently routed to the same Monitoring queue, while different devices are distributed across replicas.

## 16. Troubleshooting

- **WebSocket connection closes immediately:** check that Auth Service is running, log in again to obtain a valid token, and verify `WEBSOCKET_ALLOWED_ORIGINS`.
- **Customer Support does not answer with AI:** verify `GEMINI_API_KEY` and check the Customer Support startup log for the AI enabled/disabled status.
- **A Monitoring queue has no consumer:** verify that `MONITORING_REPLICAS` matches the number of Monitoring replicas and that each task uses its expected queue.
- **Measurements are not visible in history:** check RabbitMQ, the Load Balancer, Monitoring logs, and the device ownership synchronization events.
- **No overconsumption notification appears:** the comparison is based on the hourly total, not a single measurement. Use a shorter simulator interval for testing or lower the device maximum consumption threshold.
- **A Swarm service keeps restarting:** inspect its logs and verify that the databases and RabbitMQ are healthy and that all required images are available to the Swarm nodes.

## 17. Submission Checklist

Before submitting the project:

1. Verify the local deployment using `docker compose up --build -d` and `docker compose ps`.
2. Verify the graded deployment using `docker stack deploy -c docker-stack.yml ems` and `docker stack services ems`.
3. Test authentication and the permissions of both user roles.
4. Test user and device management, device assignments, and consumption history.
5. Test the WebSocket chat between a client and an administrator.
6. Test rule-based answers and, if configured, Gemini AI responses.
7. Verify real-time overconsumption notifications.
8. Verify that the Load Balancer distributes measurements across the Monitoring replicas using consistent hashing.
9. Include the UML deployment diagram and the required database dumps.
10. Push the source code and deliverables to the GitLab repository using the naming convention required by the assignment: `DS2026_Group_LastName_FirstName_Assignment_Number`.
11. Grant access to `utcn_dsrl`, as required by the laboratory submission instructions.
