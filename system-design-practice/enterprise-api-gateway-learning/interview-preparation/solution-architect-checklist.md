# Solution Architect Checklist

For design reviews and before going live. An open item is not necessarily an obstacle, but it needs an owner and a decision.

## Purpose and scope

- [ ] Consumers and their contracts are known
- [ ] The need for a gateway is justified ([ADR-001](../docs/architecture-decisions/adr-001-gateway-selection.md))
- [ ] The gateway contains no business logic
- [ ] Ownership of gateway, routes and policy is clear

## API contract

- [ ] OpenAPI description is available and checked in CI
- [ ] Uniform error format with correlation ID
- [ ] Rules for versioning and retirement are defined
- [ ] Usage is measurable by consumer and version

## Security

- [ ] Gateway **and** services validate tokens, including the audience
- [ ] Object-level authorisation is tested in every service
- [ ] Inbound identity headers are removed
- [ ] Trusted proxies are configured
- [ ] Admin API, actuator and dashboards are private
- [ ] Secrets are not in Git, and rotation has been practised
- [ ] Logs and traces contain no sensitive data

## Traffic and resilience

- [ ] Quotas by consumer; their sum has been compared with capacity
- [ ] Failure mode of the rate-limit store is defined
- [ ] Timeouts decrease from the outside to the inside
- [ ] Retries at only one layer and only for idempotent requests
- [ ] Circuit breaker and bulkhead for each critical dependency
- [ ] Fallbacks are agreed with the business and tested

## Availability and capacity

- [ ] At least two instances in separate failure domains
- [ ] The loss of one zone is covered by capacity
- [ ] Liveness checks no dependencies
- [ ] Deployment under load without failed requests is proven
- [ ] Configuration is rolled out in stages and can be reversed
- [ ] Load test includes slow dependencies

## Observability

- [ ] Rate, errors and duration for each route
- [ ] Alerts on user-visible symptoms with an action guide
- [ ] Unbroken traces across all services
- [ ] Requests can be found by correlation ID
- [ ] Cardinality and retention are limited

## Operation and economics

- [ ] Versions are supported, and an update plan exists
- [ ] Licenses and OSS boundaries are checked
- [ ] Runbooks for identity provider, Redis and gateway failure
- [ ] Failure drills have taken place
- [ ] Running costs including staff are known

## Final questions

1. What is the largest remaining single point of failure, and who accepted it?
2. Which assumption would invalidate the design if it were wrong?
3. How do we notice within five minutes that customers are affected?
