// Fraud detection sample dataset.
// Grace and Heidi are ordinary customers. Ivan, Judy and Mallory form a ring:
// they share a device, a phone number and a bank account, and pass money in a circle.

CREATE CONSTRAINT person_id IF NOT EXISTS FOR (p:Person) REQUIRE p.id IS UNIQUE;
CREATE CONSTRAINT device_id IF NOT EXISTS FOR (d:Device) REQUIRE d.id IS UNIQUE;

MERGE (grace:Person {id: 'per-1'}) SET grace.name = 'Grace'
MERGE (heidi:Person {id: 'per-2'}) SET heidi.name = 'Heidi'
MERGE (ivan:Person {id: 'per-3'}) SET ivan.name = 'Ivan'
MERGE (judy:Person {id: 'per-4'}) SET judy.name = 'Judy'
MERGE (mallory:Person {id: 'per-5'}) SET mallory.name = 'Mallory'

MERGE (d1:Device {id: 'dev-android-77'})
MERGE (d2:Device {id: 'dev-iphone-12'})
MERGE (d3:Device {id: 'dev-laptop-03'})
MERGE (phone:PhoneNumber {number: '+44-7000-000001'})
MERGE (acc:BankAccount {number: 'GB00-ACC-9999'})
MERGE (graceAcc:BankAccount {number: 'GB00-ACC-1111'})

MERGE (grace)-[:USES]->(d2)
MERGE (grace)-[:OWNS_ACCOUNT]->(graceAcc)
MERGE (heidi)-[:USES]->(d3)
MERGE (ivan)-[:USES]->(d1)
MERGE (judy)-[:USES]->(d1)
MERGE (judy)-[:HAS_PHONE]->(phone)
MERGE (mallory)-[:HAS_PHONE]->(phone)
MERGE (ivan)-[:OWNS_ACCOUNT]->(acc)
MERGE (mallory)-[:OWNS_ACCOUNT]->(acc)

// Money flow: a circular transfer pattern is a classic laundering signal.
MERGE (ivan)-[:SENT {txId: 't1', amount: 9500, at: datetime('2026-02-01T10:00:00Z')}]->(judy)
MERGE (judy)-[:SENT {txId: 't2', amount: 9400, at: datetime('2026-02-01T11:00:00Z')}]->(mallory)
MERGE (mallory)-[:SENT {txId: 't3', amount: 9300, at: datetime('2026-02-01T12:00:00Z')}]->(ivan)
MERGE (grace)-[:SENT {txId: 't4', amount: 40, at: datetime('2026-02-02T09:00:00Z')}]->(heidi);
