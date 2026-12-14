// CommonJS consumer: require() of an ES module works since Node 20.19 / 22.12.
const { money, format } = require("@acme/money");
console.log("CJS:", format(money(-205n, "INR")));
