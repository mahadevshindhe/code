# 01 — Tokenization Fundamentals

## 1. What is a token?

A **token** is the smallest unit of text a model processes. A tokenizer converts text into a list of
integer **token IDs** that index into a fixed **vocabulary**:

```
"Tokenization matters"  →  ["Token", "ization", " matters"]  →  [3404, 2065, 13146]
        text                         tokens                          IDs
```

Models never see characters or words. They see IDs. Every limit in an LLM system is measured in tokens:
context window, embedding input length, rate limits and price.

**Rule of thumb (English, GPT-style BPE):** 1 token ≈ 4 characters ≈ 0.75 words.
Code, numbers, non-English text and unusual casing use **more** tokens per word. Measure them; don't estimate.

## 2. The tokenization pipeline

Hugging Face `tokenizers` splits the work into four stages. Most tokenizers follow the same shape:

| Stage | What it does | Example |
|---|---|---|
| **Normalization** | Unicode NFC/NFKC, lowercasing, accent stripping | `"Café"` → `"cafe"` (BERT uncased) |
| **Pre-tokenization** | Split into "words" with regex/whitespace rules | `"don't stop"` → `["don", "'t", " stop"]` |
| **Model** | Apply the subword algorithm (BPE / WordPiece / Unigram) | `"stopping"` → `["stop", "ping"]` |
| **Post-processing** | Add special tokens, build attention masks | `[CLS] ... [SEP]` |

## 3. Granularity: why subwords won

| Level | Vocab size | Out-of-vocabulary (OOV)? | Sequence length | Used by |
|---|---|---|---|---|
| Character | ~100–300 | Never | Very long | Early char-RNNs |
| Word | 100k–1M+ | Frequent (`[UNK]`) | Short | word2vec, classic IR (BM25) |
| **Subword** | 30k–200k | Rare / never (byte fallback) | Medium | **All modern LLMs & embedders** |
| Byte | 256 | Never | Longest | ByT5 |

Subword tokenizers keep frequent words whole (`"the"`) and split rare words into known pieces
(`"retrievability"` → `"ret" "riev" "ability"`). That gives a bounded vocabulary with no OOV words.

## 4. The subword algorithms

### 4.1 Byte-Pair Encoding (BPE) — GPT, Llama 3, Claude-style models
- **Training:** start from characters (or bytes). Repeatedly **merge the most frequent adjacent pair**
  into a new token until the vocabulary reaches its target size.
- **Encoding:** apply the learned merges in priority order.
- **Byte-level BPE** (GPT-2 onward, `tiktoken`) runs on UTF-8 bytes, so *any* string, including emoji,
  Chinese and binary-like text, is encodable. There is no `[UNK]` token.
- Leading spaces are part of the token: `" hello"` and `"hello"` have **different IDs**.

### 4.2 WordPiece — BERT, many embedding models (MiniLM, BGE, E5)
- Similar to BPE, but a merge is chosen by **likelihood gain** (`freq(ab) / (freq(a)·freq(b))`), not raw frequency.
- Continuation pieces are marked with `##`: `"embeddings"` → `["em", "##bed", "##ding", "##s"]`.
- Usually paired with lowercasing/accent stripping (the "uncased" models). This matters for case-sensitive
  identifiers like product codes.
- Unknown characters become `[UNK]`. That loses information silently.

### 4.3 Unigram LM — T5, ALBERT, XLNet, multilingual models (via SentencePiece)
- Starts with a **large** candidate vocabulary and **prunes** the tokens that least reduce corpus likelihood.
- Probabilistic: it picks the most likely segmentation, and can sample alternatives (subword regularization).

### 4.4 SentencePiece (a library, not an algorithm)
- Implements BPE **or** Unigram directly on raw text, with **no pre-tokenization by whitespace**.
- Encodes the space as `▁` (U+2581), so detokenization is lossless and language-agnostic.
  This suits Chinese, Japanese and Thai, which have no spaces.
- Used by T5, Llama 1/2, Mistral, XLM-R, mT5.

## 5. Special tokens

| Token | Purpose |
|---|---|
| `[CLS]`, `<s>` | Sequence start; BERT pools `[CLS]` for sentence embeddings |
| `[SEP]`, `</s>`, `<\|endoftext\|>` | Sequence/document boundary |
| `[PAD]` | Pads a batch to equal length (masked out by attention) |
| `[UNK]` | Unknown symbol (WordPiece only, never in byte-level BPE) |
| `[MASK]` | Masked-LM pre-training |
| Chat tokens (`<\|im_start\|>`, etc.) | Role boundaries in chat templates |

**RAG consequence:** special tokens consume part of the budget. A 512-token BERT embedder fits
**510** content tokens. A chat prompt adds per-message overhead tokens for the template.

## 6. Key properties to remember

1. **Tokenizers are model-specific.** Count tokens with the *same* tokenizer as the model that consumes the text.
2. **Tokenization is not always reversible.** Uncased WordPiece loses case. `[UNK]` loses characters.
3. **The same text can have different token counts** in different tokenizers. Notebook 02 shows this, with
   differences of 2× or more on code and non-English text.
4. **Whitespace and casing change tokens.** `"RAG"`, `" RAG"`, `"rag"` and `"Rag"` can be four different IDs.
5. **Numbers fragment.** `"2026-12-13"` may become 5+ tokens. That affects exact-match retrieval of IDs and dates.

➡ Hands-on: [notebooks/01_tokenization_basics.ipynb](../notebooks/01_tokenization_basics.ipynb) builds BPE from scratch.
