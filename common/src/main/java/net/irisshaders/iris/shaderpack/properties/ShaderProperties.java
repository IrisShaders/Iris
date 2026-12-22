package net.irisshaders.iris.shaderpack.properties;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import it.unimi.dsi.fastutil.ints.Int2ObjectArrayMap;
import it.unimi.dsi.fastutil.objects.Object2BooleanMap;
import it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.blending.AlphaTestFunction;
import net.irisshaders.iris.gl.blending.BlendMode;
import net.irisshaders.iris.gl.blending.BlendModeFunction;
import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.gl.blending.BufferBlendInformation;
import net.irisshaders.iris.gl.buffer.ShaderStorageInfo;
import net.irisshaders.iris.gl.framebuffer.ViewportData;
import net.irisshaders.iris.gl.texture.InternalTextureFormat;
import net.irisshaders.iris.gl.texture.PixelFormat;
import net.irisshaders.iris.gl.texture.PixelType;
import net.irisshaders.iris.gl.texture.TextureDefinition;
import net.irisshaders.iris.gl.texture.TextureScaleOverride;
import net.irisshaders.iris.gl.texture.TextureType;
import net.irisshaders.iris.helpers.OptionalBoolean;
import net.irisshaders.iris.helpers.StringPair;
import net.irisshaders.iris.helpers.Tri;
import net.irisshaders.iris.platform.IrisPlatformHelpers;
import net.irisshaders.iris.shaderpack.ImageInformation;
import net.irisshaders.iris.shaderpack.option.OrderBackedProperties;
import net.irisshaders.iris.shaderpack.option.ShaderPackOptions;
import net.irisshaders.iris.shaderpack.preprocessor.PropertiesPreprocessor;
import net.irisshaders.iris.shaderpack.texture.TextureStage;
import net.irisshaders.iris.uniforms.custom.CustomUniforms;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * The parsed representation of the shaders.properties file. This class is not meant to be stored permanently, rather
 * it merely exists as an intermediate step until we build up PackDirectives and ProgramDirectives objects from the
 * values in here & the values parsed from shader source code.
 */
public class ShaderProperties {
	final CustomUniforms.Builder customUniforms = new CustomUniforms.Builder();
	private final Map<String, List<String>> profiles = new LinkedHashMap<>();
	private final Map<String, List<String>> subScreenOptions = new HashMap<>();
	private final Object2IntMap<String> subScreenColumnCount = new Object2IntOpenHashMap<>();
	// TODO: private Map<String, String> optifineVersionRequirements;
	// TODO: Parse custom uniforms / variables
	private final Object2ObjectMap<String, AlphaTest> alphaTestOverrides = new Object2ObjectOpenHashMap<>();
	private final Object2ObjectMap<String, ViewportData> viewportScaleOverrides = new Object2ObjectOpenHashMap<>();
	private final Object2ObjectMap<String, TextureScaleOverride> textureScaleOverrides = new Object2ObjectOpenHashMap<>();
	private final Object2ObjectMap<String, BlendModeOverride> blendModeOverrides = new Object2ObjectOpenHashMap<>();
	private final Object2ObjectMap<String, IndirectPointer> indirectPointers = new Object2ObjectOpenHashMap<>();
	private final Object2ObjectMap<String, ArrayList<BufferBlendInformation>> bufferBlendOverrides = new Object2ObjectOpenHashMap<>();
	private final EnumMap<TextureStage, Object2ObjectMap<String, TextureDefinition>> customTextures = new EnumMap<>(TextureStage.class);
	private final Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> customTexturePatching = new Object2ObjectOpenHashMap<>();
	private final Object2ObjectMap<String, TextureDefinition> irisCustomTextures = new Object2ObjectOpenHashMap<>();
	private final List<ImageInformation> irisCustomImages = new ArrayList<>();
	private final Int2ObjectArrayMap<ShaderStorageInfo> bufferObjects = new Int2ObjectArrayMap<>();
	private final Object2ObjectMap<String, Object2BooleanMap<String>> explicitFlips = new Object2ObjectOpenHashMap<>();
	private final Object2ObjectMap<String, String> conditionallyEnabledPrograms = new Object2ObjectOpenHashMap<>();
	private int customTexAmount;
	private CloudSetting cloudSetting = CloudSetting.DEFAULT;
	private CloudSetting dhCloudSetting = CloudSetting.DEFAULT;
	private OptionalBoolean weather = OptionalBoolean.DEFAULT;
	private OptionalBoolean weatherParticles = OptionalBoolean.DEFAULT;
	private OptionalBoolean oldHandLight = OptionalBoolean.DEFAULT;
	private OptionalBoolean dynamicHandLight = OptionalBoolean.DEFAULT;
	private OptionalBoolean supportsColorCorrection = OptionalBoolean.DEFAULT;
	private OptionalBoolean oldLighting = OptionalBoolean.DEFAULT;
	private OptionalBoolean shadowTerrain = OptionalBoolean.DEFAULT;
	private OptionalBoolean shadowTranslucent = OptionalBoolean.DEFAULT;
	private OptionalBoolean shadowEntities = OptionalBoolean.DEFAULT;
	private OptionalBoolean shadowPlayer = OptionalBoolean.DEFAULT;
	private OptionalBoolean shadowBlockEntities = OptionalBoolean.DEFAULT;
	private OptionalBoolean shadowLightBlockEntities = OptionalBoolean.DEFAULT;
	private OptionalBoolean underwaterOverlay = OptionalBoolean.DEFAULT;
	private OptionalBoolean sun = OptionalBoolean.DEFAULT;
	private OptionalBoolean moon = OptionalBoolean.DEFAULT;
	private OptionalBoolean stars = OptionalBoolean.DEFAULT;
	private OptionalBoolean sky = OptionalBoolean.DEFAULT;
	private OptionalBoolean vignette = OptionalBoolean.DEFAULT;
	private OptionalBoolean backFaceSolid = OptionalBoolean.DEFAULT;
	private OptionalBoolean backFaceCutout = OptionalBoolean.DEFAULT;
	private OptionalBoolean backFaceCutoutMipped = OptionalBoolean.DEFAULT;
	private OptionalBoolean backFaceTranslucent = OptionalBoolean.DEFAULT;
	private OptionalBoolean rainDepth = OptionalBoolean.DEFAULT;
	private OptionalBoolean concurrentCompute = OptionalBoolean.DEFAULT;
	private OptionalBoolean beaconBeamDepth = OptionalBoolean.DEFAULT;
	private OptionalBoolean separateAo = OptionalBoolean.DEFAULT;
	private OptionalBoolean breaksAnisotropy = OptionalBoolean.DEFAULT;
	private OptionalBoolean voxelizeLightBlocks = OptionalBoolean.DEFAULT;
	private OptionalBoolean separateEntityDraws = OptionalBoolean.DEFAULT;
	private OptionalBoolean skipAllRendering = OptionalBoolean.DEFAULT;
	private OptionalBoolean frustumCulling = OptionalBoolean.DEFAULT;
	private OptionalBoolean supportsEndFlash = OptionalBoolean.DEFAULT;
	private OptionalBoolean occlusionCulling = OptionalBoolean.DEFAULT;
	private ShadowCullState shadowCulling = ShadowCullState.DEFAULT;
	private final ShadowCascadeSettings.Builder shadowCascades = new ShadowCascadeSettings.Builder();
	private OptionalBoolean shadowEnabled = OptionalBoolean.DEFAULT;
	private OptionalBoolean dhShadowEnabled = OptionalBoolean.DEFAULT;
	private ParticleRenderingSettings particleRenderingSettings = ParticleRenderingSettings.UNSET;
	private OptionalBoolean prepareBeforeShadow = OptionalBoolean.DEFAULT;
	private List<String> sliderOptions = new ArrayList<>();
	private List<String> mainScreenOptions = null;
	private Integer mainScreenColumnCount = null;
	private int fallbackTex = 0;
	private String noiseTexturePath = null;
	private List<String> requiredFeatureFlags = new ArrayList<>();
	private List<String> optionalFeatureFlags = new ArrayList<>();

	private ShaderProperties() {
		// empty
	}

	// TODO: Is there a better solution than having ShaderPack pass a root path to ShaderProperties to be able to read textures?
	public ShaderProperties(String contents, ShaderPackOptions shaderPackOptions, Iterable<StringPair> environmentDefines) {
		String preprocessedContents = PropertiesPreprocessor.preprocessSource(contents, shaderPackOptions, environmentDefines);

		if (Iris.getIrisConfig().areDebugOptionsEnabled()) {
			try {
				Files.writeString(IrisPlatformHelpers.getInstance().getGameDir().resolve("preprocessed.properties"), preprocessedContents);
				Files.writeString(IrisPlatformHelpers.getInstance().getGameDir().resolve("original.properties"), contents);
			} catch (IOException e) {
				throw new RuntimeException(e);
			}
		}

		// Only custom uniforms evaluated at runtime to read realtime settings
		String customUniformContents = PropertiesPreprocessor.preprocessSource(contents, shaderPackOptions, environmentDefines, shaderPackOptions.getRealtimeSettings());
		Properties preprocessed = new OrderBackedProperties();
		Properties original = new OrderBackedProperties();
		Properties customUniformProperties = new OrderBackedProperties();
		try {
			preprocessed.load(new StringReader(preprocessedContents));
			original.load(new StringReader(contents));
			customUniformProperties.load(new StringReader(customUniformContents));
		} catch (IOException e) {
			Iris.logger.error("Error loading shaders.properties!", e);
		}

		preprocessed.forEach((keyObject, valueObject) -> {
			String key = (String) keyObject;
			String value = (String) valueObject;

			if ("texture.noise".equals(key)) {
				noiseTexturePath = value;
				return;
			}

			if ("clouds".equals(key)) {
				switch (value) {
					case "off" -> cloudSetting = CloudSetting.OFF;
					case "fast" -> cloudSetting = CloudSetting.FAST;
					case "fancy" -> cloudSetting = CloudSetting.FANCY;
					case null, default -> Iris.logger.error("Unrecognized clouds setting: " + value);
				}
			}

			if ("dhClouds".equals(key)) {
				if ("off".equals(value)) {
					dhCloudSetting = CloudSetting.OFF;
				} else if ("on".equals(value) || "fancy".equals(value)) {
					dhCloudSetting = CloudSetting.FANCY;
				} else {
					Iris.logger.error("Unrecognized DH clouds setting (need off, on): " + value);
				}
			}

			if ("shadow.culling".equals(key)) {
				switch (value) {
					case "false" -> shadowCulling = ShadowCullState.DISTANCE;
					case "true" -> shadowCulling = ShadowCullState.ADVANCED;
					case "reversed", "safe_zone" -> shadowCulling = ShadowCullState.SAFE_ZONE;
					case null, default -> Iris.logger.error("Unrecognized shadow culling setting: " + value);
				}
			}

			handleIntDirective(key, value, "shadow.cascades", shadowCascades::count);
			handleFloatDirective(key, value, "shadow.cascadeCasterDistance", shadowCascades::casterDistance);

			if (key.startsWith("shadow.cascadeSplit.")) {
				try {
					shadowCascades.split(Integer.parseInt(key.substring("shadow.cascadeSplit.".length())), Float.parseFloat(value));
				} catch (NumberFormatException e) {
					Iris.logger.error("Unrecognized shadow cascade split: " + key + " = " + value);
				}
			}

			handleBooleanDirective(key, value, "oldHandLight", bool -> oldHandLight = bool);
			handleBooleanDirective(key, value, "dynamicHandLight", bool -> dynamicHandLight = bool);
			handleBooleanDirective(key, value, "oldLighting", bool -> oldLighting = bool);
			handleBooleanDirective(key, value, "shadowTerrain", bool -> shadowTerrain = bool);
			handleBooleanDirective(key, value, "shadowTranslucent", bool -> shadowTranslucent = bool);
			handleBooleanDirective(key, value, "shadowEntities", bool -> shadowEntities = bool);
			handleBooleanDirective(key, value, "shadowPlayer", bool -> shadowPlayer = bool);
			handleBooleanDirective(key, value, "shadowBlockEntities", bool -> shadowBlockEntities = bool);
			handleBooleanDirective(key, value, "shadowLightBlockEntities", bool -> shadowLightBlockEntities = bool);
			handleBooleanDirective(key, value, "underwaterOverlay", bool -> underwaterOverlay = bool);
			handleBooleanDirective(key, value, "sun", bool -> sun = bool);
			handleBooleanDirective(key, value, "moon", bool -> moon = bool);
			handleBooleanDirective(key, value, "stars", bool -> stars = bool);
			handleBooleanDirective(key, value, "sky", bool -> sky = bool);
			handleBooleanDirective(key, value, "vignette", bool -> vignette = bool);
			handleBooleanDirective(key, value, "backFace.solid", bool -> backFaceSolid = bool);
			handleBooleanDirective(key, value, "backFace.cutout", bool -> backFaceCutout = bool);
			handleBooleanDirective(key, value, "backFace.cutoutMipped", bool -> backFaceCutoutMipped = bool);
			handleBooleanDirective(key, value, "backFace.translucent", bool -> backFaceTranslucent = bool);
			handleBooleanDirective(key, value, "rain.depth", bool -> rainDepth = bool);
			handleBooleanDirective(key, value, "allowConcurrentCompute", bool -> concurrentCompute = bool);
			handleBooleanDirective(key, value, "beacon.beam.depth", bool -> beaconBeamDepth = bool);
			handleBooleanDirective(key, value, "separateAo", bool -> separateAo = bool);
			handleBooleanDirective(key, value, "breaksAnisotropy", bool -> breaksAnisotropy = bool);
			handleBooleanDirective(key, value, "voxelizeLightBlocks", bool -> voxelizeLightBlocks = bool);
			handleBooleanDirective(key, value, "separateEntityDraws", bool -> {
				separateEntityDraws = bool;
				particleRenderingSettings = ParticleRenderingSettings.MIXED;
			});
			handleBooleanDirective(key, value, "frustum.culling", bool -> frustumCulling = bool);
			handleBooleanDirective(key, value, "endFlashShadows", bool -> supportsEndFlash = bool);
			handleBooleanDirective(key, value, "occlusion.culling", bool -> occlusionCulling = bool);
			handleBooleanDirective(key, value, "shadow.enabled", bool -> shadowEnabled = bool);
			handleBooleanDirective(key, value, "skipAllRendering", bool -> skipAllRendering = bool);
			handleBooleanDirective(key, value, "dhShadow.enabled", bool -> dhShadowEnabled = bool);
			handleBooleanDirective(key, value, "particles.before.deferred", bool -> {
				if (bool.orElse(false) && particleRenderingSettings == ParticleRenderingSettings.UNSET) {
					particleRenderingSettings = ParticleRenderingSettings.BEFORE;
				}
			});
			handleBooleanDirective(key, value, "prepareBeforeShadow", bool -> prepareBeforeShadow = bool);
			handleBooleanDirective(key, value, "supportsColorCorrection", bool -> supportsColorCorrection = bool);
			handleIntDirective(key, value, "fallbackTex", bool -> fallbackTex = bool);

			if (key.startsWith("particles.ordering")) {
				particleRenderingSettings = ParticleRenderingSettings.fromString(value.trim().toUpperCase(Locale.US));
			}

			// TODO: Min optifine versions, shader options layout / appearance / profiles
			// TODO: Custom uniforms

			handlePassDirective("scale.", key, value, pass -> {
				float scale;
				float offsetX = 0.0f;
				float offsetY = 0.0f;
				String[] parts = value.split(" ");

				try {
					scale = Float.parseFloat(parts[0]);

					if (parts.length > 1) {
						offsetX = Float.parseFloat(parts[1]);
						offsetY = Float.parseFloat(parts[2]);
					}
				} catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
					Iris.logger.error("Unable to parse scale directive for " + pass + ": " + value, e);
					return;
				}

				viewportScaleOverrides.put(pass, new ViewportData(scale, offsetX, offsetY));
			});

			if ("weather".equals(key)) {
				String[] parts = value.split(" ");

				weather = parts[0].equals("true") ? OptionalBoolean.TRUE : OptionalBoolean.FALSE;

				if (parts.length > 1) {
					weatherParticles = parts[1].equals("true") ? OptionalBoolean.TRUE : OptionalBoolean.FALSE;
				}
			}

			handlePassDirective("size.buffer.", key, value, pass -> {
				String[] parts = value.split(" ");

				if (parts.length != 2) {
					Iris.logger.error("Unable to parse size.buffer directive for " + pass + ": " + value);
					return;
				}

				textureScaleOverrides.put(pass, new TextureScaleOverride(parts[0], parts[1]));
			});

			handlePassDirective("alphaTest.", key, value, pass -> {
				if ("off".equals(value) || "false".equals(value)) {
					alphaTestOverrides.put(pass, AlphaTest.ALWAYS);
					return;
				}

				String[] parts = value.split(" ");

				if (parts.length > 2) {
					Iris.logger.warn("Weird alpha test directive for " + pass + " contains more parts than we expected: " + value);
				} else if (parts.length < 2) {
					Iris.logger.error("Invalid alpha test directive for " + pass + ": " + value);
					return;
				}

				Optional<AlphaTestFunction> function = AlphaTestFunction.fromString(parts[0]);

				if (function.isEmpty()) {
					Iris.logger.error(
						"Unable to parse alpha test directive for " + pass + ", unknown alpha test function " + parts[0] + ": " + value);
					return;
				}

				float reference;

				try {
					reference = Float.parseFloat(parts[1]);
				} catch (NumberFormatException e) {
					Iris.logger.error("Unable to parse alpha test directive for " + pass + ": " + value, e);
					return;
				}

				alphaTestOverrides.put(pass, new AlphaTest(function.get(), reference));
			});

			handlePassDirective("blend.", key, value, pass -> {
				if (pass.contains(".")) {

					if (!IrisRenderSystem.supportsBufferBlending()) {
						throw new RuntimeException(
							"Buffer blending is not supported on this platform, however it was attempted to be used!");
					}

					String[] parts = pass.split("\\.");
					int index = PackRenderTargetDirectives.LEGACY_RENDER_TARGETS.indexOf(parts[1]);

					if (index == -1 && parts[1].startsWith("colortex")) {
						String id = parts[1].substring("colortex".length());

						try {
							index = Integer.parseInt(id);
						} catch (NumberFormatException e) {
							throw new RuntimeException("Failed to parse buffer blend!", e);
						}
					}

					if (index == -1) {
						throw new RuntimeException("Failed to parse buffer blend! index = " + index);
					}

					if ("off".equals(value)) {
						bufferBlendOverrides.computeIfAbsent(parts[0], list -> new ArrayList<>())
							.add(new BufferBlendInformation(index, null));
						return;
					}

					String[] modeArray = value.split(" ");
					int[] modes = new int[modeArray.length];

					int i = 0;
					for (String modeName : modeArray) {
						modes[i] = BlendModeFunction.fromString(modeName).get().getGlId();
						i++;
					}

					bufferBlendOverrides.computeIfAbsent(parts[0], list -> new ArrayList<>())
						.add(new BufferBlendInformation(index, new BlendMode(modes[0], modes[1], modes[2], modes[3])));

					return;
				}

				if ("off".equals(value)) {
					blendModeOverrides.put(pass, BlendModeOverride.OFF);
					return;
				}

				String[] modeArray = value.split(" ");
				int[] modes = new int[modeArray.length];

				int i = 0;
				for (String modeName : modeArray) {
					modes[i] = BlendModeFunction.fromString(modeName).get().getGlId();
					i++;
				}

				blendModeOverrides.put(pass, new BlendModeOverride(new BlendMode(modes[0], modes[1], modes[2], modes[3])));
			});

			handlePassDirective("indirect.", key, value, pass -> {
				try {
					String[] locations = value.split(" ");

					indirectPointers.put(pass, new IndirectPointer(Integer.parseInt(locations[0]), Long.parseLong(locations[1])));
				} catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
					Iris.logger.fatal("Failed to parse indirect command for " + pass + "! " + value);
				}
			});

			handleProgramEnabledDirective("program.", key, value, program -> conditionallyEnabledPrograms.put(program, value));

			handlePassDirective("bufferObject.", key, value, index -> {
				int trueIndex;
				long trueSize;
				boolean isRelative;
				float scaleX;
				float scaleY;
				String[] parts = value.split(" ");
				if (parts.length <= 2) {
					try {
						trueIndex = Integer.parseInt(index);
						trueSize = Long.parseLong(parts[0]);
					} catch (NumberFormatException e) {
						Iris.logger.error("Number format exception parsing SSBO index/size!", e);
						return;
					}

					String name = null;

					if (parts.length > 1) {
						name = parts[1];
					}

					if (trueIndex > 12) {
						Iris.logger.fatal("SSBO's cannot use buffer numbers higher than 12, they're reserved!");
						return;
					}

					if (trueSize < 1) {
						// Assume the shader dev intended to disable the buffer
						return;
					}

					bufferObjects.put(trueIndex, new ShaderStorageInfo(trueSize, false, 0, 0, name));
				} else {
					// Assume it's a long one
					try {
						trueIndex = Integer.parseInt(index);
						trueSize = Long.parseLong(parts[0]);
						isRelative = Boolean.parseBoolean(parts[1]);
						scaleX = Float.parseFloat(parts[2]);
						scaleY = Float.parseFloat(parts[3]);
					} catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
						Iris.logger.error("Number format exception parsing SSBO index/size, or not correct format!", e);
						return;
					}

					if (trueIndex > 12) {
						Iris.logger.fatal("SSBO's cannot use buffer numbers higher than 12, they're reserved!");
						return;
					}

					if (trueSize < 1) {
						// Assume the shader dev intended to disable the buffer
						return;
					}

					bufferObjects.put(trueIndex, new ShaderStorageInfo(trueSize, isRelative, scaleX, scaleY, null));
				}
			});

			handleTwoArgDirective("texture.", key, value, (stageName, samplerName) -> {
				String[] parts = value.split(" ");
				// TODO: Is there a better way to achieve this?
				samplerName = samplerName.split("\\.")[0];

				Optional<TextureStage> optionalTextureStage = TextureStage.parse(stageName);

				if (optionalTextureStage.isEmpty()) {
					Iris.logger.warn("Unknown texture stage " + "\"" + stageName + "\"," + " ignoring custom texture directive for " + key);
					return;
				}

				TextureStage stage = optionalTextureStage.get();

				if (parts.length > 1) {
					String newSamplerName = "customtex" + customTexAmount;
					customTexAmount++;
					TextureType type = null;
					// Raw texture handling
					if (parts.length == 6) {
						// 1D texture handling
						type = TextureType.TEXTURE_1D;
						irisCustomTextures.put(newSamplerName,
							new TextureDefinition.RawDefinition(parts[0], TextureType.valueOf(parts[1].toUpperCase(Locale.ROOT)),
								InternalTextureFormat.fromString(parts[2]).orElseThrow(IllegalArgumentException::new),
								Integer.parseInt(parts[3]), 0, 0,
								PixelFormat.fromString(parts[4]).orElseThrow(IllegalArgumentException::new),
								PixelType.fromString(parts[5]).orElseThrow(IllegalArgumentException::new)));
					} else if (parts.length == 7) {
						// 2D texture handling
						type = TextureType.valueOf(parts[1].toUpperCase(Locale.ROOT));
						irisCustomTextures.put(newSamplerName,
							new TextureDefinition.RawDefinition(parts[0], TextureType.valueOf(parts[1].toUpperCase(Locale.ROOT)),
								InternalTextureFormat.fromString(parts[2]).orElseThrow(IllegalArgumentException::new),
								Integer.parseInt(parts[3]), Integer.parseInt(parts[4]), 0,
								PixelFormat.fromString(parts[5]).orElseThrow(IllegalArgumentException::new),
								PixelType.fromString(parts[6]).orElseThrow(IllegalArgumentException::new)));
					} else if (parts.length == 8) {
						// 3D texture handling
						type = TextureType.TEXTURE_3D;
						irisCustomTextures.put(newSamplerName,
							new TextureDefinition.RawDefinition(parts[0], TextureType.valueOf(parts[1].toUpperCase(Locale.ROOT)),
								InternalTextureFormat.fromString(parts[2]).orElseThrow(IllegalArgumentException::new),
								Integer.parseInt(parts[3]), Integer.parseInt(parts[4]), Integer.parseInt(parts[5]),
								PixelFormat.fromString(parts[6]).orElseThrow(IllegalArgumentException::new),
								PixelType.fromString(parts[7]).orElseThrow(IllegalArgumentException::new)));
					} else {
						Iris.logger.warn("Unknown texture directive for " + key + ": " + value);
					}

					customTexturePatching.put(new Tri<>(samplerName, type, stage), newSamplerName);

					return;
				}

				customTextures.computeIfAbsent(stage, _stage -> new Object2ObjectOpenHashMap<>())
					.put(samplerName, new TextureDefinition.PNGDefinition(value));
			});

			handlePassDirective("customTexture.", key, value, (samplerName) -> {
				String[] parts = value.split(" ");

				// TODO: Support raw textures
				if (parts.length > 1) {
					// Raw texture handling
					if (parts.length == 6) {
						// 1D texture handling
						irisCustomTextures.put(samplerName,
							new TextureDefinition.RawDefinition(parts[0], TextureType.valueOf(parts[1].toUpperCase(Locale.ROOT)),
								InternalTextureFormat.fromString(parts[2]).orElseThrow(IllegalArgumentException::new),
								Integer.parseInt(parts[3]), 0, 0,
								PixelFormat.fromString(parts[4]).orElseThrow(IllegalArgumentException::new),
								PixelType.fromString(parts[5]).orElseThrow(IllegalArgumentException::new)));
					} else if (parts.length == 7) {
						// 2D texture handling
						irisCustomTextures.put(samplerName,
							new TextureDefinition.RawDefinition(parts[0], TextureType.valueOf(parts[1].toUpperCase(Locale.ROOT)),
								InternalTextureFormat.fromString(parts[2]).orElseThrow(IllegalArgumentException::new),
								Integer.parseInt(parts[3]), Integer.parseInt(parts[4]), 0,
								PixelFormat.fromString(parts[5]).orElseThrow(IllegalArgumentException::new),
								PixelType.fromString(parts[6]).orElseThrow(IllegalArgumentException::new)));
					} else if (parts.length == 8) {
						// 3D texture handling
						irisCustomTextures.put(samplerName,
							new TextureDefinition.RawDefinition(parts[0], TextureType.valueOf(parts[1].toUpperCase(Locale.ROOT)),
								InternalTextureFormat.fromString(parts[2]).orElseThrow(IllegalArgumentException::new),
								Integer.parseInt(parts[3]), Integer.parseInt(parts[4]), Integer.parseInt(parts[5]),
								PixelFormat.fromString(parts[6]).orElseThrow(IllegalArgumentException::new),
								PixelType.fromString(parts[7]).orElseThrow(IllegalArgumentException::new)));
					} else {
						Iris.logger.warn("Unknown texture directive for " + key + ": " + value);
					}

					return;
				}

				irisCustomTextures.put(samplerName, new TextureDefinition.PNGDefinition(value));
			});

			handlePassDirective("image.", key, value, (imageName) -> {
				String[] parts = value.split(" ");
				String key2 = key.substring(6);

				if (irisCustomImages.size() >= 16) {
					throw new IllegalArgumentException(
						"Shader pack exceeds Iris's limit of 16 custom images in shaders.properties: cannot declare '" + key2 + "' as custom image " + (irisCustomImages.size() + 1) + ". Reduce the number of image declarations or disable shader options that add custom images.");
				}

				ImageInformation image;

				String samplerName = parts[0];
				if (samplerName.equals("none")) {
					samplerName = null;
				}
				PixelFormat format = PixelFormat.fromString(parts[1]).orElse(null);
				InternalTextureFormat internalFormat = InternalTextureFormat.fromString(parts[2]).orElse(null);
				PixelType pixelType = PixelType.fromString(parts[3]).orElse(null);

				if (format == null || internalFormat == null || pixelType == null) {
					Iris.logger.error(
						"Image " + key2 + " is invalid! Format: " + format + " Internal format: " + internalFormat + " Pixel type: " + pixelType);
				}

				boolean clear = Boolean.parseBoolean(parts[4]);

				boolean relative = Boolean.parseBoolean(parts[5]);

				if (relative) { // Is relative?
					float relativeWidth = Float.parseFloat(parts[6]);
					float relativeHeight = Float.parseFloat(parts[7]);
					image = new ImageInformation(key2, samplerName, TextureType.TEXTURE_2D, format, internalFormat, pixelType, 0, 0, 0,
						clear, true, relativeWidth, relativeHeight);
				} else {
					TextureType type;
					int width;
					int height;
					int depth;
					if (parts.length == 7) {
						type = TextureType.TEXTURE_1D;
						width = Integer.parseInt(parts[6]);
						height = 0;
						depth = 0;
					} else if (parts.length == 8) {
						type = TextureType.TEXTURE_2D;
						width = Integer.parseInt(parts[6]);
						height = Integer.parseInt(parts[7]);
						depth = 0;
					} else if (parts.length == 9) {
						type = TextureType.TEXTURE_3D;
						width = Integer.parseInt(parts[6]);
						height = Integer.parseInt(parts[7]);
						depth = Integer.parseInt(parts[8]);
					} else {
						Iris.logger.error("Unknown image type! " + key2 + " = " + value);
						return;
					}
					image = new ImageInformation(key2, samplerName, type, format, internalFormat, pixelType, width, height, depth, clear,
						false, 0, 0);
				}

				irisCustomImages.add(image);
			});

			handleTwoArgDirective("flip.", key, value, (pass, buffer) -> handleBooleanValue(key, value,
				shouldFlip -> explicitFlips.computeIfAbsent(pass, _pass -> new Object2BooleanOpenHashMap<>()).put(buffer, shouldFlip)));

			// TODO: Buffer size directives
			// TODO: Conditional program enabling directives
		});

		// We need to use a non-preprocessed property file here since we don't want any weird preprocessor changes to be applied to the
		// screen/value layout.
		original.forEach((keyObject, valueObject) -> {
			String key = (String) keyObject;
			String value = (String) valueObject;

			handleWhitespacedListDirective(key, value, "iris.features.required", options -> requiredFeatureFlags = options);
			handleWhitespacedListDirective(key, value, "iris.features.optional", options -> optionalFeatureFlags = options);

			// Defining "sliders" multiple times in the properties file will only result in
			// the last definition being used, should be tested if behavior matches OptiFine
			handleWhitespacedListDirective(key, value, "sliders", sliders -> sliderOptions = sliders);
			handlePrefixedWhitespacedListDirective("profile.", key, value, profiles::put);

			if (handleIntDirective(key, value, "screen.columns", columns -> mainScreenColumnCount = columns)) {
				return;
			}

			if (handleAffixedIntDirective("screen.", ".columns", key, value, subScreenColumnCount::put)) {
				return;
			}

			handleWhitespacedListDirective(key, value, "screen", options -> mainScreenOptions = options);
			handlePrefixedWhitespacedListDirective("screen.", key, value, subScreenOptions::put);
		});

		customUniformProperties.forEach((keyObject, valueObject) -> {
			String key = (String) keyObject;
			String value = (String) valueObject;

			handlePassDirective("variable.", key, value, pass -> {
				String[] parts = pass.split("\\.");
				if (parts.length != 2) {
					Iris.logger.warn("Custom variables should take the form of `variable.<type>.<name> = <expression>. Ignoring " + key);
					return;
				}

				customUniforms.addVariable(parts[0], parts[1], value, false);
			});

			handlePassDirective("uniform.", key, value, pass -> {
				String[] parts = pass.split("\\.");
				if (parts.length != 2) {
					Iris.logger.warn("Custom uniforms should take the form of `uniform.<type>.<name> = <expression>. Ignoring " + key);
					return;
				}

				customUniforms.addVariable(parts[0], parts[1], value, true);
			});
		});
	}

	private static void handleBooleanValue(String key, String value, BooleanConsumer handler) {
		if ("true".equals(value) || "1".equals(value)) {
			handler.accept(true);
		} else if ("false".equals(value) || "0".equals(value)) {
			handler.accept(false);
		} else {
			Iris.logger.warn(
				"Unexpected value for boolean key " + key + " in shaders.properties: got " + value + ", but expected either true or " + "false");
		}
	}

	private static void handleBooleanDirective(String key, String value, String expectedKey, Consumer<OptionalBoolean> handler) {
		if (!expectedKey.equals(key)) {
			return;
		}

		if ("true".equals(value) || "1".equals(value)) {
			handler.accept(OptionalBoolean.TRUE);
		} else if ("false".equals(value) || "0".equals(value)) {
			handler.accept(OptionalBoolean.FALSE);
		} else {
			Iris.logger.warn(
				"Unexpected value for boolean key " + key + " in shaders.properties: got " + value + ", but expected either true or " + "false");
		}
	}

	private static boolean handleIntDirective(String key, String value, String expectedKey, Consumer<Integer> handler) {
		if (!expectedKey.equals(key)) {
			return false;
		}

		try {
			int result = Integer.parseInt(value);

			handler.accept(result);
		} catch (NumberFormatException nex) {
			Iris.logger.warn(
				"Unexpected value for integer key " + key + " in shaders.properties: got " + value + ", but expected an integer");
		}

		return true;
	}

	private static boolean handleFloatDirective(String key, String value, String expectedKey, Consumer<Float> handler) {
		if (!expectedKey.equals(key)) {
			return false;
		}

		try {
			handler.accept(Float.parseFloat(value));
		} catch (NumberFormatException nex) {
			Iris.logger.warn(
				"Unexpected value for float key " + key + " in shaders.properties: got " + value + ", but expected a number");
		}

		return true;
	}

	private static boolean handleAffixedIntDirective(String prefix, String suffix, String key, String value,
		BiConsumer<String, Integer> handler) {
		if (key.startsWith(prefix) && key.endsWith(suffix)) {
			int substrBegin = prefix.length();
			int substrEnd = key.length() - suffix.length();

			if (substrEnd <= substrBegin) {
				return false;
			}

			String affixStrippedKey = key.substring(substrBegin, substrEnd);

			try {
				int result = Integer.parseInt(value);

				handler.accept(affixStrippedKey, result);
			} catch (NumberFormatException nex) {
				Iris.logger.warn(
					"Unexpected value for integer key " + key + " in shaders.properties: got " + value + ", but expected an integer");
			}

			return true;
		}

		return false;
	}

	private static void handlePassDirective(String prefix, String key, String value, Consumer<String> handler) {
		if (key.startsWith(prefix)) {
			String pass = key.substring(prefix.length());

			handler.accept(pass);
		}
	}

	private static void handleProgramEnabledDirective(String prefix, String key, String value, Consumer<String> handler) {
		if (key.startsWith(prefix)) {
			String program = key.substring(prefix.length(), key.indexOf(".", prefix.length()));

			handler.accept(program);
		}
	}

	private static void handleWhitespacedListDirective(String key, String value, String expectedKey, Consumer<List<String>> handler) {
		if (!expectedKey.equals(key)) {
			return;
		}

		String[] elements = value.split(" +");

		handler.accept(Arrays.asList(elements));
	}

	private static void handlePrefixedWhitespacedListDirective(String prefix, String key, String value,
		BiConsumer<String, List<String>> handler) {
		if (key.startsWith(prefix)) {
			String prefixStrippedKey = key.substring(prefix.length());
			String[] elements = value.split(" +");

			handler.accept(prefixStrippedKey, Arrays.asList(elements));
		}
	}

	private static void handleTwoArgDirective(String prefix, String key, String value, BiConsumer<String, String> handler) {
		if (key.startsWith(prefix)) {
			int endOfPassIndex = key.indexOf(".", prefix.length());
			String stage = key.substring(prefix.length(), endOfPassIndex);
			String sampler = key.substring(endOfPassIndex + 1);

			handler.accept(stage, sampler);
		}
	}

	public static ShaderProperties empty() {
		return new ShaderProperties();
	}

	public OptionalBoolean getDhShadowEnabled() {
		return dhShadowEnabled;
	}

	public CloudSetting getCloudSetting() {
		return cloudSetting;
	}

	public CloudSetting getDHCloudSetting() {
		return dhCloudSetting;
	}

	public OptionalBoolean getOldHandLight() {
		return oldHandLight;
	}

	public OptionalBoolean getDynamicHandLight() {
		return dynamicHandLight;
	}

	public OptionalBoolean getOldLighting() {
		return oldLighting;
	}

	public OptionalBoolean getShadowTerrain() {
		return shadowTerrain;
	}

	public OptionalBoolean getShadowTranslucent() {
		return shadowTranslucent;
	}

	public OptionalBoolean getShadowEntities() {
		return shadowEntities;
	}

	public OptionalBoolean getShadowPlayer() {
		return shadowPlayer;
	}

	public OptionalBoolean getShadowBlockEntities() {
		return shadowBlockEntities;
	}

	public OptionalBoolean getShadowLightBlockEntities() {
		return shadowLightBlockEntities;
	}

	public OptionalBoolean getUnderwaterOverlay() {
		return underwaterOverlay;
	}

	public OptionalBoolean getSun() {
		return sun;
	}

	public OptionalBoolean getWeather() {
		return weather;
	}

	public OptionalBoolean getWeatherParticles() {
		return weatherParticles;
	}

	public OptionalBoolean getMoon() {
		return moon;
	}

	public OptionalBoolean getStars() {
		return stars;
	}

	public OptionalBoolean getSky() {
		return sky;
	}

	public OptionalBoolean getVignette() {
		return vignette;
	}

	public OptionalBoolean getBackFaceSolid() {
		return backFaceSolid;
	}

	public OptionalBoolean getBackFaceCutout() {
		return backFaceCutout;
	}

	public OptionalBoolean getBackFaceCutoutMipped() {
		return backFaceCutoutMipped;
	}

	public OptionalBoolean getBackFaceTranslucent() {
		return backFaceTranslucent;
	}

	public OptionalBoolean getRainDepth() {
		return rainDepth;
	}

	public OptionalBoolean getBeaconBeamDepth() {
		return beaconBeamDepth;
	}

	public OptionalBoolean getSeparateAo() {
		return separateAo;
	}

	public OptionalBoolean breaksAnisotropy() {
		return breaksAnisotropy;
	}

	public OptionalBoolean getVoxelizeLightBlocks() {
		return voxelizeLightBlocks;
	}

	public OptionalBoolean getSeparateEntityDraws() {
		return separateEntityDraws;
	}

	public OptionalBoolean skipAllRendering() {
		return skipAllRendering;
	}

	public OptionalBoolean getFrustumCulling() {
		return frustumCulling;
	}

	public OptionalBoolean supportsEndFlash() {
		return supportsEndFlash;
	}

	public OptionalBoolean getOcclusionCulling() {
		return occlusionCulling;
	}

	public ShadowCullState getShadowCulling() {
		return shadowCulling;
	}

	public ShadowCascadeSettings getShadowCascades() {
		return shadowCascades.build();
	}

	public int getFallbackTex() {
		return fallbackTex;
	}

	public Object2ObjectMap<String, AlphaTest> getAlphaTestOverrides() {
		return alphaTestOverrides;
	}

	public OptionalBoolean getShadowEnabled() {
		return shadowEnabled;
	}

	public ParticleRenderingSettings getParticleRenderingSettings() {
		// Mixed is implied if separateEntityDraws is true.
		return particleRenderingSettings;
	}

	public OptionalBoolean getConcurrentCompute() {
		return concurrentCompute;
	}

	public OptionalBoolean getPrepareBeforeShadow() {
		return prepareBeforeShadow;
	}

	public Object2ObjectMap<String, ViewportData> getViewportScaleOverrides() {
		return viewportScaleOverrides;
	}

	public Object2ObjectMap<String, TextureScaleOverride> getTextureScaleOverrides() {
		return textureScaleOverrides;
	}

	public Object2ObjectMap<String, BlendModeOverride> getBlendModeOverrides() {
		return blendModeOverrides;
	}

	public Object2ObjectMap<String, IndirectPointer> getIndirectPointers() {
		return indirectPointers;
	}

	public Object2ObjectMap<String, ArrayList<BufferBlendInformation>> getBufferBlendOverrides() {
		return bufferBlendOverrides;
	}

	public Int2ObjectArrayMap<ShaderStorageInfo> getBufferObjects() {
		return bufferObjects;
	}

	public EnumMap<TextureStage, Object2ObjectMap<String, TextureDefinition>> getCustomTextures() {
		return customTextures;
	}

	public Object2ObjectMap<Tri<String, TextureType, TextureStage>, String> getCustomTexturePatching() {

		return customTexturePatching;
	}

	public Object2ObjectMap<String, TextureDefinition> getIrisCustomTextures() {
		return irisCustomTextures;
	}

	public List<ImageInformation> getIrisCustomImages() {
		return irisCustomImages;
	}

	public Optional<String> getNoiseTexturePath() {
		return Optional.ofNullable(noiseTexturePath);
	}

	public Object2ObjectMap<String, String> getConditionallyEnabledPrograms() {
		return conditionallyEnabledPrograms;
	}

	public List<String> getSliderOptions() {
		return sliderOptions;
	}

	public Map<String, List<String>> getProfiles() {
		return profiles;
	}

	public Optional<List<String>> getMainScreenOptions() {
		return Optional.ofNullable(mainScreenOptions);
	}

	public Map<String, List<String>> getSubScreenOptions() {
		return subScreenOptions;
	}

	public Optional<Integer> getMainScreenColumnCount() {
		return Optional.ofNullable(mainScreenColumnCount);
	}

	public Object2IntMap<String> getSubScreenColumnCount() {
		return subScreenColumnCount;
	}

	public Object2ObjectMap<String, Object2BooleanMap<String>> getExplicitFlips() {
		return explicitFlips;
	}

	public List<String> getRequiredFeatureFlags() {
		return requiredFeatureFlags;
	}

	public List<String> getOptionalFeatureFlags() {
		return optionalFeatureFlags;
	}

	public OptionalBoolean supportsColorCorrection() {
		return supportsColorCorrection;
	}

	public CustomUniforms.Builder getCustomUniforms() {
		return customUniforms;
	}
}
