# nginx

Load-balancer configuration.

An unreachable instance is skipped after two failures. GET requests are repeated on another instance, POST requests are not once they have been sent.

Endpoints, configuration and acceptance criteria: [lab README](../README.md#3-implementation-plan).
