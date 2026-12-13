const name = "Java architect";
let yearsOfExperience = 15;
yearsOfExperience += 1;

const values = [null, undefined, true, 42, 10n, "JavaScript", Symbol("id"), { role: "architect" }];
for (const value of values) {
  console.log(typeof value, value);
}

console.log("strict equality:", 0 === "0");
console.log("nullish default:", 0 ?? 100); // 0
console.log("logical default:", 0 || 100); // 100
console.log({ name, yearsOfExperience });
