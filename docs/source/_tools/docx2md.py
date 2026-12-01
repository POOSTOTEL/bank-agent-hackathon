"""Convert .docx files to compact Markdown: python -I docx2md.py <out_dir> <docx>..."""
import sys
import zipfile
import xml.etree.ElementTree as ET
from pathlib import Path

W = "{http://schemas.openxmlformats.org/wordprocessingml/2006/main}"


def run_text(node):
    parts = []
    for el in node.iter():
        if el.tag == W + "t":
            parts.append(el.text or "")
        elif el.tag == W + "tab":
            parts.append("\t")
        elif el.tag in (W + "br", W + "cr"):
            parts.append("\n")
    return "".join(parts)


def paragraph(p):
    text = run_text(p)
    style = p.find(f"{W}pPr/{W}pStyle")
    name = style.get(W + "val", "") if style is not None else ""
    digits = "".join(c for c in name if c.isdigit())
    if text.strip() and ("eading" in name or name.isdigit()) and digits:
        return "#" * min(int(digits) + 1, 6) + " " + text.strip()
    if p.find(f"{W}pPr/{W}numPr") is not None and text.strip():
        return "- " + text.strip()
    return text


def table(tbl):
    rows = []
    for tr in tbl.findall(W + "tr"):
        cells = []
        for tc in tr.findall(W + "tc"):
            lines = [body_block(child) for child in tc]
            cell = "\n".join(line for line in lines if line and line.strip())
            cells.append(cell.replace("|", "\\|").replace("\n", "<br>").strip())
        rows.append(cells)
    if not rows:
        return ""
    width = max(len(r) for r in rows)
    rows = [r + [""] * (width - len(r)) for r in rows]
    out = ["| " + " | ".join(rows[0]) + " |", "|" + "---|" * width]
    out += ["| " + " | ".join(r) + " |" for r in rows[1:]]
    return "\n".join(out)


def body_block(el):
    if el.tag == W + "p":
        return paragraph(el)
    if el.tag == W + "tbl":
        return table(el)
    if el.tag == W + "sdt":
        content = el.find(W + "sdtContent")
        if content is not None:
            return "\n".join(filter(None, (body_block(c) for c in content)))
    return ""


def convert(path):
    with zipfile.ZipFile(path) as z:
        root = ET.fromstring(z.read("word/document.xml"))
        media = [n for n in z.namelist() if n.startswith("word/media/")]
    body = root.find(W + "body")
    blocks = [body_block(el) for el in body]
    lines, blank = [], False
    for block in blocks:
        if not block.strip():
            blank = True
            continue
        if blank and lines:
            lines.append("")
        lines.append(block.rstrip())
        blank = False
    return "\n".join(lines) + "\n", media


def main():
    out_dir = Path(sys.argv[1])
    out_dir.mkdir(parents=True, exist_ok=True)
    for src in map(Path, sys.argv[2:]):
        text, media = convert(src)
        target = out_dir / (src.stem + ".md")
        target.write_text(text, encoding="utf-8")
        print(f"{target.name}\t{len(text)} chars\tmedia={len(media)}")


if __name__ == "__main__":
    main()
