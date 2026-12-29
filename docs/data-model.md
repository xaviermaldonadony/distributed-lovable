# Data model

Each service owns its own database. Dotted lines are references by ID across services, with no foreign key.

```mermaid
erDiagram
    USERS ||--o{ SUBSCRIPTION : has
    PLAN ||--o{ SUBSCRIPTION : "is used by"
    PROJECTS ||--o{ PROJECT_MEMBERS : has
    PROJECTS ||--o{ PROJECT_FILES : contains
    CHAT_SESSIONS ||--o{ CHAT_MESSAGES : contains
    CHAT_MESSAGES ||--o{ CHAT_EVENTS : "is split into"
    USERS ||..o{ PROJECT_MEMBERS : "joins as"
    USERS ||..o{ CHAT_SESSIONS : starts
    USERS ||..o{ USAGE_LOGS : "is metered by"
    PROJECTS ||..o{ CHAT_SESSIONS : "is discussed in"

    USERS {
        bigint id PK
        string username
        string password
        string name
        string stripe_customer_id UK
        timestamp created_at
        timestamp updated_at
        timestamp deleted_at
    }
    PLAN {
        bigint id PK
        string name
        string stripe_price_id UK
        int max_projects
        int max_tokens_per_day
        int max_preview
        boolean unlimited_ai
        boolean active
    }
    SUBSCRIPTION {
        bigint id PK
        bigint user_id FK
        bigint plan_id FK
        string status
        string stripe_subscription_id
        timestamp current_period_start
        timestamp current_period_end
        boolean cancel_at_period_end
        timestamp created_at
        timestamp updated_at
    }
    PROJECTS {
        bigint id PK
        string name
        boolean is_public
        timestamp created_at
        timestamp updated_at
        timestamp deleted_at
    }
    PROJECT_MEMBERS {
        bigint project_id PK, FK
        bigint user_id PK
        string project_role "OWNER, EDITOR, VIEWER"
        timestamp invited_at
        timestamp accepted_at
    }
    PROJECT_FILES {
        bigint id PK
        bigint project_id FK
        string path
        string minio_object_key
        timestamp created_at
        timestamp updated_at
    }
    PROCESSED_EVENTS {
        string saga_id PK
        timestamp processed_at
    }
    CHAT_SESSIONS {
        bigint project_id PK
        bigint user_id PK
        timestamp created_at
        timestamp updated_at
        timestamp deleted_at
    }
    CHAT_MESSAGES {
        bigint id PK
        bigint project_id FK
        bigint user_id FK
        string role
        text content
        int tokens_used
        timestamp created_at
    }
    CHAT_EVENTS {
        bigint id PK
        bigint chat_message_id FK
        string type "THOUGHT, MESSAGE, FILE_EDIT, TOOL_LOG"
        int sequence_order
        text content
        string file_path
        text metadata
        string saga_id
        string status "PENDING, CONFIRMED, FAILED"
    }
    USAGE_LOGS {
        bigint id PK
        bigint user_id "unique with date"
        date date
        int tokens_used
    }
```

| Service | Tables |
| --- | --- |
| Account | `users`, `plan`, `subscription` |
| Workspace | `projects`, `project_members`, `project_files`, `processed_events` |
| Intelligence | `chat_sessions`, `chat_messages`, `chat_events`, `usage_logs` |
