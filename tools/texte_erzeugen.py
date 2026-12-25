#!/usr/bin/env python3
"""Erzeugt aus core/.../DeutscheTexte.kt die String-Ressourcen und die Schlüsseltabelle der App.

Aufruf nach jeder Textänderung in core: python3 -I tools/texte_erzeugen.py
Der Test FeedbackTexteTest schlägt fehl, wenn das vergessen wurde.
"""
import pathlib
import re
from xml.sax.saxutils import escape

WURZEL = pathlib.Path(__file__).resolve().parent.parent
QUELLE = WURZEL / "core/src/main/kotlin/de/schachcoach/core/feedback/DeutscheTexte.kt"
XML = WURZEL / "app/src/main/res/values/strings_feedback.xml"
KOTLIN = WURZEL / "app/src/main/kotlin/de/schachcoach/ui/FeedbackTexte.kt"

EINTRAG = re.compile(r'"([a-z_]+\.[a-z0-9_]+)"\s+to\s+((?:"(?:\\.|[^"\\])*"\s*\+?\s*)+)', re.S)
TEIL = re.compile(r'"((?:\\.|[^"\\])*)"', re.S)


def kotlin_text(roh):
    return re.sub(r"\\(.)", lambda m: {"n": "\n", "t": "\t"}.get(m.group(1), m.group(1)), roh)


def android_text(t):
    t = escape(t.replace("\\", "\\\\")).replace('"', '\\"').replace("'", "\\'").replace("\n", "\\n")
    return "\\" + t if t[:1] in "@?" else t


def main():
    eintraege = [(k, "".join(kotlin_text(x) for x in TEIL.findall(v))) for k, v in EINTRAG.findall(QUELLE.read_text())]
    assert len(eintraege) > 50, len(eintraege)
    name = lambda k: "fb_" + k.replace(".", "_")
    XML.write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        "<!-- Erzeugt von tools/texte_erzeugen.py aus DeutscheTexte.kt, nicht von Hand ändern.\n"
        "     Nur deutsch (translatable=false): die Platzhalterformen sind deutsche Grammatik. -->\n"
        "<resources>\n"
        + "".join(
            f'    <string name="{name(k)}" translatable="false" formatted="false">{android_text(v)}</string>\n'
            for k, v in eintraege)
        + "</resources>\n", encoding="utf-8")
    KOTLIN.write_text(
        "// Erzeugt von tools/texte_erzeugen.py, nicht von Hand ändern.\n"
        "package de.schachcoach.ui\n\n"
        "import de.schachcoach.R\n\n"
        "/** Feedback-Schlüssel aus core auf Android-Ressourcen. */\n"
        "val feedbackTextIds: Map<String, Int> = mapOf(\n"
        + "".join(f'    "{k}" to R.string.{name(k)},\n' for k, _ in eintraege)
        + ")\n", encoding="utf-8")
    print(len(eintraege), "Texte")


main()
