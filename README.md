# Smart Energy Platform

A microservices-based Energy Management System designed to monitor and manage smart energy metering devices.

The platform evolves through three development stages, introducing distributed communication patterns, asynchronous messaging, real-time communication and scalable processing.

## Architecture & Technologies

- **Backend:** Java, Spring Boot
- **Frontend:** HTML, CSS, JavaScript
- **Databases:** MySQL
- **Communication:** REST, RabbitMQ, WebSockets
- **Infrastructure:** Docker, Docker Compose, Docker Swarm
- **Reverse Proxy:** Traefik
- **Authentication:** JWT

## Development Stages

### 1. Request-Reply Communication

The initial platform provides authentication, user management and device management through independent microservices.

**Key features:**
- JWT authentication and authorization.
- User and device CRUD operations.
- Admin and Client roles.
- Independent MySQL databases.
- Traefik reverse proxy and API Gateway.
- Docker-based deployment.

[Explore Assignment 1](../../tree/assignment-1)

### 2. Asynchronous Communication

The platform is extended with event-driven communication and energy consumption monitoring.

**Key features:**
- RabbitMQ message broker.
- Device data simulator.
- Monitoring microservice.
- Hourly energy consumption aggregation.
- User and device synchronization.
- Historical consumption visualization.

[Explore Assignment 2](../../tree/assignment-2)

### 3. WebSockets and Load Balancing

The platform introduces real-time communication and scalable monitoring infrastructure.

**Key features:**
- WebSocket notifications.
- Client-to-admin support chat.
- Rule-based customer support chatbot.
- AI-powered customer support.
- Monitoring service replicas.
- Load balancing with RabbitMQ.
- Docker Swarm orchestration.

[Explore Assignment 3](../../tree/assignment-3)

## Project Structure

Each assignment is maintained in a separate Git branch, representing an incremental stage in the evolution of the platform.

## Purpose

Developed as an educational project to explore distributed systems architecture and implementation.