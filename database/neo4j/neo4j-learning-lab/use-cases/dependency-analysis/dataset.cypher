// Dependency analysis dataset. Every node has :Component plus a specific type label,
// so impact queries can use one indexed label regardless of the component type.
// Direction: (dependant)-[:DEPENDS_ON]->(dependency)

CREATE CONSTRAINT component_name IF NOT EXISTS FOR (c:Component) REQUIRE c.name IS UNIQUE;

MERGE (webShop:Component:Application {name: 'web-shop'}) SET webShop.owner = 'team-storefront'
MERGE (mobile:Component:Application {name: 'mobile-app'}) SET mobile.owner = 'team-mobile'
MERGE (checkoutApi:Component:Api {name: 'checkout-api'}) SET checkoutApi.version = 'v2'
MERGE (catalogApi:Component:Api {name: 'catalog-api'}) SET catalogApi.version = 'v1'
MERGE (payment:Component:Service {name: 'payment-service'}) SET payment.owner = 'team-payments'
MERGE (catalog:Component:Service {name: 'catalog-service'}) SET catalog.owner = 'team-catalog'
MERGE (log4j:Component:Library {name: 'log4j-core'}) SET log4j.version = '2.14.1'
MERGE (jackson:Component:Library {name: 'jackson-databind'}) SET jackson.version = '2.17.0'

MERGE (webShop)-[:DEPENDS_ON]->(checkoutApi)
MERGE (webShop)-[:DEPENDS_ON]->(catalogApi)
MERGE (mobile)-[:DEPENDS_ON]->(catalogApi)
MERGE (checkoutApi)-[:DEPENDS_ON]->(payment)
MERGE (catalogApi)-[:DEPENDS_ON]->(catalog)
MERGE (payment)-[:DEPENDS_ON]->(log4j)
MERGE (payment)-[:DEPENDS_ON]->(jackson)
MERGE (catalog)-[:DEPENDS_ON]->(jackson);
