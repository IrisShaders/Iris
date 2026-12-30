package net.irisshaders.iris.pipeline.programs;

import com.mojang.blaze3d.platform.GlUtil;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.irisshaders.iris.gl.shader.ShaderWorkarounds;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL20C;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

public final class ParallelShaderCompile {
	private static final Set<String> IRIS_ATTRIBUTES = Set.of("Position", "Color", "Normal", "UV0", "UV1", "UV2");
	private static final PatchShaderType[] ATTACH_ORDER = {
		PatchShaderType.FRAGMENT, PatchShaderType.VERTEX, PatchShaderType.GEOMETRY,
		PatchShaderType.TESS_CONTROL, PatchShaderType.TESS_EVAL
	};

	private static boolean warming;

	private ParallelShaderCompile() {
	}

	public static boolean isWarming() {
		return warming;
	}

	public static void warm(Function<ShaderKey, ShaderInstance> factory, Set<ShaderInstance> loadedShaders) {
		if (!isAmdGpu()) {
			return;
		}

		warming = true;
		try {
			for (ShaderKey key : ShaderKey.values()) {
				factory.apply(key);
				loadedShaders.remove(null);
			}
		} finally {
			warming = false;
		}
	}

	public static void submit(Map<PatchShaderType, String> sources, VertexFormat format) {
		int program = GL20C.glCreateProgram();
		for (PatchShaderType type : ATTACH_ORDER) {
			String source = sources.get(type);
			if (source == null) {
				continue;
			}
			int shader = GL20C.glCreateShader(type.glShaderType.id);
			ShaderWorkarounds.safeShaderSource(shader, source);
			GL20C.glCompileShader(shader);
			GL20C.glAttachShader(program, shader);
			GL20C.glDeleteShader(shader);
		}

		List<String> attributes = format.getElementAttributeNames();
		for (int i = 0; i < attributes.size(); i++) {
			String name = attributes.get(i);
			GL20C.glBindAttribLocation(program, i, IRIS_ATTRIBUTES.contains(name) ? "iris_" + name : name);
		}
		GL20C.glLinkProgram(program);
		GL20C.glDeleteProgram(program);
	}

	private static boolean isAmdGpu() {
		String vendor = GlUtil.getVendor();
		if (vendor != null) {
			String upperVendor = vendor.toUpperCase(Locale.ROOT);
			if (upperVendor.contains("AMD") || upperVendor.contains("ATI")) {
				return true;
			}
		}
		String renderer = GlUtil.getRenderer();
		if (renderer != null) {
			String upperRenderer = renderer.toUpperCase(Locale.ROOT);
			return upperRenderer.contains("RADEON") || upperRenderer.contains("AMD");
		}
		return false;
	}
}
