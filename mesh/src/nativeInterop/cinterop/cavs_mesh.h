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
 *          "gateway": "https://gw", "gateway_token": "..."} */
CavsMesh *cavs_mesh_open(const char *config, char **err);

/* -> {"model": "name@vN", "manifest_id": "...", "bytes_fetched": N, "offline": bool,
 *     "engine": "llama" | "candle" | "native" | "onnx" | "mock"} */
char *cavs_mesh_ensure(CavsMesh *mesh, const char *model, char **err);

/* options: {"engine": "native", "engine_args": {"adapters": "tone,legal", "threads": "4"}}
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
 * materializing, steps otherwise; a total of 0 is unknown). Called on the calling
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

/* What the device holds:
 * -> {"models": [{"model": "name@vN", "name": "...", "manifest_id": "...",
 *                 "bytes_on_disk": N, "loaded": bool, "requested": ["name@latest", ...]}],
 *     "bytes_on_disk": N}      (the last: the whole cache) */
char *cavs_mesh_installed(CavsMesh *mesh, char **err);

/* Unload `model` (a reference ensured, name@vN or a name) and delete its local copy:
 * its view, and whatever of it no other model on the device shares.
 * -> {"removed": bool, "bytes_freed": N} */
char *cavs_mesh_remove(CavsMesh *mesh, const char *model, char **err);

/* Free the engine's memory; the files stay. -> {"unloaded": bool} */
char *cavs_mesh_unload(CavsMesh *mesh, const char *model, char **err);

/* An OpenAI embeddings request ({"input": "..." | ["...", ...]}; parts such as
 * {"type": "image_url", ...} for a model that embeds images) -> an OpenAI embeddings
 * response ({"data": [{"index": i, "embedding": [...]}]}) with "mesh". */
char *cavs_mesh_embed(CavsMesh *mesh, const char *model, const char *request, char **err);

/* Forget the context a chat session (a request's "session") cached. -> {"reset": bool} */
char *cavs_mesh_session_reset(CavsMesh *mesh, const char *session, char **err);

/* -> {"version": "...", "engines": ["native", "onnx", ...],
 *     "cpu": {"arch": "...", "cores": N, "features": [...]},
 *     "gpus": [{"name": "...", "backend": "metal" | "vulkan" | ..., "kind": "...", "memory": N}],
 *     "memory": {"total": N, "available": N}}      (0: the system does not say) */
char *cavs_mesh_device_info(CavsMesh *mesh, char **err);

/* Speech to text. request: {"audio": {"data": "<base64 WAV>"}, "language": "en",
 * "timestamps": bool} -> {"text": "...", "segments": [{"start_ms", "end_ms", "text"}],
 * "mesh": {...}}. MESH-E-UNSUPPORTED from an engine that does not transcribe. */
char *cavs_mesh_transcribe(CavsMesh *mesh, const char *model, const char *request, char **err);

/* Text to speech. request: {"input": "...", "voice": "...", "speed": 1.0}
 * -> {"audio": {"data": "<base64 WAV>", "sample_rate": N}, "voices": [...], "mesh": {...}} */
char *cavs_mesh_speak(CavsMesh *mesh, const char *model, const char *request, char **err);

/* Interactive segmentation. request: {"image": {"data": "<base64 PNG/JPEG>"},
 * "points": [{"x": 0.5, "y": 0.5}]} (normalized)
 * -> {"mask": {"width": N, "height": N, "data": "<base64, a byte a pixel>"}, "mesh": {...}} */
char *cavs_mesh_segment(CavsMesh *mesh, const char *model, const char *request, char **err);

void cavs_mesh_free_string(char *s);
void cavs_mesh_close(CavsMesh *mesh);

/* Static: do not free. */
const char *cavs_mesh_version(void);

#ifdef __cplusplus
}
#endif

#endif /* CAVS_MESH_H */
