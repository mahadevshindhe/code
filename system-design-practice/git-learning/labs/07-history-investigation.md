# Lab 07 – Investigating History

**Goal:** find the commit that broke a price calculation, out of 40, without reading code. Then find out why it was made.
**Time:** 40 min · **Reading:** [Investigating history](../docs/06-history-investigation.md) · **Needs:** a JDK

## Setup

This creates 40 commits. One contains a bug, and one does not compile.

```bash
source labs/setup.sh 07
git init pricing && cd pricing
echo '*.java diff=java' > .gitattributes && git add .gitattributes

write_calculator() {   # $1 = condition, $2 = extra text to break compilation
  cat > PriceCalculator.java <<JAVA
class PriceCalculator {
    /** 10 % discount from 100.00 EUR, inclusive. */
    static long discounted(long cents) {
        return cents $1 10000 ? cents * 90 / 100 : cents;
    }
    $2
    public static void main(String[] args) {
        if (discounted(10000) != 9000) throw new AssertionError("discount missing at exactly 100.00");
    }
}
JAVA
}

write_calculator '>=' ''
git add . && git commit -q -m "Add price calculator"
git tag -a v1.0.0 -m "Known good"
for i in $(seq 2 40); do
  echo "change $i" >> notes.txt
  message="Update notes $i"
  case $i in
    20) write_calculator '>=' 'broken'; message="Start refactoring" ;;
    21) write_calculator '>=' '';       message="Finish refactoring" ;;
    27) write_calculator '>' '';        message="Simplify discount condition" ;;
  esac
  git add . && git commit -q -m "$message"
done
git log --oneline | head -5
```

## Step 1 – Automate the search with bisect

A script tells Git the state of each commit through its exit code:

| Exit code | Meaning |
|---|---|
| 0 | good |
| 1–124, 126, 127 | bad |
| 125 | cannot be tested, skip |

Keep the script **outside** the repository, so that checkouts do not change it.

```bash
cat > ../check.sh <<'SH'
#!/bin/sh
javac -d ../out PriceCalculator.java 2>/dev/null || exit 125
java -cp ../out PriceCalculator 2>/dev/null
SH

git bisect start HEAD v1.0.0
git bisect run sh ../check.sh
git show --stat refs/bisect/bad
check "culprit found" test "$(git log -1 --format=%s refs/bisect/bad)" = "Simplify discount condition"
git bisect reset
```

40 commits need about 6 tests, and 1000 need about 10. In a Maven project, the script body would be `mvn -q -o test -Dtest=PriceCalculatorTest`, with the compile check before it.

```mermaid
flowchart LR
  G["v1.0.0<br/>good"] --> M1{"middle:<br/>test"} 
  M1 -->|good| R["search right half"]
  M1 -->|bad| L["search left half"]
  M1 -->|"125"| S["pick a neighbour"]
  R & L & S --> F["first bad commit"]
```

## Step 2 – Search by content (pickaxe)

```bash
git log --oneline -S'cents > 10000'              # number of occurrences changed
git log --oneline -G'cents >=? 10000' -- '*.java' # a changed line matches the regex
check "pickaxe finds it too" test "$(git log --format=%s -S'cents > 10000')" = "Simplify discount condition"
```

Use `-S` for "when was this API, constant or password added or removed?"

## Step 3 – History of one method

```bash
git log --oneline -L ':discounted:PriceCalculator.java'
check "method history includes the culprit" sh -c "git log -L ':discounted:PriceCalculator.java' | grep -q 'Simplify discount'"
```

This needs `*.java diff=java` in `.gitattributes`, which teaches Git where Java methods begin. It also puts the method name in the diff headers.

## Step 4 – Blame without noise

A mass reformat makes `git blame` useless, unless you list that commit.

```bash
sed 's/^    /  /' PriceCalculator.java > t && mv t PriceCalculator.java
git commit -q -am "Reformat code"
git blame -s PriceCalculator.java | head -5      # everything points to "Reformat code"

git rev-parse HEAD > .git-blame-ignore-revs
git add .git-blame-ignore-revs && git commit -q -m "Ignore reformat in blame"
git config blame.ignoreRevsFile .git-blame-ignore-revs
git blame -s PriceCalculator.java | head -5
culprit=$(git log --format=%h --grep="Simplify discount")
check "blame shows the real author again" sh -c "git blame -s PriceCalculator.java | grep 'cents > ' | grep -q '^$culprit'"
```

GitHub and GitLab read a file of exactly this name automatically. Also useful: `git blame -w -C -C`, which ignores whitespace and follows code moved between files.

## Step 5 – Questions an architect asks

```bash
git shortlog -sn --no-merges HEAD                 # who knows this code?
echo "--- most frequently changed files"
git log --format= --name-only | sort | uniq -c | sort -rn | head -5
echo "--- change size since the release"
git diff --shortstat v1.0.0..HEAD
```

Files that change often **and** are complex are the best candidates for refactoring. Files that always change together across modules point to a wrong boundary. Do not use these numbers to rate people.

## Challenges

1. Use bisect to find when something was **fixed**. Hint: `git bisect start --term-old=broken --term-new=fixed`.
2. The bug is in a merge commit. When does `git bisect start --first-parent` help?
3. Find all commits from the last month that touched `payment/` but no test.

<details><summary>Answers</summary>

1. Mark with `git bisect broken` and `git bisect fixed`. This avoids mentally inverting good and bad.
2. If feature branches contain commits that do not build. It tests only the states that `main` really had.
3. One way: `for c in $(git log --since="1 month ago" --format=%h -- payment/); do git show --format= --name-only "$c" | grep -q src/test || git log -1 --oneline "$c"; done`

</details>

---

[Index](../README.md) · [Previous lab](06-undo-and-recovery.md) · [Next lab](08-releases-and-hotfixes.md)
