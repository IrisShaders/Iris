package net.irisshaders.iris.compat.customizer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShaderGuiSignatureTest {
	private static final String GENERATED = """
		vec4 czsgTint;
		void czsg_place(inout vec3 pos, inout vec4 tint) {}
		void main() {
			vec3 czsgPos = Position;
			czsg_place(czsgPos, czsgTint);
		}
		""";

	@Test
	void recognizesGeneratedAndLayeredSource() {
		assertTrue(ShaderGuiSignature.matches(GENERATED));
		assertTrue(ShaderGuiSignature.matches("#version 330\n" + GENERATED + "\nvoid other() {}"));
	}

	@Test
	void rejectsVanillaPartialAndCommentOnlySignatures() {
		assertFalse(ShaderGuiSignature.matches("void main() {}"));
		assertFalse(ShaderGuiSignature.matches(GENERATED.replace("vec4 czsgTint;", "")));
		assertFalse(ShaderGuiSignature.matches(GENERATED.replace("czsg_place(czsgPos, czsgTint);", "")));
		assertFalse(ShaderGuiSignature.matches("/*" + GENERATED + "*/"));
		assertFalse(ShaderGuiSignature.matches("//" + GENERATED.replace("\n", "\n//")));
	}

	@Test
	void acceptsWhitespaceAndRejectsUnrelatedNames() {
		assertTrue(ShaderGuiSignature.matches(GENERATED.replace("czsg_place(", "czsg_place ( ")));
		assertFalse(ShaderGuiSignature.matches(GENERATED.replace("czsg_place", "other_place")));
	}

	@Test
	void recognizesTextPipelineLocationHints() {
		assertTrue(ShaderGuiSignature.isTextPipeline("pipeline/gui_text"));
		assertTrue(ShaderGuiSignature.isTextPipeline("pipeline/text_see_through"));
		assertFalse(ShaderGuiSignature.isTextPipeline("pipeline/textured"));
		assertFalse(ShaderGuiSignature.isTextPipeline("pipeline/terrain_solid"));
	}
}
