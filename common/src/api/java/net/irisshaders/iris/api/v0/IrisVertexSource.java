package net.irisshaders.iris.api.v0;

/**
 * Supplies the standard vertex inputs for a render pipeline from the mod's own vertex data.
 *
 * <p>This is meant for mods that draw with a custom vertex layout, for example GPU instancing where one
 * mesh binding is combined with a per-instance binding. Shader packs only know the standard entity inputs,
 * so Iris splices the GLSL returned by {@link #glsl()} into every pack program the pipeline is drawn with
 * and calls it at the start of {@code main()}. Packs keep working unchanged.</p>
 *
 * <p>The GLSL must declare the mod's own vertex inputs (plain {@code in} declarations whose names match
 * elements of the pipeline's vertex format bindings) and define exactly this function:</p>
 *
 * <pre>{@code
 * void iris_customVertex(out vec3 position, out vec3 normal, out vec4 color,
 *                        out vec2 uv0, out ivec2 overlay, out ivec2 light);
 * }</pre>
 *
 * <p>{@code position} is in the same space the pipeline's standard {@code Position} input would be in.
 * Only vertex inputs may be read; samplers and uniform blocks declared by the snippet are not bound.
 * Names starting with {@code iris_} other than {@code iris_customVertex} are reserved.</p>
 *
 * @since API v0.5
 */
@FunctionalInterface
public interface IrisVertexSource {
	/**
	 * @return the GLSL declarations and the {@code iris_customVertex} function described above
	 */
	String glsl();
}
