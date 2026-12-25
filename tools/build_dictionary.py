"""Packs a Polish word list into words.bin, the word graph that Lexicon.kt reads.

Usage: python3 build_dictionary.py <slowa.txt> <output words.bin>

Word list: the SJP.PL game dictionary (https://sjp.pl/sl/growy/), offered under GPL 2 or
CC BY 4.0; used here under CC BY 4.0. Words that can't be played (other letters, length outside
2..15) are dropped.

Format (big-endian 32-bit integers): the index of the root's first edge, the number of edges,
the edges. The edges of a node follow each other. In an edge, bits 0-4 are the letter
(Letters.ALPHABET order), bit 5 = a word ends here, bit 6 = last edge of its node, and the rest is
the index of the next node's first edge (0 = none; edge 0 is unused).
"""
import array
import sys

ALPHABET = "aąbcćdeęfghijklłmnńoóprsśtuwyzźż"


def main():
    source, target = sys.argv[1:3]
    code = {c: i for i, c in enumerate(ALPHABET)}
    words = set()
    with open(source, encoding="utf-8") as f:
        for line in f:
            word = line.strip().lower()
            if 2 <= len(word) <= 15 and all(c in code for c in word):
                words.add(bytes(code[c] for c in word))
    words = sorted(words)

    edges = array.array("I", [0])
    known = {}  # a node's edges -> index of its first edge

    def store(node):
        """node: list of [letter, terminal, child index], in letter order."""
        if not node:
            return 0
        key = tuple(l | t << 5 | c << 7 for l, t, c in node)
        if key not in known:
            known[key] = len(edges)
            edges.extend(key[:-1])
            edges.append(key[-1] | 1 << 6)
        return known[key]

    # Words come sorted, so a node is finished once a word leaves it (Daciuk et al.)
    path = [[]]  # open nodes along the previous word
    previous = b""
    for word in words:
        common = 0
        while common < min(len(word), len(previous)) and word[common] == previous[common]:
            common += 1
        while len(path) > common + 1:
            child = store(path.pop())
            path[-1][-1][2] = child
        for letter in word[common:]:
            path[-1].append([letter, 0, 0])
            path.append([])
        path[-2][-1][1] = 1
        previous = word
    while len(path) > 1:
        child = store(path.pop())
        path[-1][-1][2] = child
    root = store(path[0])
    assert len(edges) < 1 << 25

    out = array.array("I", [root, len(edges)]) + edges
    if sys.byteorder == "little":
        out.byteswap()
    with open(target, "wb") as f:
        out.tofile(f)
    print(f"{len(words)} words, {len(edges)} edges, {len(out) * 4 / 1e6:.1f} MB")


if __name__ == "__main__":
    main()
