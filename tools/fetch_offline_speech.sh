#!/usr/bin/env bash
# Fetches what the assistant needs to work without internet, pinned by checksum:
#  - sherpa-onnx 1.13.4 for Android (Apache-2.0). Not 2.x: that line dropped the Arabic front end the voice needs.
#  - the Arabic recogniser: NVIDIA's stt_ar_fastconformer_hybrid_large_pc_v1.0 (CC-BY-4.0), as int8 ONNX
#  - the Arabic voice: Piper ar_JO kareem medium, int8, with espeak-ng's data (GPL-3.0)
set -euo pipefail
cd "$(dirname "$0")/.."
OUT=app/src/main/assets/offline
mkdir -p app/libs "$OUT/asr" "$OUT/tts"
get() { # file url sha256
  if [ -s "$1" ] && echo "$3  $1" | sha256sum -c --status; then return; fi
  for i in 1 2 3 4 5 6; do curl -fsSL --retry 3 -o "$1" "$2" && break; sleep $((i * 10)); done
  echo "$3  $1" | sha256sum -c -
}
GH=https://github.com/k2-fsa/sherpa-onnx/releases/download
HF=https://huggingface.co/vladadu/stt-ar-fastconformer-sherpa-onnx/resolve/d5c6da24c02108937bb393f907f5d5bf04777381
get app/libs/sherpa-onnx.aar "$GH/v1.13.4/sherpa-onnx-static-link-onnxruntime-1.13.4.aar" dc5ac19a28dee3bffc5e5a5d50cb6afa977703fc4a7ee535a308506990fdd295
get "$OUT/asr/encoder.int8.onnx" "$HF/encoder.int8.onnx" fc3315c9b0fc17d066bd00cb50f927ae9a2c1375c237c79b0362747131dd5440
get "$OUT/asr/decoder.int8.onnx" "$HF/decoder.int8.onnx" 396ec592952edb3cd129cda92c9e71ec5c47b51cb1e6cd9f631accc9a608789f
get "$OUT/asr/joiner.int8.onnx" "$HF/joiner.int8.onnx" 0dd981f261e96cd111626a64e558f8978714c3244109674ba4604d4162b7deea
get "$OUT/asr/tokens.txt" "$HF/tokens.txt" b5d39b52143723e71d997ed5dd8a68aa5facbd0a7c84a47669f83b0033d33164
if [ ! -s "$OUT/tts/voice.onnx" ]; then
  T=$(mktemp -d)
  get "$T/v.tar.bz2" "$GH/tts-models/vits-piper-ar_JO-kareem-medium-int8.tar.bz2" 215910431bbe8236b77242b19d869a4eda6073e9cd424bec45b6d4a59a790d82
  tar xjf "$T/v.tar.bz2" -C "$T" --strip-components=1
  cp "$T/tokens.txt" "$T/MODEL_CARD" "$OUT/tts/"
  # Only Arabic and English of espeak-ng's languages: the rest is 15 MB the car would never use.
  mkdir -p "$OUT/tts/espeak-ng-data/lang/sem" "$OUT/tts/espeak-ng-data/lang/gmw"
  for f in phondata phonindex phontab intonations phondata-manifest ar_dict en_dict; do [ -f "$T/espeak-ng-data/$f" ] && cp "$T/espeak-ng-data/$f" "$OUT/tts/espeak-ng-data/"; done
  cp "$T"/espeak-ng-data/lang/sem/ar "$OUT/tts/espeak-ng-data/lang/sem/"; cp "$T"/espeak-ng-data/lang/gmw/en* "$OUT/tts/espeak-ng-data/lang/gmw/"
  mv "$T"/*.onnx "$OUT/tts/voice.onnx"
  rm -rf "$T"
fi
# The woman's voice: Piper ar_JO dii high, int8 (CC BY-NC-SA 4.0: not for commercial use). It shares the other voice's espeak-ng data.
mkdir -p "$OUT/tts-female"
if [ ! -s "$OUT/tts-female/voice.onnx" ]; then
  T=$(mktemp -d)
  get "$T/v.tar.bz2" "$GH/tts-models/vits-piper-ar_JO-SA_dii-high-int8.tar.bz2" 02f6f990b31323b7f36c8c68c3a5dc7f7c9f3db555c632310693cf7d82b9540e
  tar xjf "$T/v.tar.bz2" -C "$T" --strip-components=1
  cp "$T/tokens.txt" "$T/README.md" "$OUT/tts-female/"
  mv "$T"/*.onnx "$OUT/tts-female/voice.onnx"
  rm -rf "$T"
fi
du -sh app/libs/sherpa-onnx.aar "$OUT"
