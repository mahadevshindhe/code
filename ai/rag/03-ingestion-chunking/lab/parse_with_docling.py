"""Layout-aware parsing: PDF/DOCX/PPTX/HTML -> Markdown with Docling.

Usage:  python parse_with_docling.py path/to/file.pdf [more files...]
Writes <name>.md next to this script's out/ folder so you can diff it against the raw text.
Tables come out as Markdown tables and headings as '#' — which the heading-aware chunker relies on.
"""
import sys
from pathlib import Path

from docling.document_converter import DocumentConverter

OUT = Path(__file__).resolve().parent / "out"

if __name__ == "__main__":
    if len(sys.argv) < 2:
        raise SystemExit(__doc__)
    OUT.mkdir(exist_ok=True)
    converter = DocumentConverter()  # first run downloads layout + table models (~1 GB)
    for src in map(Path, sys.argv[1:]):
        result = converter.convert(src)
        md = result.document.export_to_markdown()
        (OUT / f"{src.stem}.md").write_text(md, encoding="utf-8")
        tables = md.count("\n|---") + md.count("\n| ---")
        print(f"{src.name}: {len(md):,} chars, ~{tables} tables -> out/{src.stem}.md")
