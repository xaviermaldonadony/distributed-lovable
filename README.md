# Distributed Lovable

A microservices take on [Spring Lovable Clone](https://github.com/xaviermaldonadony/spring-lovable-clone) — an AI-powered app builder inspired by Lovable.

This repository is the **microservice version of the original monolith**. The goal is to take the working single-application codebase and split it into independently deployable services with centralized configuration, service discovery, and a single API entry point.

> **Status:** work in progress. Modules are being migrated from the monolith one service at a time, so not every feature is wired up yet.

## Relationship to the monolith

| Repository | Description |
| --- | --- |
| [spring-lovable-clone](https://github.com/xaviermaldonadony/spring-lovable-clone) | The original Spring Boot monolith. Contains the full feature set and is the source of truth for behavior. |
| **distributed-lovable** (this repo) | Microservice refactor of the same application. Same domain, split across services. |

## Architecture

```
                        ┌──────────────────┐
      clients ────────▶ │    api-gateway   │
                        └────────┬─────────┘
                                 │
        ┌────────────────────────┼──────────────────────────┐
        ▼                        ▼                          ▼
┌────────────────┐      ┌─────────────────┐       ┌────────────────────┐
│ account-service│      │ workspace-service│      │ intelligence-service│
│ auth, users,   │      │ projects,        │      │ AI chat and code    │
│ plans, billing │      │ collaboration    │      │ generation          │
└───────┬────────┘      └────────┬─────────┘       └─────────┬──────────┘
        └───────────────┬────────┴───────────────────────────┘
                        ▼
              ┌────────────────────┐
              │     common-lib     │  shared DTOs, enums, errors,
              │   (shared JAR)     │  JWT security, Feign clients
              └────────────────────┘

  config-service    → centralized configuration
  discovery-service → service registry (Eureka)
```

## Services

| Module | Responsibility |
| --- | --- |
| `api-gateway` | Single entry point for clients. Routes requests to the backing services (Spring Cloud Gateway, reactive stack). |
| `config-service` | Centralized configuration for all services (Spring Cloud Config). |
| `discovery-service` | Service registry and lookup (Netflix Eureka). |
| `account-service` | Signup/login, JWT authentication, user profiles, plans, usage limits, and Stripe subscriptions. |
| `workspace-service` | Projects/workspaces, membership, roles, and permissions. |
| `intelligence-service` | AI features: chat, code generation, and OpenAI integration via Spring AI. |
| `common-lib` | Shared library: DTOs, enums, error handling, JWT security filter, and shared configuration. |

## Tech stack

- **Java 21**
- **Spring Boot 4.1.x**
- **Spring Cloud 2025.1.x** — Gateway, Config, Eureka, OpenFeign
- **Spring AI** — OpenAI model integration
- **Spring Security + JWT** (`jjwt`)
- **Spring Data JPA + PostgreSQL**
- **Stripe** for payments/subscriptions
- **Lombok**, **MapStruct**
- **Maven** (each module ships with the Maven wrapper)

## Repository layout

```
distributed-lovable/
├── account-service/
├── api-gateway/
├── common-lib/
├── config-service/
├── discovery-service/
├── intelligence-service/
└── workspace-service/
```

Each module is a standalone Maven project. There is intentionally **no parent/aggregator `pom.xml`** yet, so modules are built individually.

## Prerequisites

- JDK 21
- Docker (for PostgreSQL and other backing services as they are added)
- No global Maven install required — use the included `./mvnw`

## Getting started

### 1. Build and install the shared library

Every service depends on `common-lib`, so install it into your local Maven repository first:

```bash
cd common-lib
./mvnw install
```

### 2. Start the infrastructure services

In separate terminals:

```bash
cd config-service && ./mvnw spring-boot:run
cd discovery-service && ./mvnw spring-boot:run
```

### 3. Start the application services

Once config and discovery are up, start the domain services and the gateway:

```bash
cd account-service && ./mvnw spring-boot:run
cd workspace-service && ./mvnw spring-boot:run
cd intelligence-service && ./mvnw spring-boot:run
cd api-gateway && ./mvnw spring-boot:run
```

Requests should go through the gateway rather than calling individual services directly.

## Configuration

Each service reads `src/main/resources/application.yaml` for its name and settings. Keep real credentials out of Git and pass them as environment variables (or local, git-ignored config files):

| Property | Environment variable | Used by |
| --- | --- | --- |
| `jwt.secret-key` | `JWT_SECRET_KEY` | `common-lib`, all services |
| `stripe.api.secret-key` | `STRIPE_API_SECRET_KEY` | `account-service` |
| `spring.ai.openai.api-key` | `SPRING_AI_OPENAI_API_KEY` | `intelligence-service` |

The root `.gitignore` excludes IDE files, build output, logs, `.env` files, and local configuration overrides.

## Pause and rebuild the GKE cluster

Production runs on GKE Autopilot (`lovable-me-cluster`, `us-central1`, project `lovable-me-514601`) at `luvable.fyi`. Autopilot bills per running pod, so a running cluster costs roughly $100/month. To pause the project, tear the cluster down and rebuild it from this runbook.

> The default `gcloud` project on the dev machine may differ. Always pass `--project lovable-me-514601`.

### What lives outside this repo

| Item | Where | Notes |
| --- | --- | --- |
| App secrets | `k8s/.env` (git-ignored), password manager | Template: `k8s/.env-example` |
| Porkbun API keys | `k8s/.env`, password manager | Porkbun dashboard, Account, API Access. Enable API access on `luvable.fyi` |
| cert-manager | installed by hand | v1.22.0 |
| ingress-nginx | installed by hand | controller v1.8.1 |
| porkbun-webhook | Helm chart 0.1.5 | `groupName=porkbun.acme.luvable.fyi` |
| DNS records | Porkbun | The LB IP is ephemeral, so A records change on every rebuild |
| CI secrets | GitHub Actions | `GCP_CLUSTER`, `GCP_ZONE`, `GCP_WORKLOAD_IDENTITY_PROVIDER`, `GCP_SERVICE_ACCOUNT`, `DOCKERHUB_*` |
| Images | Docker Hub `xaviermaldonadony/lovable-*` | Survive a teardown |

Recreate the cluster with the **same name and region** so the CI secrets stay valid.

### Porkbun API keys (add or rotate)

The keys live in a Kubernetes secret, never in the repo. The RBAC in `k8s/infra/porkbun-rbac.yaml` only allows the webhook's service account to `get` the secret named `porkbun-api-credentials` in `cert-manager`. It contains no keys and does not change when keys rotate.

1. In Porkbun, create a key pair (Account, API Access) and enable API access on `luvable.fyi`.
2. Put the values in `k8s/.env` as `PORKBUN_API_KEY` and `PORKBUN_SECRET_KEY`.
3. Create or update the secret. This form also works for rotation:
   ```bash
   set -a; source k8s/.env; set +a
   kubectl -n cert-manager create secret generic porkbun-api-credentials \
     --from-literal=api-key="$PORKBUN_API_KEY" --from-literal=secret-key="$PORKBUN_SECRET_KEY" \
     --dry-run=client -o yaml | kubectl apply -f -
   ```
4. Apply the RBAC: `kubectl apply -f k8s/infra/porkbun-rbac.yaml`
5. Install the webhook (first time only), then apply the issuer:
   ```bash
   git clone https://github.com/mdonoughe/porkbun-webhook   # outside this repo
   helm install porkbun-webhook <clone>/deploy/porkbun-webhook \
     -n cert-manager --set groupName=porkbun.acme.luvable.fyi
   kubectl apply -f k8s/infra/cert-manager-issuer.yaml
   ```

Rotation is step 3 only. The webhook reads the secret on each challenge, so there is nothing to redeploy. Delete the old key in Porkbun afterwards.

Cautions: commands containing keys land in shell history (clear the line). Keep the real keys in a password manager too, because the cluster secret disappears with the cluster. If you later want secrets managed without typing commands, use Google Secret Manager with External Secrets Operator.

### Full teardown

1. Back up secrets. Print them and store them in a password manager (never commit):
   ```bash
   kubectl -n lovable-core get secret app-secrets -o json \
     | jq -r '.data | to_entries[] | "\(.key)=\(.value | @base64d)"'
   kubectl -n cert-manager get secret porkbun-api-credentials -o json \
     | jq -r '.data | to_entries[] | "\(.key)=\(.value | @base64d)"'
   ```
   Confirm `k8s/.env` has every key from `k8s/.env-example`.
2. Delete the load balancer first so GCP releases the forwarding rule: `kubectl delete ns ingress-nginx`
3. Delete the workloads and disks: `kubectl delete ns lovable-core lovable-previews`
4. Delete the cluster:
   ```bash
   gcloud container clusters delete lovable-me-cluster --region us-central1 --project lovable-me-514601
   ```
5. Check for leftovers (all should be empty), then confirm in Billing the next day:
   ```bash
   gcloud compute disks list --project lovable-me-514601
   gcloud compute forwarding-rules list --project lovable-me-514601
   gcloud compute addresses list --project lovable-me-514601
   ```

Data in Postgres, MinIO, Kafka and Redis is lost. Re-seed the MinIO starter project from your backup after rebuilding.

### Rebuild

1. Create the cluster and fetch credentials:
   ```bash
   gcloud container clusters create-auto lovable-me-cluster --region us-central1 --project lovable-me-514601
   gcloud container clusters get-credentials lovable-me-cluster --region us-central1 --project lovable-me-514601
   ```
2. Install cert-manager and ingress-nginx (versions above; confirm the URLs before use):
   ```bash
   kubectl apply -f https://github.com/cert-manager/cert-manager/releases/download/v1.22.0/cert-manager.yaml
   kubectl apply -f https://raw.githubusercontent.com/kubernetes/ingress-nginx/controller-v1.8.1/deploy/static/provider/cloud/deploy.yaml
   ```
3. Namespaces and shared config: `kubectl apply -f k8s/infra/namespaces.yaml`
4. App secrets, without the Porkbun lines:
   ```bash
   grep -v '^PORKBUN_' k8s/.env > "$TMPDIR/app.env"
   kubectl -n lovable-core create secret generic app-secrets --from-env-file="$TMPDIR/app.env"
   rm "$TMPDIR/app.env"
   ```
5. Porkbun secret, RBAC, webhook and issuer: see "Porkbun API keys", steps 3 to 5.
6. Stateful services, then apps, then networking:
   ```bash
   kubectl apply -f k8s/stateful/
   kubectl apply -f k8s/services/ -f k8s/proxy/proxy-deployment.yaml
   kubectl apply -f k8s/infra/core-network-policies.yaml -f k8s/infra/preview-network-policies.yaml \
     -f k8s/infra/runner-pool.yaml -f k8s/infra/ingress.yaml
   ```
7. Get the new IP with `kubectl -n ingress-nginx get svc ingress-nginx-controller` and point the Porkbun A records at it: `luvable.fyi`, `www`, `api` and `*.previews`.
8. Wait for certificates (`kubectl get certificate -A`), then smoke-test https://luvable.fyi.

### Future: scale to zero instead of teardown

Keeps the cluster, disks, data and certs. Resume takes minutes. You still pay the load balancer, disks, and the cluster fee (which the one-free-cluster monthly credit normally offsets).

```bash
# pause
kubectl -n lovable-core scale deploy --all --replicas=0
kubectl -n lovable-core scale statefulset --all --replicas=0
# resume: start statefulsets first, then deployments, with --replicas=1 (or the original counts)
```

## Migration notes

- Feature behavior is ported from the monolith, not reinvented.
- Shared code that was previously internal to the monolith now lives in `common-lib`.
- Cross-service calls are expected to go through service discovery and the gateway as the migration progresses.
