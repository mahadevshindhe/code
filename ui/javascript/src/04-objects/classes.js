export class BankAccount {
  #balance = 0;

  constructor(accountId) {
    this.accountId = accountId;
  }

  deposit(amount) {
    if (!Number.isFinite(amount) || amount <= 0) {
      throw new RangeError("Deposit must be positive");
    }
    this.#balance += amount;
  }

  get balance() {
    return this.#balance;
  }
}

const account = new BankAccount("A-100");
account.deposit(250);
console.log(account.balance);
