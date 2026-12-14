// Adapters implement the domain's ports (docs topic 25). A Postgres repository would sit here too;
// the in-memory one keeps the lab self-contained.
import { money, type Money, type Order, type OrderId, type OrderRepository, type PriceCatalog, type Sku } from "../../lab-03-domain-modelling/domain.ts";

export class InMemoryOrderRepository implements OrderRepository {
  readonly #orders = new Map<string, Order>();
  async save(o: Order): Promise<void> { this.#orders.set(o.id, o); }
  async byId(id: OrderId): Promise<Order | undefined> { return this.#orders.get(id); }
}

export class StaticPriceCatalog implements PriceCatalog {
  readonly #prices: ReadonlyMap<string, Money>;
  constructor(pricesMinorEur: Record<string, bigint>) {
    this.#prices = new Map(Object.entries(pricesMinorEur).map(([sku, minor]) => [sku, money(minor, "EUR")]));
  }
  priceOf(sku: Sku): Money | undefined { return this.#prices.get(sku); }
}
