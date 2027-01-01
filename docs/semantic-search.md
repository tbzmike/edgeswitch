# Optional offline semantic app search
From **Settings → App descriptions**, download descriptions as before. Open **Smart semantic search**, then download and build the index. The app does not send descriptions or search queries to a model provider. Model installation downloads only these public pinned assets, about 23 MB total. Build/update occurs only on request, can be cancelled, and reuses unchanged entries. Enable semantic search when the index is ready. Delete the model/index to remove these optional files; ordinary search remains available.

Exact names, tags, shortcuts, settings and description keywords retain their established rankings. The semantic worker is separate and debounced and appends meaning-only results below them. Picker semantic matching is restricted to already eligible choices (never authorizes a link/file handler). Meaning matches are approximate and may be incorrect. Model covers English; other languages retain normal search.

Auto uses exact cosine ranking under 1,024 vectors and HNSW above. Exact and HNSW can be set manually. HNSW links are built and persisted with the vector index. Closing the panel or after 15 seconds of query inactivity, the model session and vectors are released; no index refresh or model download occurs in the background. Model startup and embedding latency are device-dependent.

## Provenance and integrity
- ONNX Runtime Android 1.22.0, MIT, pinned SHA-256 in third-party/onnxruntime. Native libraries for supported ABIs are bundled; ORT is not initialized unless semantic search or setup runs.
- sentence-transformers/all-MiniLM-L6-v2, revision `1110a243fdf4706b3f48f1d95db1a4f5529b4d41`, Apache-2.0: https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2
- `onnx/model_qint8_arm64.onnx` (portable quantized weights): SHA-256 `4278337fd0ff3c68bfb6291042cad8ab363e1d9fbc43dcb499fe91c871902474`
- `vocab.txt`: SHA-256 `07eced375cec144d27c900241f3e339478dec958f92fddbc551f295c992038a3`
- The model and vocabulary are not included in the source archive; they are downloaded on setup and hash-checked before use. License: https://www.apache.org/licenses/LICENSE-2.0
- HNSW design: Malkov and Yashunin, https://arxiv.org/abs/1603.09320. The implementation is local Java source.
