#!/usr/bin/env bash
# Lab 04 reference answers. Run from labs/: bash lab-04-tooling/solutions.sh
# Each step prints what it shows; the script exits non-zero if an expectation fails.
set -u   # no pipefail: expected failures are checked by grep on the output
cd "$(dirname "$0")"
TSC="../node_modules/.bin/tsc"
SCRATCH="$(mktemp -d)"
trap 'rm -rf "$SCRATCH"' EXIT
fail() { echo "  FAILED: $*"; exit 1; }
step() { echo; echo "== $*"; }

step "4.1 Node runs TypeScript by stripping types; it does not check them"
cat > "$SCRATCH/typo.ts" <<'EOF'
const qty: number = "3" as unknown as number;
const total: number = qty * 2;
let wrong: string = 42;            // a type error
console.log("ran anyway:", total, wrong);
EOF
node "$SCRATCH/typo.ts" || fail "node should run it"
$TSC --ignoreConfig --noEmit "$SCRATCH/typo.ts" | grep -m1 "TS2322" || fail "tsc should reject it with TS2322"

step "4.2 Non-erasable syntax: enum"
printf 'enum Status { Draft, Paid }\nconsole.log(Status.Paid);\n' > "$SCRATCH/enum.ts"
out="$(node "$SCRATCH/enum.ts" 2>&1)"; echo "$out" | grep -m1 -o "TypeScript enum is not supported.*" || fail "node should reject enum"
$TSC --ignoreConfig --noEmit --erasableSyntaxOnly "$SCRATCH/enum.ts" | grep -m1 "TS1294" || fail "tsc should reject enum with TS1294"

step "4.3 Options removed in TypeScript 7"
for opt in "--baseUrl ." "--target es5" "--moduleResolution node10" "--outFile out.js"; do
  $TSC --ignoreConfig --noEmit $opt "$SCRATCH/typo.ts" 2>&1 | grep -m1 "has been removed" || fail "$opt should be removed"
done

step "4.4 Build the library (declarations, source maps, rewritten import extensions)"
rm -rf money-lib/dist money-lib/tsconfig.tsbuildinfo
$TSC --build money-lib || fail "build"
ls money-lib/dist
grep -q 'from "./money.js"' money-lib/dist/index.js && echo "  index.js imports ./money.js (rewritten from ./money.ts)" || fail "extension rewrite"
echo "  --- dist/money.d.ts ---"; sed 's/^/  /' money-lib/dist/money.d.ts

step "4.5 Consume through package.json exports: ESM, CJS, and a blocked deep import"
(cd money-lib && node examples/consumer.mjs && node examples/consumer.cjs) || fail "consumers"
out="$(cd money-lib && node examples/deep-import.mjs 2>&1)"; echo "$out" | grep -m1 -o "ERR_PACKAGE_PATH_NOT_EXPORTED" || fail "deep import should be blocked"

step "4.6 isolatedDeclarations: exported functions need explicit return types"
mkdir -p "$SCRATCH/iso/src"
printf 'export function twice(n: number) { return n * 2; }\n' > "$SCRATCH/iso/src/index.ts"
printf '{ "compilerOptions": { "declaration": true, "isolatedDeclarations": true, "noEmit": true, "types": [] }, "include": ["src"] }\n' > "$SCRATCH/iso/tsconfig.json"
$TSC -p "$SCRATCH/iso" 2>&1 | grep -m1 "isolatedDeclarations" || fail "isolatedDeclarations should complain"

step "4.7 Incremental builds: the second --build does nothing"
$TSC --build --verbose money-lib 2>&1 | grep -m1 "up to date" || fail "second build should be up to date"

step "4.8 Measuring the type checker"
$TSC -p ../tsconfig.json --extendedDiagnostics 2>&1 | grep -E "^(Files|Lines|Types|Check time|Total time)" | sed 's/^/  /'

echo; echo "lab 04: all steps passed"
