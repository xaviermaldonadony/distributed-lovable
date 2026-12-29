# API overview

All requests go through the gateway. Every route below except signup and login needs an `Authorization: Bearer <token>` header.

| Method | Path | Purpose |
| --- | --- | --- |
| `POST` | `/api/v1/account/auth/signup`, `/api/v1/account/auth/login` | Get a JWT |
| `GET` | `/api/v1/account/api/me/subscription` | Current subscription |
| `POST` | `/api/v1/account/api/payments/checkout` | Start a Stripe checkout |
| `GET`, `POST` | `/api/v1/workspace/projects` | List or create projects |
| `GET`, `PATCH`, `DELETE` | `/api/v1/workspace/projects/{id}` | Read, rename or delete a project |
| `POST` | `/api/v1/workspace/projects/{id}/deploy` | Start a preview |
| `GET` | `/api/v1/workspace/projects/{id}/files` | File tree |
| `GET`, `POST` | `/api/v1/workspace/projects/{id}/members` | List or invite members |
| `POST` | `/api/v1/intelligence/chat/stream` | Chat with the AI (server-sent events) |
| `GET` | `/api/v1/intelligence/chat/projects/{id}` | Chat history |
