# String trees

Cost depends on the length of the text, not on how many strings are stored.

## Choose

| Need | Use |
|---|---|
| Exact lookup only | `HashMap`. Nothing here beats it |
| Autocomplete, prefix counts | Trie, or a sorted array with binary search if the words rarely change |
| Longest matching prefix, with few long keys | Radix tree |
| Find many patterns in one text | Aho-Corasick: a trie plus failure links |
| Many searches in one fixed text | Suffix array |
| Ranked full-text search | An inverted index such as Lucene. Not a tree problem |

## Trie

One edge per character. A flag marks where a word ends.

```
        (root)
        /    \
       t      i
      / \      \
     e*  o*     n          * = a word ends here
    / \          \         words: te, tea, ten, to, inn
   a*  n*         n*
```

| Children stored as | Lookup | Memory |
|---|---|---|
| `Node[26]` | Fastest | Mostly empty slots, small alphabets only |
| `HashMap<Character, Node>` | Fast | Heavy: a map and boxed keys per node |
| `TreeMap<Character, Node>` | Slower | Heavy, but children come out sorted |

Memory is the weak point. For autocomplete at scale, store the top suggestions on each prefix node, so a keystroke is one lookup instead of a subtree walk.

**Binary trie:** store numbers bit by bit from the top. Finds the pair with maximum XOR in O(32 n).

## Radix tree (compressed trie, Patricia)

Merges chains of single children into one edge with a longer label. With n keys there are at most about 2n nodes, whatever their length.

```
insert "international", then "internet"

  (root) -- international        (root) -- intern -- ational
                                                  \- et
```

**Longest prefix match** is its main use: walk down and remember the last value passed. IP routing does it on bits, HTTP routers on path segments. The adaptive radix tree (ART) also changes node size with the number of children, and is used as an in-memory database index.

## Suffix structures

Every substring is a prefix of some suffix. Organise the suffixes and you can answer any substring question.

| | Size | Build | Find a pattern of length m |
|---|---|---|---|
| Suffix trie | O(n²) | O(n²) | O(m) |
| Suffix tree | O(n), large constant | O(n), Ukkonen | O(m) |
| Suffix array with LCP | O(n), two int arrays | O(n log² n) simple, O(n) possible | O(m log n) |
| Suffix automaton | O(n) | O(n), online | O(m) |

Use the **suffix array** unless you have a reason not to. It sorts the suffixes; the LCP array holds the common prefix length of neighbours.

```
banana      suffix   lcp
            a        0
            ana      1
            anana    3       <- largest lcp: the longest repeated substring is "ana"
            banana   0
            na       0
            nana     2       distinct substrings = sum of (length - lcp) = 21 - 6 = 15
```

**Doubling** sorts by 1, 2, 4, ... characters, comparing ranks from the previous round. **Kasai** builds the LCP array in O(n): moving one character forward in the text shortens the match by at most one.

A **suffix automaton** is the smallest automaton that accepts every suffix. Each state is a set of substrings that end at the same positions. It has at most 2n - 1 states and grows one character at a time, which suits streaming text. It is not in the labs.

## Common mistakes

- Returning true for a prefix that is not a word.
- Leaving dead nodes behind on delete.
- Assuming 26 letters. A Java `char` is a UTF-16 unit, so an emoji takes two; normalise case and Unicode form before inserting.
- A radix tree split that forgets to move the children and the value to the lower node.

Labs: [13 Trie](../labs/src/starter/java/com/trees/labs/Lab13Trie.java), [14 Radix Tree](../labs/src/starter/java/com/trees/labs/Lab14RadixTree.java), [15 Suffix Array](../labs/src/starter/java/com/trees/labs/Lab15SuffixArray.java)
