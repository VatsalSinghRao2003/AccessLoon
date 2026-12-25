# ADR 0001: Modular Monolith Architecture

## Status
Accepted

## Context
AccessPilot is built by a single developer targeting a clean, deployable, ₹0-first enterprise portfolio product. Microservices and Kafka add operational overhead without proven scaling need in the MVP.

## Decision
Build AccessPilot as a Spring Boot modular monolith (`com.accesspilot.<module>`) with strict package boundaries and DTO contracts. Extract services only when measured throughput or team ownership justifies it.
