// IAM sample dataset: users -> (nested) groups -> roles -> permissions -> resources.
//
//   Carol -MEMBER_OF-> payroll-team -MEMBER_OF-> all-staff
//   payroll-team -HAS_ROLE-> payroll-admin (read+write payroll-db)
//   all-staff    -HAS_ROLE-> employee      (read wiki)
//   Alice -HAS_ROLE-> auditor (read payroll-db)   (a role assigned directly to a user)

CREATE CONSTRAINT user_id IF NOT EXISTS FOR (u:User) REQUIRE u.id IS UNIQUE;

MERGE (alice:User {id: 'u-alice'}) SET alice.name = 'Alice'
MERGE (carol:User {id: 'u-carol'}) SET carol.name = 'Carol'
MERGE (bob:User {id: 'u-bob'}) SET bob.name = 'Bob'

MERGE (staff:Group {id: 'g-all-staff'}) SET staff.name = 'All Staff'
MERGE (payroll:Group {id: 'g-payroll-team'}) SET payroll.name = 'Payroll Team'

MERGE (admin:Role {name: 'payroll-admin'})
MERGE (employee:Role {name: 'employee'})
MERGE (auditor:Role {name: 'auditor'})

MERGE (db:Resource {name: 'payroll-db'})
MERGE (wiki:Resource {name: 'wiki'})

MERGE (readDb:Permission {id: 'perm-read-payroll'}) SET readDb.action = 'read'
MERGE (writeDb:Permission {id: 'perm-write-payroll'}) SET writeDb.action = 'write'
MERGE (readWiki:Permission {id: 'perm-read-wiki'}) SET readWiki.action = 'read'
MERGE (readDb)-[:ON]->(db)
MERGE (writeDb)-[:ON]->(db)
MERGE (readWiki)-[:ON]->(wiki)

MERGE (admin)-[:GRANTS]->(readDb)
MERGE (admin)-[:GRANTS]->(writeDb)
MERGE (employee)-[:GRANTS]->(readWiki)
MERGE (auditor)-[:GRANTS]->(readDb)

MERGE (carol)-[:MEMBER_OF]->(payroll)
MERGE (payroll)-[:MEMBER_OF]->(staff)
MERGE (bob)-[:MEMBER_OF]->(staff)
MERGE (payroll)-[:HAS_ROLE]->(admin)
MERGE (staff)-[:HAS_ROLE]->(employee)
MERGE (alice)-[:HAS_ROLE]->(auditor);
