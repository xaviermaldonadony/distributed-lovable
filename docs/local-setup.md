# Running locally

## Prerequisites

- JDK 21 and Node.js 20+ (Maven is included through `./mvnw`)
- PostgreSQL, Kafka, Redis and MinIO
- An [OpenRouter](https://openrouter.ai) API key and a Stripe test account
- A Kubernetes cluster, only if you want previews

## 1. Create a configuration repo

`config-service` reads settings from a private Git repo, so you need your own. It holds `application.yml` for shared settings and one file per service, such as `account-service.yml`.

| File | Settings |
| --- | --- |
| `application.yml` | `jwt.secret-key`, `spring.kafka.*`, `eureka.client.*`, `app.frontend.url`, `app.preview.*` |
| `api-gateway.yml` | `server.port`, gateway routes, `app.security.public-routes` |
| `account-service.yml` | `server.*`, `spring.datasource.*`, `stripe.api.key`, `stripe.webhook.secret` |
| `workspace-service.yml` | `server.*`, `spring.datasource.*`, `spring.data.redis.*`, `minio.*` |
| `intelligence-service.yml` | `server.*`, `spring.datasource.*`, `spring.ai.openai.*` |

The services expect the context paths `/account`, `/workspace` and `/intelligence`.

Set these variables in the terminals that run the services:

| Variable | Used by |
| --- | --- |
| `SPRING_CLOUD_CONFIG_SERVER_GIT_URI` | `config-service`: your configuration repo |
| `GIT_USERNAME`, `GIT_PASSWORD` | `config-service`: access to that repo |
| `OPENROUTER_API_KEY` | `intelligence-service`, if your config refers to it |

## 2. Prepare storage

- Create one PostgreSQL database per service. Tables are created on startup if you set `spring.jpa.hibernate.ddl-auto: update`.
- In MinIO, create the buckets `projects` and `starter-projects`.
- Upload a React + Vite starter to `starter-projects/react-vite-tailwind-daisyui-starter/`. New projects are copied from it.

## 3. Start the backend

```bash
# Shared library, needed by the three domain services
(cd common-lib && ./mvnw install)
```

Then start each service in its own terminal, in this order:

```bash
cd discovery-service && ./mvnw spring-boot:run     # :8761
cd config-service && ./mvnw spring-boot:run        # :8888
cd account-service && ./mvnw spring-boot:run
cd workspace-service && ./mvnw spring-boot:run
cd intelligence-service && ./mvnw spring-boot:run
cd api-gateway && ./mvnw spring-boot:run
```

## 4. Start the frontend

```bash
git clone https://github.com/xaviermaldonadony/project-companion
cd project-companion
npm install
VITE_API_URL=http://localhost:8080 npm run dev     # :5173
```
