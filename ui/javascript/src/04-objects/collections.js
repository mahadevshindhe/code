const customers = [
  { id: "c1", name: "Asha", active: true },
  { id: "c2", name: "Ravi", active: false },
  { id: "c3", name: "Mina", active: true }
];

const activeNames = customers.filter(c => c.active).map(c => c.name);
const byId = new Map(customers.map(c => [c.id, c]));
const uniqueRoles = new Set(["architect", "developer", "architect"]);

console.log(activeNames, byId.get("c2"), [...uniqueRoles]);
