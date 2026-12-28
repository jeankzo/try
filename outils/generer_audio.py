#!/usr/bin/env python3
"""Génère les fichiers audio de l'application à partir de prieres.json.

Modèle : Kyutai TTS 1.6B (français et anglais, CC BY 4.0), avec des voix de lecteurs
français du corpus CML-TTS (livres audio LibriVox, CC BY 4.0). Pas besoin de carte graphique,
mais comptez environ une demi-heure par voix et 12 Go de mémoire.

Prérequis : pip install moshi scipy, et ffmpeg.

Usage : generer_audio.py DOSSIER_DE_TRAVAIL voix [morceau ...]
Les paragraphes déjà présents dans le dossier de travail sont réutilisés : pour en refaire un,
supprimer son .wav et relancer avec une autre valeur de GRAINE.
"""
import json, os, re, subprocess, sys
from pathlib import Path

RACINE = Path(__file__).resolve().parent.parent
ASSETS = RACINE / "app/src/main/assets"
# identifiant dans l'application : voix de référence CML-TTS, lenteur donnée au modèle
# (au-delà de 0.5 il hache les phrases), étirement final du son sans changer la hauteur.
VOIX = {
    "cecile": ("3267_1902_000075-0001", 0.3, 0.92),
    "helene": ("6318_7016_000027-0002", 0.3, 0.96),
    "etienne": ("4482_3103_000063-0001", 0.3, 0.92),
    "benoit": ("9834_9697_000150-0003", 0.0, 1.0),
}
FREQUENCE = 24000
SILENCE_PARAGRAPHE, SILENCE_FIN = 0.9, 1.8
LOT = 16


def accorder(texte, feminin):
    return re.sub(r"\{([^|}]*)\|([^}]*)\}", lambda m: m[2 if feminin else 1], texte)


def morceaux(prieres):
    """(nom de fichier, textes à lire). Deux fichiers seulement si l'accord s'entend."""
    for cle, p in prieres.items():
        titre = [] if cle in ("pater", "ave") else [re.sub(r"^\d+\. ", "", p["titre"]) + "."]
        lus = titre + p["paragraphes"]
        if cle == "o14":
            yield cle + "_m", [accorder(t, False) for t in lus]
            yield cle + "_f", [accorder(t, True) for t in lus]
        else:
            yield cle, [accorder(t, False) for t in lus]


def paragraphes(nom, textes):
    """Le titre est lu dans le même souffle que le premier paragraphe, après une pause."""
    if nom not in ("pater", "ave"):
        textes = [f'{textes[0]} <break time="0.8s"/> {textes[1]}'] + textes[2:]
    for i, t in enumerate(textes):
        t = t.replace("« ", "").replace(" »", "").replace("«", "").replace("»", "").replace("’", "'")
        t = re.sub(r"\s+([!?;:])", r"\1", t)
        # Une respiration à chaque fin de phrase.
        yield f"{nom}-{i}", re.sub(r"([.;!?]) (?!<)", r'\1 <break time="0.4s"/> ', t)


def synthetiser(travail, voix, a_faire):
    import scipy.io.wavfile as wav
    import torch
    from moshi.models.loaders import CheckpointInfo
    from moshi.models.tts import TTSModel
    torch.manual_seed(int(os.environ.get("GRAINE", "1")))
    m = TTSModel.from_checkpoint_info(CheckpointInfo.from_hf_repo("kyutai/tts-1.6b-en_fr"),
                                      n_q=32, temp=0.6, padding_bonus=VOIX[voix][1], device="cpu", dtype=torch.bfloat16)
    ref = m.make_condition_attributes([m.get_voice_path(f"cml-tts/fr/{VOIX[voix][0]}_enhanced.wav")], 2.0)
    a_faire = sorted(a_faire, key=lambda x: len(x[1]))
    for d in range(0, len(a_faire), LOT):
        lot = a_faire[d:d + LOT]
        r = m.generate([m.prepare_script([t], padding_between=1) for _, t in lot], [ref] * len(lot))
        trames = r.frames[m.delay_steps:]
        with torch.no_grad(), m.mimi.streaming(len(lot)):
            son = torch.cat([m.mimi.decode(f[:, 1:]).float() for f in trames], -1)
        for i, (nom, _) in enumerate(lot):
            assert r.end_steps[i] is not None, f"{nom} inachevé"
            fin = int(FREQUENCE * (r.end_steps[i] + m.final_padding) / m.mimi.frame_rate)
            wav.write(travail / f"{nom}.wav", FREQUENCE, son[i, 0, :fin].clamp(-1, 1).numpy())
        print(voix, d + len(lot), "/", len(a_faire), flush=True)


def assembler(travail, voix, liste):
    sortie = ASSETS / "audio" / voix
    sortie.mkdir(parents=True, exist_ok=True)
    # Rogne les blancs au début et à la fin de chaque paragraphe, puis ajoute des pauses régulières.
    bord = "silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.1"
    for nom, textes in liste:
        parts = [n for n, _ in paragraphes(nom, textes)]
        entrees = [x for n in parts for x in ("-i", str(travail / f"{n}.wav"))]
        filtres = "".join(
            f"[{i}]{bord},areverse,{bord},areverse,"
            f"apad=pad_dur={SILENCE_PARAGRAPHE if i < len(parts) - 1 else SILENCE_FIN}[p{i}];" for i in range(len(parts)))
        filtres += "".join(f"[p{i}]" for i in range(len(parts))) + f"concat=n={len(parts)}:v=0:a=1,rubberband=tempo={VOIX[voix][2]},loudnorm=I=-19:TP=-2"
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", *entrees, "-filter_complex", filtres,
                        "-ar", "48000", "-ac", "1", "-c:a", "libopus", "-b:a", "40k", str(sortie / f"{nom}.ogg")], check=True)


if __name__ == "__main__":
    travail, voix, choix = Path(sys.argv[1]) / sys.argv[2], sys.argv[2], sys.argv[3:]
    travail.mkdir(parents=True, exist_ok=True)
    liste = [x for x in morceaux(json.loads((ASSETS / "prieres.json").read_text())["prieres"]) if not choix or x[0] in choix]
    a_faire = [p for nom, t in liste for p in paragraphes(nom, t) if not (travail / f"{p[0]}.wav").exists()]
    if a_faire:
        synthetiser(travail, voix, a_faire)
    assembler(travail, voix, liste)
