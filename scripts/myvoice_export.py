"""KB My Voice (D-030): convierte Pocket TTS en español al formato de sherpa-onnx y lo verifica.

Pasos (cada uno es un subcomando; el flujo .github/workflows/myvoice-export.yml los encadena):
  prepare  <dir>  descarga pesos y tokenizador fijados por revisión, separa `bos_before_voice` y convierte el
                  tokenizador (tokenizer.json, Unigram) a vocab.json + token_scores.json como espera sherpa-onnx.
  check    <dir>  (con el código del exportador en PYTHONPATH) carga los pesos españoles en la arquitectura
                  del exportador en modo estricto: si falta o sobra un solo tensor, o cambia una forma, falla.
  run_old  <script> <args...>  ejecuta un script del exportador con la arquitectura adaptada (ver adapt_v2).
  add_bos  <dir>  agrega al codificador ONNX la concatenación del vector BOS antes de la voz (el modelo
                  español lo necesita y el motor de la app no lo agrega): así no hace falta cambiar el motor.
  parity   <dir>  compara el ONNX con el código oficial de Kyutai (pip, commit fijo): condicionador de texto
                  y codificador de voz con BOS. Genera además el audio de referencia con PyTorch.
  sherpa   <dir>  genera audio con sherpa-onnx 1.13.6 (el mismo motor que la app), verifica los tokens
                  contra el tokenizador oficial y mide la velocidad.
  sherpa_check <model_dir> <ref_wav> <out>  ejecuta solo la parte de sherpa con cualquier modelo (prueba local).

Los textos son sintéticos, escritos para la prueba. No publica nada.
"""
import json
import os
import re
import subprocess
import sys
import time
from pathlib import Path

import numpy as np

ES_REPO = "kyutai/pocket-tts"
ES_WEIGHTS = "languages/spanish/model.safetensors"
ES_WEIGHTS_REV = "3e82814a68665eec246ff649b14c71331f955c06"
ES_TOKENIZER_REPO = "kyutai/pocket-tts-without-voice-cloning"
ES_TOKENIZER = "languages/spanish/tokenizer.json"
ES_TOKENIZER_REV = "4e1e0a3e611c51c0b4ed8174fc10f32a54644303"
# Voces de referencia de Kyutai: "lola" grabada en español; "alba" grabada en inglés (prueba de clonación).
REFS = {
    "lola": ("kyutai/pocket-tts", "common_voice_es_19762977-enhanced-v2.mp3", "64ab7d24c479d736a83b8cc666c4a776fca30fda"),
    "alba": ("kyutai/tts-voices", "alba-mackenna/casual.wav", None),
}
SR = 24000
# El codificador ONNX se exporta para esta longitud exacta (ver el flujo): la referencia siempre mide 10 s.
REF_SECONDS = 10

TEXT = (
    "Había una vez una biblioteca que podía leer en voz alta cada uno de sus libros. "
    "Una tarde de lluvia, la bibliotecaria encendió las luces doradas, abrió un cuaderno viejo "
    "y empezó a contar la historia de la ciudad, con calma, como quien cuenta un secreto."
)
TOKEN_SENTENCES = [
    "Había una vez una biblioteca.",
    "El niño comió ñoquis con su abuela en Córdoba.",
    "¿Qué hora es? ¡Ya es tarde!",
    "La pingüina saltó 25 metros, según el informe.",
    "Ayer leí el capítulo doce: fue increíble.",
]
# Mismo reemplazo de caracteres que la configuración oficial en español (pocket_tts/config/spanish.yaml).
REPLACE = {'"': "", "“": "", "”": "", "„": "", "«": "", "»": "", "’": "'", "‘": "'", "(": "", ")": "",
           "[": "", "]": "", "¡": "", "¿": "", "–": ","}


def normalize(text: str) -> str:
    text = " ".join(text.translate(str.maketrans(REPLACE)).split())
    return re.sub(r"([.!?…])\s*[,;:]", r"\1", text)


def hf(repo: str, filename: str, rev: str | None) -> Path:
    from huggingface_hub import hf_hub_download

    return Path(hf_hub_download(repo_id=repo, filename=filename, revision=rev))


def load_ref(path: Path) -> np.ndarray:
    import soundfile as sf
    from scipy.signal import resample_poly

    audio, sr = sf.read(str(path), dtype="float32", always_2d=True)
    audio = audio.mean(axis=1)
    if sr != SR:
        from math import gcd

        g = gcd(sr, SR)
        audio = resample_poly(audio, SR // g, sr // g).astype(np.float32)
    n = REF_SECONDS * SR
    if len(audio) < n:  # solo para las voces de prueba más cortas: se repite el audio hasta 10 s
        audio = np.tile(audio, -(-n // len(audio)))
    return audio[:n].astype(np.float32)


def prepare(work: Path):
    import safetensors.torch
    import torch

    work.mkdir(parents=True, exist_ok=True)
    weights = hf(ES_REPO, ES_WEIGHTS, ES_WEIGHTS_REV)
    sd = safetensors.torch.load_file(str(weights))
    bos_keys = [k for k in sd if k.endswith("bos_before_voice")]
    print("tensores:", len(sd), "claves BOS:", bos_keys)
    if len(bos_keys) != 1:
        sys.exit("Se esperaba exactamente un tensor bos_before_voice")
    bos = sd.pop(bos_keys[0]).to(torch.float32)
    print("forma BOS:", tuple(bos.shape))
    np.save(work / "bos_before_voice.npy", bos.reshape(1, 1, -1).numpy())
    safetensors.torch.save_file(sd, str(work / "es_nobos.safetensors"))

    tok = json.loads(hf(ES_TOKENIZER_REPO, ES_TOKENIZER, ES_TOKENIZER_REV).read_text(encoding="utf-8"))
    model = tok["model"]
    print("tokenizador:", model["type"], "piezas:", len(model["vocab"]), "normalizador:", json.dumps(tok.get("normalizer"))[:300])
    print("pre-tokenizador:", json.dumps(tok.get("pre_tokenizer"))[:300])
    if model["type"] != "Unigram":
        sys.exit(f"Tokenizador {model['type']}: sherpa-onnx solo admite el formato de sentencepiece Unigram")
    vocab = {piece: i for i, (piece, _) in enumerate(model["vocab"])}
    scores = {piece: score for piece, score in model["vocab"]}
    (work / "vocab.json").write_text(json.dumps(vocab, ensure_ascii=False, indent=1), encoding="utf-8")
    (work / "token_scores.json").write_text(json.dumps(scores, ensure_ascii=False, indent=1), encoding="utf-8")
    (work / "tokenizer.json").write_text(json.dumps(tok, ensure_ascii=False), encoding="utf-8")
    for name, (repo, f, rev) in REFS.items():
        import soundfile as sf

        sf.write(str(work / f"ref_{name}.wav"), load_ref(hf(repo, f, rev)), SR)
    print("preparado en", work)


MIMI_INNER_DIM = 32  # spanish.yaml: mimi.inner_dim


def adapt_v2(model):
    """Adapta el modelo del exportador (Mimi v1) a Mimi v2 del modelo en español.

    En v2 la convolución que baja la tasa de cuadros del codificador sale con `inner_dim` (32) canales en vez
    de 512, y por eso la proyección de voz es 1024×32. El decodificador no cambia (`outer_dim` = 512).
    Equivale a `ConvDownsample1d(stride, dimension, out_dimension=inner_dim)` del código actual de Kyutai.
    """
    import torch

    conv = model.mimi.downsample.conv.conv
    model.mimi.downsample.conv.conv = torch.nn.Conv1d(
        conv.in_channels, MIMI_INNER_DIM, conv.kernel_size, conv.stride, dilation=conv.dilation, groups=conv.groups, bias=False
    )
    dim = model.flow_lm.speaker_proj_weight.shape[0]
    model.flow_lm.speaker_proj_weight = torch.nn.Parameter(torch.zeros((dim, MIMI_INNER_DIM), dtype=torch.float32))
    return model


def patch_old_loader():
    import inspect

    from pocket_tts.models.tts_model import TTSModel

    raw = inspect.getattr_static(TTSModel, "load_model")
    if isinstance(raw, classmethod):
        f = raw.__func__
        TTSModel.load_model = classmethod(lambda cls, *a, **k: adapt_v2(f(cls, *a, **k)))
    elif isinstance(raw, staticmethod):
        f = raw.__func__
        TTSModel.load_model = staticmethod(lambda *a, **k: adapt_v2(f(*a, **k)))
    else:  # función envuelta (por ejemplo, por un decorador): se llama tal cual desde la clase
        f = TTSModel.load_model
        TTSModel.load_model = staticmethod(lambda *a, **k: adapt_v2(f(*a, **k)))


def run_old(script: str, args: list[str]):
    import runpy

    # Igual que los scripts del exportador: desactivar beartype antes de importar pocket_tts (la traza pasa
    # tensores donde las anotaciones esperan enteros).
    import beartype

    beartype.beartype = lambda *a, **k: (lambda f: f) if not a else a[0]
    patch_old_loader()
    sys.argv = [script, *args]
    runpy.run_path(script, run_name="__main__")


def check(work: Path):
    """Se ejecuta con el paquete pocket_tts del exportador (arquitectura del modelo inglés de enero)."""
    import safetensors.torch
    from pocket_tts.default_parameters import DEFAULT_VARIANT
    from pocket_tts.models.tts_model import TTSModel

    patch_old_loader()
    model = TTSModel.load_model(DEFAULT_VARIANT)
    sd = safetensors.torch.load_file(str(work / "es_nobos.safetensors"))
    expected = model.state_dict()
    missing = sorted(set(expected) - set(sd))
    unexpected = sorted(set(sd) - set(expected))
    shape = [k for k in set(expected) & set(sd) if tuple(expected[k].shape) != tuple(sd[k].shape)]
    print("faltan:", missing[:20], "sobran:", unexpected[:20], "formas distintas:", shape[:20])
    if missing or unexpected or shape:
        sys.exit("Los pesos en español no coinciden con la arquitectura del exportador")
    model.load_state_dict(sd, strict=True)
    print("OK: carga estricta de", len(sd), "tensores")


def add_bos(work: Path):
    import onnx
    from onnx import helper, numpy_helper

    path = work / "onnx" / "mimi_encoder.onnx"
    m = onnx.load(str(path))
    g = m.graph
    out = g.output[0]
    old = out.name
    inner = old + "_sin_bos"
    for n in g.node:
        n.output[:] = [inner if o == old else o for o in n.output]
        n.input[:] = [inner if i == old else i for i in n.input]
    bos = np.load(work / "bos_before_voice.npy").astype(np.float32)
    g.initializer.append(numpy_helper.from_array(bos, "bos_before_voice"))
    g.node.append(helper.make_node("Concat", ["bos_before_voice", inner], [old], axis=1, name="concat_bos"))
    g.output.remove(out)
    g.output.append(helper.make_tensor_value_info(old, onnx.TensorProto.FLOAT, [1, "latent_len", bos.shape[-1]]))
    onnx.checker.check_model(m)
    onnx.save(m, str(path))
    print("BOS agregado al codificador:", path)


def parity(work: Path):
    """Compara contra el código oficial de Kyutai (pip, commit fijo)."""
    import onnxruntime as ort
    import scipy.io.wavfile
    import torch
    import torch.nn.functional as F
    from pocket_tts.models.tts_model import TTSModel

    torch.set_num_threads(4)
    model = TTSModel.load_model(language="spanish")
    tok = model.flow_lm.conditioner.tokenizer
    onnx_dir = work / "onnx"
    report = {}

    sess = ort.InferenceSession(str(onnx_dir / "text_conditioner.onnx"))
    worst = 0.0
    for s in TOKEN_SENTENCES:
        ids = torch.tensor([tok.encode(normalize(s))])
        ref = model.flow_lm.conditioner(ids).detach().numpy()
        got = sess.run(None, {sess.get_inputs()[0].name: ids.numpy().astype(np.int64)})[0]
        worst = max(worst, float(np.abs(ref - got).max()))
    report["condicionador_dif_max"] = worst

    sess = ort.InferenceSession(str(onnx_dir / "mimi_encoder.onnx"))
    for name in REFS:
        _, audio = scipy.io.wavfile.read(str(work / f"ref_{name}.wav"))
        x = torch.from_numpy(audio.astype(np.float32))[None, None, :]
        with torch.no_grad():
            # Igual que TTSModel._encode_audio del código oficial: encode_to_latent ya devuelve [B, T, C].
            ref = F.linear(model.mimi.encode_to_latent(x).to(torch.float32), model.flow_lm.speaker_proj_weight)
            ref = torch.cat([model.flow_lm.bos_before_voice, ref], dim=1).numpy()
        got = sess.run(None, {"audio": x.numpy()})[0]
        if ref.shape != got.shape:
            report[f"codificador_{name}"] = {"forma_ref": list(ref.shape), "forma_onnx": list(got.shape), "dif_rel_max": None}
            continue
        rel = float(np.abs(ref - got).max() / (np.abs(ref).max() + 1e-9))
        report[f"codificador_{name}"] = {"forma_ref": list(ref.shape), "forma_onnx": list(got.shape), "dif_rel_max": rel}

    out = work / "out"
    out.mkdir(exist_ok=True)
    state = model.get_state_for_audio_prompt(work / "ref_alba.wav")
    t = time.time()
    audio = model.generate_audio(state, TEXT)
    dt = time.time() - t
    scipy.io.wavfile.write(str(out / "pytorch-alba.wav"), model.sample_rate, audio.squeeze().numpy())
    report["pytorch_rtf"] = dt / (audio.shape[-1] / model.sample_rate)
    (work / "parity.json").write_text(json.dumps(report, ensure_ascii=False, indent=1), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False, indent=1))
    ok = report["condicionador_dif_max"] < 1e-4 and all(
        report[f"codificador_{n}"]["forma_ref"] == report[f"codificador_{n}"]["forma_onnx"]
        and report[f"codificador_{n}"]["dif_rel_max"] is not None and report[f"codificador_{n}"]["dif_rel_max"] < 1e-2 for n in REFS)
    if not ok:
        sys.exit("El ONNX no coincide con el modelo oficial")
    print("OK: el ONNX coincide con el modelo oficial")


def sherpa_tts(model_dir: Path, threads: int = 4, debug: bool = False):
    import sherpa_onnx

    def pick(*names):
        for n in names:
            if (model_dir / n).exists():
                return str(model_dir / n)
        raise FileNotFoundError(names)

    cfg = sherpa_onnx.OfflineTtsConfig(
        model=sherpa_onnx.OfflineTtsModelConfig(
            pocket=sherpa_onnx.OfflineTtsPocketModelConfig(
                lm_flow=pick("lm_flow.int8.onnx", "lm_flow.onnx"),
                lm_main=pick("lm_main.int8.onnx", "lm_main.onnx"),
                encoder=pick("encoder.onnx"),
                decoder=pick("decoder.int8.onnx", "decoder.onnx"),
                text_conditioner=pick("text_conditioner.onnx"),
                vocab_json=pick("vocab.json"),
                token_scores_json=pick("token_scores.json"),
            ),
            num_threads=threads,
            debug=debug,
        )
    )
    return sherpa_onnx.OfflineTts(cfg)


def sherpa_generate(tts, ref: np.ndarray, text: str):
    import sherpa_onnx

    gc = sherpa_onnx.GenerationConfig()
    gc.reference_audio = ref.tolist()
    gc.reference_sample_rate = SR
    gc.num_steps = 5
    gc.extra = {"temperature": "0.7", "chunk_size": "15"}
    t = time.time()
    audio = tts.generate(normalize(text), gc)
    dt = time.time() - t
    samples = np.array(audio.samples, dtype=np.float32)
    return samples, audio.sample_rate, dt


def sherpa_check(model_dir: Path, ref_wav: Path, out: Path, text: str = TEXT):
    import soundfile as sf

    out.mkdir(parents=True, exist_ok=True)
    tts = sherpa_tts(model_dir)
    ref = load_ref(ref_wav)
    samples, sr, dt = sherpa_generate(tts, ref, text)
    seconds = len(samples) / sr
    path = out / f"sherpa-{ref_wav.stem}.wav"
    sf.write(str(path), samples, sr)
    rms = float(np.sqrt(np.mean(samples ** 2))) if len(samples) else 0.0
    print(f"[sherpa/{ref_wav.stem}] {seconds:.1f} s de audio en {dt:.1f} s -> RTF {dt / max(seconds, 1e-6):.2f}; rms {rms:.3f}; {path}")
    if seconds < 3 or rms < 1e-3:
        sys.exit("sherpa-onnx no generó audio útil")
    return {"segundos": seconds, "rtf": dt / seconds, "rms": rms}


def sherpa_tokens(model_dir: Path, sentence: str) -> tuple[str, list[int]]:
    """Lee los ids que sherpa-onnx registra en modo depuración (se ejecuta aparte para capturar stderr)."""
    code = (
        "import sys, numpy as np; sys.path.insert(0, sys.argv[3]); import myvoice_export as m; "
        "from pathlib import Path; tts = m.sherpa_tts(Path(sys.argv[1]), 1, True); "
        "ref = m.load_ref(Path(sys.argv[4])); m.sherpa_generate(tts, ref[: m.SR * 2], sys.argv[2])"
    )
    r = subprocess.run([sys.executable, "-c", code, str(model_dir), sentence, str(Path(__file__).parent),
                        str(model_dir / "ref_alba.wav")], capture_output=True, text=True, timeout=600)
    found = re.findall(r"token_ids \(len=\d+\):\s*([\d ]+)", r.stderr)
    texts = re.findall(r"Processing 1/\d+: (.*)", r.stderr)
    if not found or not texts:
        print(r.stderr[-2000:])
        raise RuntimeError("sherpa-onnx no registró los tokens")
    return texts[0], [int(x) for x in found[0].split()]


def sherpa_all(work: Path):
    pkg = work / "pack"
    import tokenizers

    official = tokenizers.Tokenizer.from_file(str(work / "tokenizer.json"))
    mismatches = 0
    for s in TOKEN_SENTENCES:
        # Se compara sobre el texto que el motor procesó de verdad (ya preparado y en mayúscula inicial).
        text, got = sherpa_tokens(pkg, normalize(s))
        ref = official.encode(text).ids
        same = got == ref
        mismatches += 0 if same else 1
        print(f"tokens {'OK ' if same else 'DIF'} {text!r}: sherpa={got} oficial={ref}")
    results = {name: sherpa_check(pkg, pkg / f"ref_{name}.wav", work / "out") for name in REFS}
    results["tokens_distintos"] = mismatches
    (work / "sherpa.json").write_text(json.dumps(results, indent=1), encoding="utf-8")
    if mismatches:
        sys.exit(f"{mismatches} frases tokenizadas distinto que el tokenizador oficial")


if __name__ == "__main__":
    cmd = sys.argv[1]
    if cmd == "run_old":
        run_old(sys.argv[2], sys.argv[3:])
    elif cmd == "sherpa_check":
        sherpa_check(Path(sys.argv[2]), Path(sys.argv[3]), Path(sys.argv[4]),
                     sys.argv[5] if len(sys.argv) > 5 else TEXT)
    else:
        {"prepare": prepare, "check": check, "add_bos": add_bos, "parity": parity, "sherpa": sherpa_all}[cmd](Path(sys.argv[2]))
