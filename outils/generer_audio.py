#!/usr/bin/env python3
"""Génère les fichiers audio de l'application à partir de prieres.json.

Prérequis : pip install piper-tts, ffmpeg, et les modèles de voix Piper
(https://huggingface.co/rhasspy/piper-voices, dossier fr/fr_FR) dans un même dossier,
sous les noms gilles.onnx, upmc.onnx, siwis.onnx (avec leurs .onnx.json).

Usage : generer_audio.py DOSSIER_DES_MODELES [voix ...]
"""
import json, re, subprocess, sys, wave, io
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

RACINE = Path(__file__).resolve().parent.parent
ASSETS = RACINE / "app/src/main/assets"
# identifiant dans l'application : (modèle, nom du locuteur, étirement du débit)
VOIX = {
    "gilles": ("gilles", None, 1.2),
    "pierre": ("upmc", "pierre", 1.25),
    "jessica": ("upmc", "jessica", 1.25),
    "siwis": ("siwis", None, 1.25),
}
SILENCE_PHRASE, SILENCE_PARAGRAPHE, SILENCE_FIN = 0.6, 1.0, 1.8


def accorder(texte, feminin):
    return re.sub(r"\{([^|}]*)\|([^}]*)\}", lambda m: m[2 if feminin else 1], texte)


def morceaux(prieres):
    """(nom de fichier, textes à lire). Deux fichiers seulement si l'accord s'entend."""
    for cle, p in prieres.items():
        titre = re.sub(r"^\d+\. ", "", p["titre"])
        lus = ([] if cle in ("pater", "ave") else [titre + "."]) + p["paragraphes"]
        if cle == "o14":
            yield cle + "_m", [accorder(t, False) for t in lus]
            yield cle + "_f", [accorder(t, True) for t in lus]
        else:
            yield cle, [accorder(t, False) for t in lus]


def generer(args):
    dossier, voix, seulement = args
    from piper import PiperVoice, SynthesisConfig
    modele, locuteur, debit = VOIX[voix]
    v = PiperVoice.load(str(Path(dossier) / f"{modele}.onnx"))
    ident = v.config.speaker_id_map[locuteur] if locuteur else None
    cfg = SynthesisConfig(speaker_id=ident, length_scale=debit, noise_scale=0.5, noise_w_scale=0.333)
    sr = v.config.sample_rate
    blanc = lambda s: b"\0\0" * int(sr * s)
    sortie = ASSETS / "audio" / voix
    sortie.mkdir(parents=True, exist_ok=True)
    total = 0
    for nom, textes in morceaux(json.loads((ASSETS / "prieres.json").read_text())["prieres"]):
        if seulement and nom not in seulement:
            continue
        pcm = blanc(0.3)
        for t in textes:
            t = t.replace("«", "").replace("»", "").replace("’", "'")
            pcm += blanc(SILENCE_PHRASE).join(c.audio_int16_bytes for c in v.synthesize(t, cfg)) + blanc(SILENCE_PARAGRAPHE)
        pcm += blanc(SILENCE_FIN - SILENCE_PARAGRAPHE)
        total += len(pcm) / 2 / sr
        tampon = io.BytesIO()
        with wave.open(tampon, "wb") as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(sr); w.writeframes(pcm)
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", "-", "-af", "loudnorm=I=-19:TP=-2",
                        "-ar", "48000", "-c:a", "libopus", "-b:a", "32k", str(sortie / f"{nom}.ogg")],
                       input=tampon.getvalue(), check=True)
    return voix, round(total / 60, 1)


if __name__ == "__main__":
    dossier, choix = sys.argv[1], sys.argv[2:] or list(VOIX)
    with ProcessPoolExecutor(2) as ex:
        for voix, minutes in ex.map(generer, [(dossier, v, None) for v in choix]):
            print(voix, minutes, "min")
