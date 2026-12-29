/*
 * CAVS Mesh for apps: models from CAVS DB, pulled, verified and run on the
 * device, with a cascade to a gateway.
 *
 * Every argument and result is UTF-8 JSON. A function that fails returns
 * NULL and, when `err` is not NULL, stores a JSON error in `*err`:
 *   {"error": {"message": "...", "type": "MESH-E-...", "code": "MESH-E-..."}}
 * Free every returned string, results and errors alike, with
 * cavs_mesh_free_string.
 */
#ifndef CAVS_MESH_H
#define CAVS_MESH_H

#ifdef __cplusplus
extern "C" {
#endif

typedef struct CavsMesh CavsMesh;

/* config: {"data_dir": "...", "source": "https://host/r/repo" | "/path",
 *          "cavs_token": "...", "requires": ["signed-by <hex>", ...],
 *          "gateway": "https://gw", "gateway_token": "...",
 *          "catalog": "https://cavchat-api.bitlakelab.com/v1/models/catalog"}
 * With "catalog" (a catalog v5: a URL, a file:// URL or a path, signed by the hub key
 * built in), a model the catalog lists is named by its id: cavs_mesh_ensure* download
 * it from its publisher (Ollama, Hugging Face), check it, convert it into the cache and
 * load it under that id. One installed here is loaded at the version installed, even
 * when the catalog has a later one; "update": true in the options installs that (the
 * version before is removed). One converted by an importer older than its catalog
 * entry's "importer_min" (whatever version is installed) is converted again at the
 * version installed first, with "convert" events: from the cache when it was kept as
 * it is, else from that version's files, downloaded again. A model installed from a hub
 * as "<id>@v1" counts as version 1 of the catalog model <id>. */
CavsMesh *cavs_mesh_open(const char *config, char **err);

/* -> {"model": "name@vN", "manifest_id": "...", "bytes_fetched": N, "offline": bool,
 *     "engine": "llama" | "candle" | "native" | "onnx" | "mock"} */
char *cavs_mesh_ensure(CavsMesh *mesh, const char *model, char **err);

/* options: {"engine": "native", "engine_args": {"adapters": "tone,legal", "threads": "4"},
 *           "update": false}
 * The native engine computes a GGUF model from CAVS DB's tensors (shared by
 * content between models and versions) with those adapters beside it. */
char *cavs_mesh_ensure_with(CavsMesh *mesh, const char *model, const char *options, char **err);

/* inputs: {"x": {"dtype": "f32", "shape": [1, 4], "data": [...]}}
 * -> {"outputs": {...}, "mesh": {...}} */
char *cavs_mesh_infer(CavsMesh *mesh, const char *model, const char *inputs, char **err);

/* request: an OpenAI chat request (its "model" may be left out) -> an OpenAI chat
 * response with "mesh". The native engine honours "temperature" (0: greedy), "top_p",
 * "top_k", "min_p", "seed", "max_tokens", "stop"; "tools" and "tool_choice" (rendered
 * with the model's own template; calls come back as "tool_calls", finish_reason
 * "tool_calls"); "session": an id the app picks, whose keys and values the engine keeps
 * so the next turn computes only what is new; "reasoning": true for a model's thinking
 * mode (the thoughts in message.reasoning_content). "mesh" carries "engine", "device"
 * and "timings": {"load_ms", "prefill_ms", "ttft_ms", "decode_ms", "prefill_tps",
 * "decode_tps", "reused_tokens", "image_ms", "audio_ms"}. */
char *cavs_mesh_chat(CavsMesh *mesh, const char *model, const char *request, char **err);

/* cavs_mesh_chat, with the answer handed to `on_text` piece by piece as the
 * model produces it, on the calling thread; return 0 from it to stop (finish_reason
 * "cancelled"). Only the answer's text is handed over, not its thoughts or tool
 * calls. The result is the whole response. A request may name an "adapter". */
typedef int (*cavs_mesh_on_text)(const char *text, void *user);
char *cavs_mesh_chat_stream(CavsMesh *mesh, const char *model, const char *request,
                            cavs_mesh_on_text on_text, void *user, char **err);

/* The local model first; `remote` on the gateway below `threshold` confidence. */
char *cavs_mesh_chat_or_escalate(CavsMesh *mesh, const char *local, const char *remote,
                                 const char *request, float threshold, char **err);

/* ---- The apps API: what a model gallery needs of the runtime ---------- */

/* Events while a model is made ready: {"model": "...", "phase": "resolve" | "fetch" |
 * "verify" | "materialize" | "load", "done": N, "total": N} (bytes while fetching and
 * materializing, steps otherwise; a total of 0 is unknown). A catalog v5 model's
 * phases are "resolve", "download" (bytes), "verify", "convert", "check", "cleanup" and
 * "load". Its errors carry the contract's codes (MESH-E-NO-SPACE, MESH-E-DIGEST,
 * MESH-E-SOURCE-GONE, MESH-E-SOURCE-UNREACHABLE, MESH-E-CONVERT-MISMATCH,
 * MESH-E-ENGINE-TOO-OLD, MESH-E-FORMAT-NEWER, MESH-E-CATALOG-SIGNATURE,
 * MESH-E-CATALOG-ROLLBACK, MESH-E-UNSUPPORTED) at the start of the message. Called on the calling
 * thread; return 0 to stop: the call then fails with code MESH-E-CANCELLED, and what
 * was fetched stays for the next time. */
typedef int (*cavs_mesh_on_event)(const char *json, void *user);

/* cavs_mesh_ensure_with plus events (on_event may be NULL). options as for
 * cavs_mesh_ensure_with, plus "device": "cpu" | "gpu" | "auto", "threads": N and
 * "context": N (positions). -> as cavs_mesh_ensure, plus "load_ms". */
char *cavs_mesh_ensure_progress(CavsMesh *mesh, const char *model, const char *options,
                                cavs_mesh_on_event on_event, void *user, char **err);

/* What the source offers, each model at its latest version:
 * -> {"models": [{"name": "...", "version": "vN", "versions": N, "manifest_id": "...",
 *                 "bytes": N, "format": "gguf" | "hf" | "onnx" | "other",
 *                 "labels": {"family": "...", "quantization": "...", ...}}]} */
char *cavs_mesh_catalog(CavsMesh *mesh, char **err);

/* The catalog v5 set as "catalog" in the config, verified against the hub key: the
 * backend's payload ({"version": 5, "serial", "importer_latest", "models": [...]}) with
 * each model's "installed", "installed_version" (an integer), "update_available",
 * "retired", "publisher" ("ollama" | "hf" | "cavsdb"), "missing_features" (what of
 * its "requires" this runtime lacks: one with any installs with MESH-E-ENGINE-TOO-OLD,
 * an update of the app) and "reconvert" (installed, converted by an importer older than
 * its "importer_min": the next cavs_mesh_ensure* converts it again, at the version
 * installed) with "reconvert_bytes" (what that downloads: 0 when it is converted again
 * from the store, a GGUF kept as it is; else its version's files, downloaded again, which
 * an app asks the user about before it calls cavs_mesh_ensure*), and "offline" (the copy
 * kept before: the catalog could not be
 * reached, or what it served was refused), "importer" and "features" beside "models". */
char *cavs_mesh_sources_catalog(CavsMesh *mesh, char **err);

/* The licence text of the catalog model `id` as its source publishes it, fetched once
 * and kept: -> {"id": "...", "text": "..." | null}. */
char *cavs_mesh_license(CavsMesh *mesh, const char *id, char **err);

/* The source's file object `key` (its `files` namespace: a catalog an app reads beside
 * the models), read from the source now (a server, a static export or a path);
 * nothing is kept, so with no network it fails:
 * -> {"key": "...", "bytes": N, "text": "..."}      (UTF-8)
 *    {"key": "...", "bytes": N, "data": "<base64>"} (anything else) */
char *cavs_mesh_read_file(CavsMesh *mesh, const char *key, char **err);

/* What the device holds:
 * -> {"models": [{"model": "name@vN", "name": "...", "manifest_id": "...",
 *                 "bytes_on_disk": N, "loaded": bool, "requested": ["name@latest", ...]}],
 *     "bytes_on_disk": N}      (the last: the whole cache)
 * A catalog model has "model" and "id" its catalog id, "version" its catalog version (an
 * integer), "ref" the store's reference and "importer" the version of the importer that
 * converted it (null for a hub's model). */
char *cavs_mesh_installed(CavsMesh *mesh, char **err);

/* Unload `model` (a reference ensured, name@vN or a name) and delete its local copy:
 * its view, and whatever of it no other model on the device shares.
 * -> {"removed": bool, "bytes_freed": N} */
char *cavs_mesh_remove(CavsMesh *mesh, const char *model, char **err);

/* Free the engine's memory; the files stay. -> {"unloaded": bool} */
char *cavs_mesh_unload(CavsMesh *mesh, const char *model, char **err);

/* An OpenAI embeddings request ({"input": "..." | ["...", ...]}) -> an OpenAI embeddings
 * response ({"data": [{"index": i, "embedding": [...]}]}) with "mesh". For a model with
 * towers (EmbeddingGemma 2) an input may also be a part, {"type": "image_url",
 * "image_url": {"url": "data:image/png;base64,...", "detail": "low"}} (PNG, JPEG, WebP;
 * "detail" as in chat: low 70 soft tokens, high 560, 280 by default; or "max_soft_tokens":
 * 70, 140, 280, 560 or 1120) or {"type": "input_audio",
 * "input_audio": {"data": "<base64 WAV>", "format": "wav"}}, or a list of parts (text
 * among them) embedded together: one embedding each input. */
char *cavs_mesh_embed(CavsMesh *mesh, const char *model, const char *request, char **err);

/* Forget the context a chat session (a request's "session") cached. -> {"reset": bool} */
char *cavs_mesh_session_reset(CavsMesh *mesh, const char *session, char **err);

/* -> {"version": "...", "importer": N, "features": ["sources", ...] (what a catalog
 *     entry's "requires" is checked against, as serve's /v1/status says),
 *     "engines": ["native", "onnx", ...],
 *     "cpu": {"arch": "...", "cores": N, "features": [...]},
 *     "gpus": [{"name": "...", "backend": "metal" | "vulkan" | ..., "kind": "...", "memory": N}],
 *     "memory": {"total": N, "available": N}}      (0: the system does not say) */
char *cavs_mesh_device_info(CavsMesh *mesh, char **err);

/* Speech to text (Parakeet TDT v3 on the native engine). request: {"audio": {"data":
 * "<base64 WAV, or a data URL>"}, "language": "en" (optional: Parakeet tells languages
 * apart itself), "timestamps": bool} -> {"text": "...", "segments": [{"start_ms", "end_ms",
 * "text"}] (sentences; timed with "timestamps"), "words": [{"start_ms", "end_ms", "text"}]
 * (with "timestamps"), "mesh": {..., "timings": {"load_ms", "audio_duration_ms",
 * "compute_ms", "rtf"}}}. Any rate and channel count (resampled to 16 kHz).
 * MESH-E-UNSUPPORTED from an engine that does not transcribe. */
char *cavs_mesh_transcribe(CavsMesh *mesh, const char *model, const char *request, char **err);

/* Text to speech. request: {"input": "...", "voice": "...", "speed": 1.0}
 * -> {"audio": {"data": "<base64 WAV>", "sample_rate": N}, "voices": [...], "mesh": {...}} */
char *cavs_mesh_speak(CavsMesh *mesh, const char *model, const char *request, char **err);

/* Interactive segmentation (Gallery's Magic touch). request: {"image": {"data": "<base64
 * PNG/JPEG/WebP, or a data URL>"}, "strokes": [{"brush": "positive" | "negative" | "lasso",
 * "points": [[x, y], ...]}]} or "points": [{"x": 0.5, "y": 0.5}] (positive taps); points are
 * fractions of the width and height from the top left; "mask_format": "png" for a PNG mask
 * -> {"mask": {"width": N, "height": N, "format": "raw" | "png", "data": "<base64, a byte a
 * pixel, round(255 p), row by row>"}, "coverage": share above 1/2, "timings": {"load_ms",
 * "image_ms" (0 when the picture is the last one's), "decode_ms"}, "mesh": {...}} */
char *cavs_mesh_segment(CavsMesh *mesh, const char *model, const char *request, char **err);

/* Typed decisions: a probability for every option, nothing generated (the System One API's
 * shape). request: {"state": "..." | {...}, "images": ["data:image/png;base64,..."],
 * "questions": {"<id>": {"type": "noul" | "choice" | "score", "instructions": "...",
 * "criteria": {"option": "what it means" | null, ...} | ["lowest level", ...]}}}
 * -> {"answers": {"<id>": {"type": "noul", "noul": 0.98} | {"type": "choice", "choice": "...",
 * "probabilities": {...}, "confidence": 0.9} | {"type": "score", "score": 1.7, "legend": {...},
 * "probabilities": {...}, "confidence": 0.6}}, "usage": {"input_tokens": N, "output_tokens": 0},
 * "mesh": {...}}. A choice with "multiple": true answers {"choices": [...], "probabilities"}, and
 * a question of type "entities" {"entities": [{"label", "text", "start", "end", "score"}]}, from
 * the models that do. MESH-E-UNSUPPORTED from an engine that does not decide. */
char *cavs_mesh_decide(CavsMesh *mesh, const char *model, const char *request, char **err);

void cavs_mesh_free_string(char *s);
void cavs_mesh_close(CavsMesh *mesh);

/* Static: do not free. */
const char *cavs_mesh_version(void);

#ifdef __cplusplus
}
#endif

#endif /* CAVS_MESH_H */
