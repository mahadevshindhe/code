// Supply chain dataset: Supplier -SUPPLIES-> Part -USED_IN-> Assembly -USED_IN-> FinishedGood -SHIPPED_TO-> Warehouse

CREATE CONSTRAINT supplier_id IF NOT EXISTS FOR (s:Supplier) REQUIRE s.id IS UNIQUE;

MERGE (chips:Supplier {id: 'sup-chips'}) SET chips.name = 'ChipCo', chips.country = 'TW'
MERGE (cells:Supplier {id: 'sup-batteries'}) SET cells.name = 'CellWorks', cells.country = 'KR'

MERGE (mcu:Part {name: 'MCU Chip'})
MERGE (cell:Part {name: 'Li-Ion Cell'})
MERGE (fc:Assembly {name: 'Flight Controller'})
MERGE (mb:Assembly {name: 'Watch Mainboard'})
MERGE (pack:Assembly {name: 'Battery Pack'})
MERGE (drone:FinishedGood {name: 'Drone X1'})
MERGE (watch:FinishedGood {name: 'Smart Watch S2'})
MERGE (rotterdam:Warehouse {name: 'Rotterdam DC'})
MERGE (singapore:Warehouse {name: 'Singapore DC'})

MERGE (chips)-[:SUPPLIES {leadTimeDays: 45}]->(mcu)
MERGE (cells)-[:SUPPLIES {leadTimeDays: 20}]->(cell)
MERGE (mcu)-[:USED_IN {quantity: 1}]->(fc)
MERGE (mcu)-[:USED_IN {quantity: 1}]->(mb)
MERGE (cell)-[:USED_IN {quantity: 4}]->(pack)
MERGE (fc)-[:USED_IN {quantity: 1}]->(drone)
MERGE (pack)-[:USED_IN {quantity: 1}]->(drone)
MERGE (mb)-[:USED_IN {quantity: 1}]->(watch)
MERGE (drone)-[:SHIPPED_TO]->(rotterdam)
MERGE (watch)-[:SHIPPED_TO]->(singapore);
