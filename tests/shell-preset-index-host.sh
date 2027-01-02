#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
work=$(mktemp -d); trap 'rm -rf "$work"' EXIT
base=https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2/resolve/1110a243fdf4706b3f48f1d95db1a4f5529b4d41
curl -fsSL --retry 3 "$base/onnx/model_qint8_arm64.onnx" -o "$work/model.onnx"
curl -fsSL --retry 3 "$base/vocab.txt" -o "$work/vocab.txt"
curl -fsSL --retry 3 https://repo.maven.apache.org/maven2/com/microsoft/onnxruntime/onnxruntime/1.22.0/onnxruntime-1.22.0.jar -o "$work/ort-host.jar"
(cd "$work"; echo '4278337fd0ff3c68bfb6291042cad8ab363e1d9fbc43dcb499fe91c871902474  model.onnx' | sha256sum -c; echo '07eced375cec144d27c900241f3e339478dec958f92fddbc551f295c992038a3  vocab.txt' | sha256sum -c; echo '41bb3b51b6a2e489cd39f538d5a1c74e4333845ab1ccad63e752b6f19ebeee45  ort-host.jar' | sha256sum -c)
src=src/main/java/za/co/edgeswitch/sidebar
mkdir -p "$work/classes"
java -m jdk.compiler/com.sun.tools.javac.Main -cp "$work/ort-host.jar" -d "$work/classes" "$src"/{SemanticWordpiece,SemanticEncoder,SemanticVectorIndex,SemanticCache,SemanticWork,LocalShellPresets,LocalShellOutput,SearchRank}.java tests/ShellPresetIndexTest.java
java -cp "$work/classes:$work/ort-host.jar" za.co.edgeswitch.sidebar.ShellPresetIndexTest "$work/model.onnx" "$work/vocab.txt" src/main/assets/edgeswitch-shell-presets-v1.bin "$@"
