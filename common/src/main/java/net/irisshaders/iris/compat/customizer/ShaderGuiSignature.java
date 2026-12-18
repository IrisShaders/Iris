package net.irisshaders.iris.compat.customizer;

import java.util.regex.Pattern;

/** Recognizes the generated ShaderGUI vertex-shader contract, not pack ownership. */
final class ShaderGuiSignature {
	private static final Pattern COMMENTS = Pattern.compile("/\\*.*?\\*/|//[^\\r\\n]*", Pattern.DOTALL);
	private static final Pattern DEFINITION = Pattern.compile("\\bvoid\\s+czsg_place\\s*\\(\\s*inout\\s+vec3\\s+\\w+\\s*,\\s*inout\\s+vec4\\s+\\w+\\s*\\)");
	private static final Pattern CALL = Pattern.compile("\\bczsg_place\\s*\\(\\s*czsgPos\\s*,\\s*czsgTint\\s*\\)\\s*;");
	private static final Pattern TINT = Pattern.compile("\\bvec4\\s+czsgTint\\s*;");

	private ShaderGuiSignature() {
	}

	static boolean matches(String source) {
		String code = COMMENTS.matcher(source).replaceAll(" ");
		return DEFINITION.matcher(code).find() && CALL.matcher(code).find() && TINT.matcher(code).find();
	}

	static boolean isTextPipeline(String path) {
		// Pipeline locations are diagnostic hints, not a way to identify individual glyphs.
		for (String part : path.split("[/_]")) {
			if (part.equals("text")) {
				return true;
			}
		}
		return false;
	}
}
