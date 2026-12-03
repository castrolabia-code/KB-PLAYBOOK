"""Laboratorio de KB My Voice: genera español con Pocket TTS (código oficial de Kyutai) y mide la velocidad.

Uso: python scripts/myvoice_lab.py <carpeta_salida>
Textos sintéticos escritos para la prueba. Voces: la de fábrica en español ("lola") y la clonación de otra voz
de Kyutai ("alba", grabada en inglés) para comprobar que la clonación funciona en otro idioma.
"""
import os
import sys
import time

import scipy.io.wavfile
import torch

from pocket_tts.models.tts_model import TTSModel
from pocket_tts.utils.utils import _ORIGINS_OF_PREDEFINED_VOICES as ORIGINS

OUT = sys.argv[1] if len(sys.argv) > 1 else "out"
os.makedirs(OUT, exist_ok=True)
torch.set_num_threads(4)

TEXT = (
    "Había una vez una biblioteca que podía leer en voz alta cada uno de sus libros. "
    "Una tarde de lluvia, la bibliotecaria encendió las luces doradas, abrió un cuaderno viejo "
    "y empezó a contar la historia de la ciudad, con calma, como quien cuenta un secreto."
)

for language in ["spanish", "spanish_24l"]:
    t0 = time.time()
    model = TTSModel.load_model(language=language)
    print(f"[{language}] modelo cargado en {time.time() - t0:.1f} s; parámetros: {sum(p.numel() for p in model.parameters()) / 1e6:.1f} M", flush=True)
    for voice in ["lola", "alba"]:
        # Clonación real: se condiciona con la grabación original de cada voz (no con un perfil precalculado).
        state = model.get_state_for_audio_prompt(ORIGINS[voice])
        t1 = time.time()
        audio = model.generate_audio(state, TEXT)
        dt = time.time() - t1
        sr = model.sample_rate
        seconds = audio.shape[-1] / sr
        path = os.path.join(OUT, f"{language}-{voice}.wav")
        scipy.io.wavfile.write(path, sr, audio.squeeze().numpy())
        print(f"[{language}/{voice}] audio {seconds:.1f} s generado en {dt:.1f} s -> RTF {dt / seconds:.2f} (CPU de GitHub, 4 hilos)", flush=True)
