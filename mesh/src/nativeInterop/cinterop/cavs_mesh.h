/*
 * CAVS Mesh for apps (cavs-mesh crates/mesh-ffi/include/cavs_mesh.h).
 *
 * scripts/build-natives.sh replaces this copy with the header of the pinned
 * runtime; until then it declares what docs/API.md §1 specifies.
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

CavsMesh *cavs_mesh_open(const char *config, char **err);
char *cavs_mesh_ensure(CavsMesh *mesh, const char *model, char **err);
char *cavs_mesh_ensure_with(CavsMesh *mesh, const char *model, const char *options, char **err);
char *cavs_mesh_infer(CavsMesh *mesh, const char *model, const char *inputs, char **err);
char *cavs_mesh_chat(CavsMesh *mesh, const char *model, const char *request, char **err);

typedef int (*cavs_mesh_on_text)(const char *text, void *user);
char *cavs_mesh_chat_stream(CavsMesh *mesh, const char *model, const char *request,
                            cavs_mesh_on_text on_text, void *user, char **err);
char *cavs_mesh_chat_or_escalate(CavsMesh *mesh, const char *local, const char *remote,
                                 const char *request, float threshold, char **err);

typedef int (*cavs_mesh_on_event)(const char *json, void *user);
char *cavs_mesh_ensure_progress(CavsMesh *mesh, const char *model, const char *options,
                                cavs_mesh_on_event on_event, void *user, char **err);
char *cavs_mesh_catalog(CavsMesh *mesh, char **err);
char *cavs_mesh_installed(CavsMesh *mesh, char **err);
char *cavs_mesh_remove(CavsMesh *mesh, const char *model, char **err);
char *cavs_mesh_unload(CavsMesh *mesh, const char *model, char **err);
char *cavs_mesh_embed(CavsMesh *mesh, const char *model, const char *request, char **err);
char *cavs_mesh_session_reset(CavsMesh *mesh, const char *session, char **err);
char *cavs_mesh_device_info(CavsMesh *mesh, char **err);
char *cavs_mesh_transcribe(CavsMesh *mesh, const char *model, const char *request, char **err);
char *cavs_mesh_speak(CavsMesh *mesh, const char *model, const char *request, char **err);
char *cavs_mesh_segment(CavsMesh *mesh, const char *model, const char *request, char **err);

void cavs_mesh_free_string(char *s);
void cavs_mesh_close(CavsMesh *mesh);

/* Static: do not free. */
const char *cavs_mesh_version(void);

#ifdef __cplusplus
}
#endif

#endif /* CAVS_MESH_H */
