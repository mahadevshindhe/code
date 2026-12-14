// ESM consumer, using the package's own name (self-reference through "exports").
import { money, add, format } from "@acme/money";
console.log("ESM:", format(add(money(1050n, "EUR"), money(5n, "EUR"))));
