# Architecture

The deployed setup in detail. For what each service does, see the [README](../README.md#architecture).

```mermaid
flowchart TB
    user(["Browser"])
    nginx["Nginx ingress<br/>HTTPS"]
    web["Frontend<br/>React"]
    gw["API Gateway<br/>:8080"]
    proxy["Preview proxy<br/>Node.js"]

    acc["Account service<br/>:9050"]
    ws["Workspace service<br/>:9020"]
    ai["Intelligence service<br/>:9030"]

    kafka{{"Kafka"}}
    pg[("PostgreSQL<br/>one database per service")]
    minio[("MinIO<br/>project files")]
    redis[("Redis<br/>preview routes")]
    pods["Preview pods<br/>Vite dev server"]

    stripe["Stripe"]
    llm["OpenRouter<br/>LLM"]

    user --> nginx
    nginx -->|"luvable.fyi"| web
    nginx -->|"api.luvable.fyi"| gw
    nginx -->|"*.previews.luvable.fyi"| proxy

    gw --> acc
    gw --> ws
    gw --> ai

    ws -->|"Feign: plan, users"| acc
    ai -->|"Feign: files, permissions"| ws
    ai <-->|"file edits / results"| kafka
    kafka <--> ws

    acc --> stripe
    ai --> llm
    acc --> pg
    ws --> pg
    ai --> pg
    ws --> minio
    ws -->|"claim and start"| pods
    ws -->|"register route"| redis

    proxy -->|"look up route"| redis
    proxy --> pods
    minio -->|"sync files"| pods
```

- **Nginx** handles HTTPS and routes by address.
- **The API gateway** checks the JWT and routes each API call to a service.
- **Kafka** uses one topic for file edits and another for their results.
- **The preview proxy** finds each preview's pod by looking up its hostname in Redis.
