# provider-stub

WireMock mappings for the external payment provider.

The amount decides: 13.00 is declined, 20.00 answers too late, 50.00 answers 500, everything else is captured. For 20.00 and 50.00 the charge was nevertheless made, which the reconciliation job finds out.

Endpoints, configuration and acceptance criteria: [lab README](../README.md#3-implementation-plan).
