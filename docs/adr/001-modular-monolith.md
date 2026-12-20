# 001 Modular monolith

## Decision

Keep the API in one deployable Spring Boot application with separate services for identity, transit transactions, service planning and assistance.

## Rationale

A single database transaction can protect seat allocation and ticket state. One API and one database keep the local demonstration inexpensive to operate.

## Consequences

Services share a deployment and database. Extract a component only when workload or ownership evidence justifies the added operational complexity.
