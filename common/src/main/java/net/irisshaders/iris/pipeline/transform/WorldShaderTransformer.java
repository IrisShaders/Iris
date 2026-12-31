package net.irisshaders.iris.pipeline.transform;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import io.github.douira.glsl_transformer.ast.node.declaration.TypeAndInitDeclaration;
import io.github.douira.glsl_transformer.ast.node.expression.ReferenceExpression;
import io.github.douira.glsl_transformer.ast.node.expression.unary.MemberAccessExpression;
import io.github.douira.glsl_transformer.ast.node.external_declaration.DeclarationExternalDeclaration;
import io.github.douira.glsl_transformer.ast.node.type.qualifier.StorageQualifier.StorageType;
import io.github.douira.glsl_transformer.ast.node.type.specifier.BuiltinNumericTypeSpecifier;
import io.github.douira.glsl_transformer.ast.print.ASTPrinter;
import io.github.douira.glsl_transformer.ast.print.PrintType;
import io.github.douira.glsl_transformer.ast.query.RootSupplier;
import io.github.douira.glsl_transformer.ast.transform.ASTInjectionPoint;
import io.github.douira.glsl_transformer.ast.transform.JobParameters;
import io.github.douira.glsl_transformer.ast.transform.SingleASTTransformer;
import io.github.douira.glsl_transformer.util.LRUCache;
import io.github.douira.glsl_transformer.util.Type;
import net.irisshaders.iris.backend.PipelineState;
import net.irisshaders.iris.pipeline.transform.transformer.CommonTransformer;
import net.irisshaders.iris.pipeline.transform.transformer.DepthTransformer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class WorldShaderTransformer {
	private static final Map<MatrixKey, String> matrixCache = new LRUCache<>(256);
	private static final Map<VertexInputKey, String> vertexCache = new LRUCache<>(256);
	private static final Map<AttributeKey, List<PipelineState.Attribute>> attributeCache = new LRUCache<>(256);
	private static final Map<CustomVertexKey, String> customVertexCache = new LRUCache<>(64);
	private static final String CUSTOM_VERTEX_FUNCTION = "iris_customVertex";

	public static int fallbackVertexBinding(List<VertexFormat> formats) {
		for (int i = 0; i < formats.size(); i++) {
			if (formats.get(i) == null) {
				return i;
			}
		}

		return formats.size();
	}

	public static Map<String, GpuFormat> availableFormats(List<VertexFormat> formats) {
		var available = new HashMap<String, GpuFormat>();

		for (var format : formats) {
			if (format != null) {
				for (var element : format.getElements()) {
					available.put(element.name(), element.format());
					available.put("iris_" + element.name(), element.format());
				}
			}
		}

		return available;
	}

	public static List<PipelineState.Attribute> attributes(String source, List<VertexFormat> formats) {
		var key = new AttributeKey(source, Collections.unmodifiableList(new ArrayList<>(formats)));
		var cached = attributeCache.get(key);

		if (cached != null) {
			return cached;
		}

		var tree = new SingleASTTransformer<JobParameters>().parseSeparateTranslationUnit(source);
		var result = new ArrayList<PipelineState.Attribute>();
		tree.getRoot().nodeIndex.getStream(TypeAndInitDeclaration.class).forEach(declaration -> {
			var qualifier = declaration.getType().getTypeQualifier();

			if (!Glsl.hasStorage(qualifier, StorageType.IN)) {
				return;
			}

			for (var member : declaration.getMembers()) {
				String name = member.getName().getName();
				int location = Glsl.integer(Glsl.layout(qualifier, "location").getExpression(), tree.getRoot());
				boolean found = false;

				for (int binding = 0; binding < formats.size(); binding++) {
					var format = formats.get(binding);

					if (format == null) {
						continue;
					}

					for (var element : format.getElements()) {
						if (name.equals(element.name()) || vertexAttributeName(name).equals(element.name())) {
							result.add(new PipelineState.Attribute(location, binding, element.format(), element.offset(), name));
							found = true;
						}
					}
				}

				if (!found) {
					var type = Glsl.uniformType((BuiltinNumericTypeSpecifier) declaration.getType().getTypeSpecifier(), member,
						tree.getRoot());
					GpuFormat format = zeroAttributeFormat(type);
					int columns = type.dimensions().stream().reduce(type.columns(), Math::multiplyExact);
					int locations = (type.rows() * type.scalarBytes() + 15) / 16;

					for (int column = 0; column < columns; column++) {
						result.add(new PipelineState.Attribute(location + column * locations, fallbackVertexBinding(formats), format, 0, name));
					}
				}
			}
		});

		var attributes = List.copyOf(result);
		attributeCache.put(key, attributes);
		return attributes;
	}

	public static GpuFormat zeroAttributeFormat(Std140Type type) {
		if (type.scalarBytes() == 8) {
			throw new UnsupportedOperationException("unsupported 64-bit vertex input format");
		}

		String channels = switch (type.rows()) {
			case 1 -> "R32";
			case 2 -> "RG32";
			case 3 -> "RGB32";
			default -> "RGBA32";
		};
		String kind = type.glsl().startsWith("u") ? "UINT" : type.glsl().startsWith("i") ? "SINT" : "FLOAT";

		return GpuFormat.valueOf(channels + "_" + kind);
	}

	public static String vertexAttributeName(String name) {
		return switch (name) {
			case "vaPosition", "vaColor", "vaNormal", "vaUV0", "vaUV1", "vaUV2" -> name.substring(2);
			default -> name.startsWith("iris_") ? name.substring(5) : name;
		};
	}

	public static Map<PatchShaderType, String> vertexInputs(Map<PatchShaderType, String> sources, Map<String, GpuFormat> available) {
		var key = new VertexInputKey(sources.get(PatchShaderType.VERTEX), Collections.unmodifiableMap(new HashMap<>(available)));
		var cached = vertexCache.get(key);

		if (cached != null) {
			var result = new EnumMap<PatchShaderType, String>(PatchShaderType.class);
			result.putAll(sources);
			result.put(PatchShaderType.VERTEX, cached);
			return result;
		}

		var parser = new SingleASTTransformer<JobParameters>();
		var tree = parser.parseSeparateTranslationUnit(sources.get(PatchShaderType.VERTEX));

		for (var external : List.copyOf(tree.getChildren())) {
			if (!(external instanceof DeclarationExternalDeclaration wrapper) || !(wrapper.getDeclaration() instanceof TypeAndInitDeclaration declaration) || !Glsl.hasStorage(
				declaration.getType().getTypeQualifier(), StorageType.IN)) {
				continue;
			}

			for (var member : new ArrayList<>(declaration.getMembers())) {
				String name = member.getName().getName();
				GpuFormat format = available.getOrDefault(name, available.get(vertexAttributeName(name)));

				if (format == null && tree.getRoot().identifierIndex.getStream(name).count() == 1) {
					member.detachAndDelete();
					continue;
				}

				String type = ASTPrinter.print(PrintType.COMPACT, declaration.getType().getTypeSpecifier()).trim();

				if (format != null) {
					String component = format.componentType().name();
					String prefix = component.startsWith("UINT_") ? "u" : component.startsWith("SINT_") ? "i" : "";
					String vector = type.replaceFirst("^[iu]", "");
					String inputType = vector.startsWith("vec") ? prefix + vector : prefix.equals("u") ? "uint" : prefix.equals(
						"i") ? "int" : "float";

					if (!type.equals(inputType)) {
						member.detachAndDelete();
						tree.getRoot().replaceReferenceExpressions(parser, name, type + "(" + name + ")");
						tree.parseAndInjectNode(parser, ASTInjectionPoint.BEFORE_DECLARATIONS, "in " + inputType + " " + name + ";");
					}

					continue;
				}

				String value = switch (name) {
					case "iris_UV0" -> type + "(0.5)";
					case "iris_UV1" -> type + "(0)";
					case "iris_UV2" -> type + "(240)";
					case "iris_Color" -> type + "(1)";
					case "iris_Normal" -> type + "(0,0,1)";
					case "iris_Entity", "mc_Entity", "at_tangent", "mc_midTexCoord", "at_midBlock" ->
						type.endsWith("vec4") ? type + "(0,0,0,1)" : type + "(0)";
					default -> null;
				};

				if (value == null) {
					var numeric = Glsl.uniformType((BuiltinNumericTypeSpecifier) declaration.getType().getTypeSpecifier(), member,
						tree.getRoot());

					if (numeric.scalarBytes() == 8) {
						String variable = numeric.declaration(name);
						member.detachAndDelete();
						tree.parseAndInjectNode(parser, ASTInjectionPoint.BEFORE_DECLARATIONS,
							"const " + variable.substring(0, variable.length() - 1) + " = " + numeric.zeroConstant() + ";");
					}

					continue;
				}

				member.detachAndDelete();
				tree.parseAndInjectNode(parser, ASTInjectionPoint.BEFORE_DECLARATIONS, "const " + type + " " + name + " = " + value + ";");
			}

			if (declaration.getMembers().isEmpty()) {
				declaration.getParent().detachAndDelete();
			}
		}

		var result = new EnumMap<PatchShaderType, String>(PatchShaderType.class);
		result.putAll(sources);
		result.put(PatchShaderType.VERTEX, ASTPrinter.print(PrintType.INDENTED, tree));
		vertexCache.put(key, result.get(PatchShaderType.VERTEX));

		return result;
	}

	/**
	 * Lets a mod supplied {@code iris_customVertex} function (see {@code IrisVertexSource}) provide the standard vertex
	 * inputs. The inputs the pack reads become plain globals that are filled at the start of {@code main()}, the same
	 * way the Distant Horizons transformers use {@code _vert_init()}. Inputs the function does not provide, such as
	 * {@code iris_Entity} or {@code at_tangent}, stay vertex inputs and are handled by {@link #vertexInputs} as usual.
	 */
	public static Map<PatchShaderType, String> customVertexInputs(Map<PatchShaderType, String> sources, String customVertex) {
		var key = new CustomVertexKey(sources.get(PatchShaderType.VERTEX), customVertex);
		var cached = customVertexCache.get(key);
		var result = new EnumMap<PatchShaderType, String>(PatchShaderType.class);
		result.putAll(sources);

		if (cached != null) {
			result.put(PatchShaderType.VERTEX, cached);
			return result;
		}

		var parser = new SingleASTTransformer<JobParameters>();
		var tree = parser.parseSeparateTranslationUnit(sources.get(PatchShaderType.VERTEX));
		var assignments = new ArrayList<String>();

		for (var external : List.copyOf(tree.getChildren())) {
			if (!(external instanceof DeclarationExternalDeclaration wrapper) || !(wrapper.getDeclaration() instanceof TypeAndInitDeclaration declaration) || !Glsl.hasStorage(
				declaration.getType().getTypeQualifier(), StorageType.IN)) {
				continue;
			}

			String type = ASTPrinter.print(PrintType.COMPACT, declaration.getType().getTypeSpecifier()).trim();

			for (var member : new ArrayList<>(declaration.getMembers())) {
				String name = member.getName().getName();
				String value = customVertexValue(name, type);

				if (value == null) {
					continue;
				}

				member.detachAndDelete();
				tree.parseAndInjectNode(parser, ASTInjectionPoint.BEFORE_DECLARATIONS, type + " " + name + ";");
				assignments.add(name + " = " + value + ";");
			}

			if (declaration.getMembers().isEmpty()) {
				declaration.getParent().detachAndDelete();
			}
		}

		var custom = parser.parseSeparateTranslationUnit(customVertex);
		tree.parseAndInjectNodes(parser, ASTInjectionPoint.BEFORE_FUNCTIONS,
			custom.getChildren().stream().map(node -> ASTPrinter.print(PrintType.COMPACT, node)));
		tree.prependMainFunctionBody(parser, "{ vec3 iris_cvPosition; vec3 iris_cvNormal; vec4 iris_cvColor; vec2 iris_cvUV0; "
			+ "ivec2 iris_cvOverlay; ivec2 iris_cvLight; " + CUSTOM_VERTEX_FUNCTION
			+ "(iris_cvPosition, iris_cvNormal, iris_cvColor, iris_cvUV0, iris_cvOverlay, iris_cvLight); "
			+ String.join(" ", assignments) + " }");

		result.put(PatchShaderType.VERTEX, ASTPrinter.print(PrintType.INDENTED, tree));
		customVertexCache.put(key, result.get(PatchShaderType.VERTEX));
		return result;
	}

	private static String customVertexValue(String name, String type) {
		return switch (name) {
			case "iris_Position" -> resize(type, "iris_cvPosition", 3, "1.0");
			case "iris_Normal" -> resize(type, "iris_cvNormal", 3, "0.0");
			case "iris_Color" -> resize(type, "iris_cvColor", 4, "1.0");
			case "iris_UV0" -> resize(type, "iris_cvUV0", 2, "0.0, 1.0");
			case "iris_UV1" -> resize(type, "iris_cvOverlay", 2, "0, 0");
			case "iris_UV2" -> resize(type, "iris_cvLight", 2, "0, 0");
			default -> null;
		};
	}

	/** Converts a value with {@code size} components to the type the pack declared the input with. */
	private static String resize(String type, String value, int size, String padding) {
		char last = type.charAt(type.length() - 1);
		int target = Character.isDigit(last) ? last - '0' : 1;

		if (target == size) {
			return type + "(" + value + ")";
		} else if (target < size) {
			return type + "(" + value + "." + "xyzw".substring(0, target) + ")";
		} else {
			String[] pad = padding.split(",\\s*");
			var parts = new StringBuilder(value);

			for (int i = 0; i < target - size; i++) {
				parts.append(", ").append(pad[Math.min(i, pad.length - 1)]);
			}

			return type + "(" + parts + ")";
		}
	}

	public static Map<PatchShaderType, String> patchDhUniforms(Map<PatchShaderType, String> sources, boolean shadow) {
		String model = shadow ? "shadowModelView" : "gbufferModelView";
		String projection = shadow ? "shadowProjection" : "dhProjection";
		var replacements = Map.of("iris_ModelViewMatrix", model, "iris_ModelViewMatrixInverse", model + "Inverse",
			"iris_ProjectionMatrix", projection, "iris_ProjectionMatrixInverse", projection + "Inverse",
			"iris_NormalMatrix", "transpose(mat3(" + model + "Inverse))",
			"clipDistance", shadow ? "0.0" : "dhNearPlane", "mircoOffset", "0.01", "alphaTestRef", "iris_currentAlphaTest");
		var result = new EnumMap<PatchShaderType, String>(PatchShaderType.class);
		var parser = new SingleASTTransformer<JobParameters>();
		parser.setRootSupplier(RootSupplier.PREFIX_UNORDERED_ED_EXACT);
		sources.forEach((stage, source) -> {
			if (source == null) {
				return;
			}
			var tree = parser.parseSeparateTranslationUnit(source);
			var root = tree.getRoot();
			for (var declaration : root.nodeIndex.getStream(TypeAndInitDeclaration.class).toList()) {
				if (!Glsl.hasStorage(declaration.getType().getTypeQualifier(), StorageType.UNIFORM)) {
					continue;
				}
				for (var member : new ArrayList<>(declaration.getMembers())) {
					String name = member.getName().getName();
					String expression = replacements.get(name);
					if (expression == null) {
						continue;
					}
					var references = root.identifierIndex.getStream(name).map(id -> id.getParent())
						.filter(ReferenceExpression.class::isInstance).map(ReferenceExpression.class::cast).toList();
					for (var reference : references) {
						if (!Glsl.isShadowed(reference, name)) {
							reference.replaceByAndDelete(parser.parseExpression(root, expression));
						}
					}
					member.detachAndDelete();
				}
				if (declaration.getMembers().isEmpty()) {
					declaration.getParent().detachAndDelete();
				}
			}
			for (String name : List.of(model, model + "Inverse", projection, projection + "Inverse")) {
				CommonTransformer.addIfNotExists(root, parser, tree, name, Type.F32MAT4X4, StorageType.UNIFORM);
			}
			if (!shadow) {
				CommonTransformer.addIfNotExists(root, parser, tree, "dhNearPlane", Type.FLOAT32, StorageType.UNIFORM);
			}
			CommonTransformer.addIfNotExists(root, parser, tree, "iris_currentAlphaTest", Type.FLOAT32, StorageType.UNIFORM);
			result.put(stage, ASTPrinter.print(PrintType.INDENTED, tree));
		});
		return result;
	}

	public static Map<PatchShaderType, String> patchMatrices(Map<PatchShaderType, String> sources, boolean intensity) {
		var result = new EnumMap<PatchShaderType, String>(PatchShaderType.class);
		var parser = new SingleASTTransformer<JobParameters>();
		sources.forEach((stage, source) -> {
			if (source == null) {
				return;
			}

			var key = new MatrixKey(source, intensity);
			var cached = matrixCache.get(key);

			if (cached != null) {
				result.put(stage, cached);
				return;
			}

			var tree = parser.parseSeparateTranslationUnit(source);
			var root = tree.getRoot();

			if (intensity) {
				root.process(DepthTransformer.textureReads(tree, root, Set.of("tex", "texture", "gtexture", "u_MainSampler", "Sampler0"),
					"iris_intensity_"), call -> {
					String name = call.getFunctionName().getName();

					if (name.startsWith("textureGather")) {
						if (call.getParameters().size() > (name.startsWith("textureGatherOffset") ? 3 : 2)) {
							call.getParameters().getLast().replaceByAndDelete(parser.parseExpression(root, "0"));
						}

						return;
					}

					var swizzle = (MemberAccessExpression) parser.parseExpression(root, "vec4(0.0).rrrr");
					call.replaceBy(swizzle);
					swizzle.getOperand().replaceByAndDelete(call);
				});
			}

			boolean sodium = root.identifierIndex.has("u_Globals");
			String model = sodium ? "u_ModelViewMatrix" : "iris_transforms.ModelViewMat";
			String projectionFunction = root.identifierIndex.has("iris_toMinusOneToOne") ? "iris_toMinusOneToOne" : "iris_undoRevZ";
			String projection = sodium ? "u_ProjectionMatrix" : "iris_ProjMat";
			var replacements = Map.of("iris_NormalMat", "transpose(inverse(mat3(" + model + ")))", "iris_ModelViewMatInverse",
				"inverse(" + model + ")", "iris_ProjMatInverse", "inverse(" + projectionFunction + "(" + projection + "))");

			for (var declaration : root.nodeIndex.getStream(TypeAndInitDeclaration.class).toList()) {
				if (!Glsl.hasStorage(declaration.getType().getTypeQualifier(), StorageType.UNIFORM)) {
					continue;
				}

				for (var member : new ArrayList<>(declaration.getMembers())) {
					String name = member.getName().getName();
					var expression = replacements.get(name);

					if (expression == null) {
						continue;
					}

					member.detachAndDelete();
					root.replaceReferenceExpressions(parser, name, expression);
				}

				if (declaration.getMembers().isEmpty()) {
					declaration.getParent().detachAndDelete();
				}
			}

			result.put(stage, ASTPrinter.print(PrintType.INDENTED, tree));
			matrixCache.put(key, result.get(stage));
		});

		return result;
	}

	public record MatrixKey(String source, boolean intensity) {
	}

	public record VertexInputKey(String source, Map<String, GpuFormat> formats) {
	}

	public record AttributeKey(String source, List<VertexFormat> formats) {
	}

	public record CustomVertexKey(String source, String customVertex) {
	}

}
