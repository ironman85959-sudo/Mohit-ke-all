"""Translate assets/ui_strings.json into one language with M2M100 (MIT licence)."""
import json, re, sys
import ctranslate2
from transformers import M2M100Tokenizer

lang = sys.argv[1]
name = "facebook/m2m100_1.2B"
tok = M2M100Tokenizer.from_pretrained(name)
tok.src_lang = "en"
model = ctranslate2.Translator("m2m", device="cpu", inter_threads=1, intra_threads=4)

# Same pieces the app looks up: whole texts, and the fixed parts of texts with values in them
texts = set()
for s in json.load(open("app/src/main/assets/ui_strings.json", encoding="utf-8")):
    if "\x01" not in s:
        texts.add(s)
        continue
    for part in s.split("\x01"):
        m = re.search(r"[^\W\d_](.*[^\W\d_])?", part, re.S)
        if m and len(m.group(0)) >= 2:
            texts.add(m.group(0))
texts = sorted(texts)

result = model.translate_batch(
    [tok.convert_ids_to_tokens(tok.encode(t)) for t in texts],
    target_prefix=[[tok.lang_code_to_token[lang]]] * len(texts),
    beam_size=4, max_batch_size=32, no_repeat_ngram_size=3, max_decoding_length=200,
)
out = {}
for source, r in zip(texts, result):
    text = tok.decode(tok.convert_tokens_to_ids(r.hypotheses[0][1:]), skip_special_tokens=True).strip()
    # drop runaway output and translations that lost a number or price
    numbers_ok = all(n in text for n in re.findall(r"\d+", source)) or lang in ("ar", "ur", "bn", "mr", "hi")
    if text and len(text) <= 3 * len(source) + 25 and numbers_ok:
        out[source] = text
json.dump(out, open(f"{lang}.json", "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
print(lang, len(out), "of", len(texts))
