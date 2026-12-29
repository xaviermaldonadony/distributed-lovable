# Distributed Lovable

**An AI app builder, built as Spring Boot microservices.** Describe an app in chat, watch the AI write the React code, and open it running at its own preview URL.

![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 4.1](https://img.shields.io/badge/Spring_Boot-4.1-6DB33F)
![Spring Cloud 2025.1](https://img.shields.io/badge/Spring_Cloud-2025.1-6DB33F)
![Kafka](https://img.shields.io/badge/Apache_Kafka-events-231F20)
![Kubernetes](https://img.shields.io/badge/Kubernetes-GKE-326CE5)

Inspired by [Lovable](https://lovable.dev). I built this by following Anuj Kumar Sharma's Coding Shuttle cohort, so the original design is his. I then added [my own changes](#what-i-added).

It is the microservice version of an earlier [Spring Boot monolith](https://github.com/xaviermaldonadony/spring-lovable-clone).

<!-- DEMO VIDEO: add the recording or GIF here -->

> **Demo:** the app was deployed on Google Kubernetes Engine at `luvable.fyi`. It is currently offline to save hosting costs. A video walkthrough is coming.

## What it does

- **Build by chatting.** The AI's response streams to the browser as it is generated.
- **Work on real code.** The AI sees the project's file tree and reads the files it needs before editing them.
- **Preview the result.** Each deployed project runs in its own Kubernetes pod with its own URL.
- **Collaborate.** Invite people to a project as an editor or viewer.
- **Subscribe.** Plans and subscriptions use a Stripe integration.

## Engineering highlights

- **Event-driven file storage.** AI file edits travel over Kafka. Each edit is tracked as `PENDING`, then `CONFIRMED` or `FAILED`, and duplicate messages are detected by ID.
- **Warm preview pods.** A pool of idle pods is kept ready. Claiming one changes its label, so Kubernetes starts a replacement automatically.
- **Isolated previews.** Network policies keep generated apps away from internal services, apart from the file storage they sync from.
- **Authentication across services.** The gateway validates each JWT, and every service verifies it again. Calls between services carry the user's token.
- **Automated deployment.** GitHub Actions builds and deploys only the service that changed, and signs in to Google Cloud without stored keys.

## What I added

These are the changes I made beyond the cohort. I used Claude to help debug and fix these issues.

**Custom domain and HTTPS.** I bought `luvable.fyi` and moved the app from HTTP to HTTPS, which broke several things, including the pod previews.

- **Cause:** preview links still used HTTP, the gateway didn't accept requests from the HTTPS site, and each preview has its own subdomain, which a normal certificate doesn't cover.
- **Fix:** I set up a wildcard certificate with cert-manager and DNS validation through Porkbun, then updated the preview links and the gateway.

**AI responses failing with 403 errors.** The AI's file requests ran on background threads that didn't have the user's login, so the workspace service rejected them. I passed the user's identity to those threads with [`SecurityContextRunner`](intelligence-service/src/main/java/com/example/distributed_lovable/intelligence_service/security/SecurityContextRunner.java).

**Frontend deployment.** I added the frontend's production Docker setup and connected it to this API.

## Architecture

```mermaid
flowchart TB
    user(["Browser"])
    nginx["Nginx ingress<br/>HTTPS"]
    web["Frontend<br/>React"]
    gw["API gateway"]
    acc["Account service<br/>users, billing"]
    ai["Intelligence service<br/>AI chat"]
    ws["Workspace service<br/>projects, files"]
    kafka{{"Kafka"}}
    pods["Preview pods<br/>running apps"]

    user --> nginx
    nginx --> web
    nginx --> gw
    nginx -->|"preview URLs"| pods
    gw --> acc
    gw --> ai
    gw --> ws
    ai -->|"file edits"| kafka
    kafka --> ws
    ws -->|"starts"| pods
```

This is a simplified view of the deployed setup. The [detailed diagram](docs/architecture.md) adds the databases, storage, external services and preview routing.

Nginx handles HTTPS and routes by address, and the API gateway checks the JWT and routes each API call to a service.

The gateway and the account, workspace and intelligence services load their settings from `config-service`. Services find each other through Eureka locally and through Kubernetes DNS in the cluster.

Configuration lives in a separate private Git repo, which `config-service` reads and serves to the other services. [Local setup](docs/local-setup.md) lists the settings you need to create your own.

| Module | Responsibility | Built with |
| --- | --- | --- |
| [`api-gateway`](api-gateway) | Single entry point: routing, JWT validation, CORS | Spring Cloud Gateway (WebFlux) |
| [`account-service`](account-service) | Signup, login, plans, subscriptions | Spring Security, Stripe |
| [`workspace-service`](workspace-service) | Projects, members, files, previews | MinIO, Redis, Fabric8 Kubernetes client |
| [`intelligence-service`](intelligence-service) | AI chat, code generation, token usage | Spring AI, server-sent events |
| [`config-service`](config-service) | Central configuration from a Git repo | Spring Cloud Config |
| [`discovery-service`](discovery-service) | Service registry for local development | Netflix Eureka |
| [`common-lib`](common-lib) | Shared DTOs, events, errors, JWT security | Spring Boot auto-configuration |
| [`k8s/proxy`](k8s/proxy) | Sends each preview URL to the right pod | Node.js, Redis |

## How it works

### From prompt to saved code

```mermaid
sequenceDiagram
    actor U as User
    participant I as Intelligence service
    participant W as Workspace service
    participant L as LLM
    participant K as Kafka
    participant M as MinIO

    U->>I: Send prompt
    I->>W: Check edit permission, get file tree
    I->>L: Prompt + file tree
    L-->>I: Request files to read
    I->>W: Read files
    I->>L: File contents
    L-->>I: Stream response
    I-->>U: Stream to browser
    I->>K: Publish each file edit
    K->>W: Deliver edit
    W->>M: Save file
    W->>K: Publish result
    K->>I: Mark CONFIRMED or FAILED
```

### From saved code to live preview

1. `workspace-service` claims an idle pod and labels it with the project ID.
2. The pod copies the project's files from MinIO and keeps watching for changes.
3. The pod installs dependencies and starts a Vite dev server.
4. The pod's address is stored in Redis under the preview hostname for six hours.
5. The preview proxy looks up the hostname and forwards HTTP and WebSocket traffic to the pod.

Later AI edits reach the running preview through the same file sync.

## Data model

Each service owns its own database. See the [entity diagram](docs/data-model.md) for columns and relationships.

| Service | Tables |
| --- | --- |
| Account | `users`, `plan`, `subscription` |
| Workspace | `projects`, `project_members`, `project_files`, `processed_events` |
| Intelligence | `chat_sessions`, `chat_messages`, `chat_events`, `usage_logs` |

## Tech stack

| Area | Technologies |
| --- | --- |
| Backend | Java 21, Spring Boot 4.1, Spring Cloud 2025.1, Spring Security, Spring Data JPA, OpenFeign, MapStruct, Lombok |
| AI | Spring AI 2.0, with models served through OpenRouter's OpenAI-compatible API |
| Data and messaging | PostgreSQL, Apache Kafka, Redis, MinIO |
| Payments | Stripe |
| Infrastructure | Docker, Jib, Kubernetes (GKE Autopilot), ingress-nginx, cert-manager, GitHub Actions |
| Frontend | React 18, TypeScript, Vite, Tailwind CSS, shadcn/ui |

## Developer docs

- [Architecture](docs/architecture.md): detailed diagram
- [Local setup](docs/local-setup.md): configuration, storage and how to start each service
- [API overview](docs/api.md): the main endpoints
- [Data model](docs/data-model.md): entity diagram
- [GKE runbook](docs/gke-runbook.md): create, pause or rebuild the cluster

## Deployment

The [`k8s`](k8s) folder contains the manifests for the services, databases, preview pods, network policies and HTTPS ingress. Pushing a change to a deployed service on `main` builds its image, pushes it to Docker Hub and rolls it out to GKE.

## Current limitations

- Token usage is recorded per user, but the daily limit is not enforced yet.
- Automated tests only check that each service starts.
- Kafka, PostgreSQL, Redis and MinIO each run as a single instance.

## Credits

This project was designed by Anuj Kumar Sharma and taught in his Coding Shuttle cohort, including how to deploy it. I built the backend and infrastructure by following along.

He also created the frontend, [project-companion](https://github.com/xaviermaldonadony/project-companion), using Lovable.
