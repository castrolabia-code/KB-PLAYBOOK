"""Herramienta de desarrollo: genera muestras WAV de cada voz candidata y mide su RTF.

Uso: python3 -I scripts/voice_samples.py <hilos> <carpeta_paquetes> <carpeta_salida>
Requiere: pip install sherpa-onnx==1.13.6 numpy
"""
import sys, time, wave, json
import numpy as np, sherpa_onnx as s
V=sys.argv[2]  # carpeta con los paquetes descomprimidos
TEXT=("Capítulo uno. La tarde caía lentamente sobre la ciudad, y las luces de los cafés se encendían una a una. "
      "—¿Vamos a seguir leyendo? —preguntó Ana, mientras cerraba la ventana. "
      "Bueno, sí. Todavía faltan doce páginas, y el final promete sorpresas.")
def piper(name, onnx):
    d=f"{V}/{name}"
    return s.OfflineTtsModelConfig(vits=s.OfflineTtsVitsModelConfig(model=f"{d}/{onnx}", tokens=f"{d}/tokens.txt", data_dir=f"{d}/espeak-ng-data"), num_threads=int(sys.argv[1]), provider="cpu")
K=f"{V}/kokoro-int8-multi-lang-v1_0"
def kokoro():
    return s.OfflineTtsModelConfig(kokoro=s.OfflineTtsKokoroModelConfig(model=f"{K}/model.int8.onnx", voices=f"{K}/voices.bin", tokens=f"{K}/tokens.txt", data_dir=f"{K}/espeak-ng-data", lexicon="", dict_dir="", lang="es"), num_threads=int(sys.argv[1]), provider="cpu")
cands=[("piper_es_AR_daniela_high",piper("vits-piper-es_AR-daniela-high","es_AR-daniela-high.onnx"),0),
       ("piper_es_MX_claude_high",piper("vits-piper-es_MX-claude-high","es_MX-claude-high.onnx"),0),
       ("piper_es_MX_ald_medium",piper("vits-piper-es_MX-ald-medium","es_MX-ald-medium.onnx"),0),
       ("piper_es_ES_davefx_medium",piper("vits-piper-es_ES-davefx-medium","es_ES-davefx-medium.onnx"),0),
       ("kokoro_ef_dora",kokoro(),28),("kokoro_em_alex",kokoro(),29),("kokoro_em_santa",kokoro(),53)]
res=[]
for name,mc,sid in cands:
    t0=time.perf_counter(); tts=s.OfflineTts(s.OfflineTtsConfig(model=mc, max_num_sentences=1)); load=time.perf_counter()-t0
    t0=time.perf_counter(); a=tts.generate(TEXT, sid=sid, speed=1.0); gen=time.perf_counter()-t0
    dur=len(a.samples)/a.sample_rate
    sa=np.clip(np.array(a.samples),-1,1); pcm=(sa*32767).astype('<i2')
    with wave.open(f"{sys.argv[3]}/{name}.wav","wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(a.sample_rate); w.writeframes(pcm.tobytes())
    r=dict(voz=name,carga_s=round(load,2),sintesis_s=round(gen,2),audio_s=round(dur,2),rtf=round(gen/dur,3),hilos=int(sys.argv[1]))
    print(json.dumps(r,ensure_ascii=False)); res.append(r)
json.dump(res,open(f"{sys.argv[3]}/rtf_{sys.argv[1]}t.json","w"),ensure_ascii=False,indent=1)
